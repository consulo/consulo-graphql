package com.intellij.graphql.javascript.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.intellij.lang.jsgraphql.ide.config.loader.GraphQLConfigCustomLoader;
import com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil;
import com.intellij.lang.jsgraphql.localize.GraphQLLocalize;
import consulo.annotation.component.ExtensionImpl;
import consulo.application.ReadAction;
import consulo.content.bundle.Sdk;
import consulo.language.util.ModuleUtilCore;
import consulo.logging.Logger;
import consulo.module.Module;
import consulo.nodejs.bundle.NodeJSBundleType;
import consulo.nodejs.module.extension.NodeJSModuleExtension;
import consulo.process.ExecutionException;
import consulo.process.ProcessHandler;
import consulo.process.ProcessHandlerBuilderFactory;
import consulo.process.cmd.GeneralCommandLine;
import consulo.process.util.CapturingProcessRunner;
import consulo.process.util.ProcessOutput;
import consulo.project.Project;
import consulo.project.ui.notification.NotificationService;
import consulo.project.ui.notification.NotificationType;
import consulo.util.lang.StringUtil;
import consulo.virtualFileSystem.VirtualFile;
import jakarta.inject.Inject;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

@ExtensionImpl
public class GraphQLJavaScriptConfigLoader implements GraphQLConfigCustomLoader {
  private static final int TIMEOUT = 15000;

  private static final Logger LOG = Logger.getInstance(GraphQLJavaScriptConfigLoader.class);

  private static final Set<String> EXTENSIONS = Set.of("js", "ts", "cjs", "mjs", "cts", "mts");

  private static final Set<String> TYPESCRIPT_EXTENSIONS = Set.of("ts", "cts", "mts");

  private static final String MARKER = "___GRAPHQL_LOADER___";

  private final AtomicBoolean interpreterNotificationShown = new AtomicBoolean();

  private final ProcessHandlerBuilderFactory processHandlerBuilderFactory;

  @Inject
  public GraphQLJavaScriptConfigLoader(ProcessHandlerBuilderFactory processHandlerBuilderFactory) {
    this.processHandlerBuilderFactory = processHandlerBuilderFactory;
  }

  @Override
  public boolean accepts(VirtualFile file) {
    return EXTENSIONS.contains(file.getExtension());
  }

  @Override
  public @Nullable Map<?, ?> load(Project project, VirtualFile file) {
    Path interpreter = getInterpreter(project, file);
    if (interpreter == null) {
      if (interpreterNotificationShown.compareAndSet(false, true)) {
        NotificationService.getInstance()
          .newOfType(GraphQLNotificationUtil.NOTIFICATION_GROUP, NotificationType.WARNING)
          .title(GraphQLLocalize.graphqlConfigErrorTitle())
          .content(GraphQLLocalize.graphqlConfigEvaluationInterpreterNotFoundError(file.getName()))
          .notify(project);
      }

      throw new RuntimeException(GraphQLLocalize.graphqlConfigNodeInterpreterError().get());
    }

    ProcessOutput run = run(interpreter, file);
    String stdout = run.getStdout().trim();
    String stderr = run.getStderr().trim();

    if (run.getExitCode() == 0) {
      LOG.debug("Evaluated " + file.getPath() + " config: stdout=" + stdout + "\nstderr=" + stderr);
      int lastNewLine = stdout.lastIndexOf(MARKER);
      int startIndex = lastNewLine + MARKER.length() + 1;
      String result = lastNewLine >= 0 && stdout.length() >= startIndex ? stdout.substring(startIndex) : stdout;
      if (StringUtil.isEmptyOrSpaces(result) && !stderr.isEmpty()) {
        throw completeExceptionally(file, run);
      }

      try {
        return parseJsonResult(result);
      }
      catch (Exception e) {
        LOG.warn(e.getMessage() + "\nstdout: " + stdout + "\nstderr: " + stderr, e);
        throw new RuntimeException(GraphQLLocalize.graphqlConfigEvaluationError().get(), e);
      }
    }
    else {
      throw completeExceptionally(file, run);
    }
  }

  private static RuntimeException completeExceptionally(VirtualFile file, ProcessOutput run) {
    LOG.warn("Failed to evaluate " + file.getPath() + " config. Exit code: " + run.getExitCode() +
             (run.isTimeout() ? ", timed out" : "") + "\nstdout: " + run.getStdout() + "\nstderr: " + run.getStderr());

    String errorDetails = run.getStderr().trim();
    if (!errorDetails.isEmpty()) {
      return new RuntimeException(GraphQLLocalize.graphqlConfigEvaluationError().get(), new Throwable(run.getStderr()));
    }
    else {
      return new RuntimeException(GraphQLLocalize.graphqlConfigEvaluationError().get());
    }
  }

  private static @Nullable Map<?, ?> parseJsonResult(String result) {
    return new Gson().fromJson(result, Map.class);
  }

  private ProcessOutput run(Path interpreter, VirtualFile file) {
    VirtualFile packageJson = findPackageJson(file);
    VirtualFile workingDir = file.getParent();
    boolean isESM = packageJson != null && isModuleType(packageJson);
    LOG.info("Loading " + file.getPath() + " config");

    GeneralCommandLine commandLine = new GeneralCommandLine()
      .withExecutablePath(interpreter)
      .withWorkingDirectory(Path.of(workingDir.getPath()))
      .withEnvironment("NODE_ENV", "development");
    configureCommandLine(commandLine, file, isESM);

    try {
      ProcessHandler processHandler = processHandlerBuilderFactory.newBuilder(commandLine).build();
      return new CapturingProcessRunner(processHandler).runProcess(TIMEOUT, true);
    }
    catch (ExecutionException e) {
      throw new RuntimeException(GraphQLLocalize.graphqlConfigEvaluationError().get(), e);
    }
  }

  private static void configureCommandLine(GeneralCommandLine commandLine, VirtualFile file, boolean isESM) {
    String filePath = "./" + file.getName();

    if (isESM) {
      commandLine.addParameter("--input-type");
      commandLine.addParameter("module");
    }

    if (TYPESCRIPT_EXTENSIONS.contains(file.getExtension())) {
      if (isESM) {
        commandLine.addParameter("--loader");
        commandLine.addParameter("ts-node/esm");
      }
      else {
        commandLine.addParameter("-r");
        commandLine.addParameter("ts-node/register");
      }
    }

    String runnable = isESM
      ? "import(modulePath).then(config => printConfig(config)).catch(err => console.error(err));"
      : "var config = require(modulePath);\nprintConfig(config);";

    commandLine.addParameter("-e");
    commandLine.addParameter(
      "function printConfig(config) {\n" +
      "  if (config.default !== undefined) config = config.default;\n" +
      "\n" +
      "  console.log(\"" + MARKER + "\");\n" +
      "  console.log(JSON.stringify(config, null, 2));\n" +
      "  process.exit(0);\n" +
      "}\n" +
      "\n" +
      "var modulePath = '" + StringUtil.escapeBackSlashes(filePath) + "';\n" +
      runnable
    );
  }

  private static @Nullable Path getInterpreter(Project project, VirtualFile file) {
    Sdk sdk = ReadAction.compute(() -> {
      Module module = ModuleUtilCore.findModuleForFile(file, project);
      NodeJSModuleExtension extension = module == null ? null : ModuleUtilCore.getExtension(module, NodeJSModuleExtension.class);
      return extension == null ? null : extension.getSdk();
    });
    return sdk == null ? null : NodeJSBundleType.getExePath(sdk);
  }

  private static @Nullable VirtualFile findPackageJson(@Nullable VirtualFile from) {
    for (VirtualFile dir = from == null ? null : from.getParent(); dir != null; dir = dir.getParent()) {
      if ("node_modules".equals(dir.getName())) {
        continue;
      }
      VirtualFile packageJson = dir.findChild("package.json");
      if (packageJson != null && !isInNodeModules(packageJson)) {
        return packageJson;
      }
    }
    return null;
  }

  private static boolean isInNodeModules(VirtualFile file) {
    for (VirtualFile dir = file.getParent(); dir != null; dir = dir.getParent()) {
      if ("node_modules".equals(dir.getName())) {
        return true;
      }
    }
    return false;
  }

  private static boolean isModuleType(VirtualFile packageJson) {
    try {
      JsonElement element = JsonParser.parseString(new String(packageJson.contentsToByteArray(), packageJson.getCharset()));
      if (element instanceof JsonObject object) {
        JsonElement type = object.get("type");
        return type != null && type.isJsonPrimitive() && "module".equals(type.getAsString());
      }
    }
    catch (Exception e) {
      LOG.warn("Cannot read " + packageJson.getPath(), e);
    }
    return false;
  }
}
