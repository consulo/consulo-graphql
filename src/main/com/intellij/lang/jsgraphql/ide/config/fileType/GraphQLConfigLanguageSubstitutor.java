package com.intellij.lang.jsgraphql.ide.config.fileType;

import com.intellij.json.JsonLanguage;
import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigConstants;
import consulo.annotation.component.ExtensionImpl;
import consulo.language.Language;
import consulo.language.plain.PlainTextLanguage;
import consulo.language.psi.LanguageSubstitutor;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.util.dataholder.Key;
import consulo.virtualFileSystem.VirtualFile;
import org.jspecify.annotations.Nullable;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;

@ExtensionImpl
public final class GraphQLConfigLanguageSubstitutor extends LanguageSubstitutor {
  private static final Logger LOG = Logger.getInstance(GraphQLConfigLanguageSubstitutor.class);

  private static final String FILE_NAME = GraphQLConfigConstants.GRAPHQL_RC;

  private static final Key<TimestampedData> CHANGEABLE_CONFIG_TYPE_KEY = Key.create("graphql.changeable.config.type.key");

  @Override
  public Language getLanguage() {
    return JsonLanguage.INSTANCE;
  }

  private Language getYamlLanguage() {
    Language language = Language.findLanguageByID("yaml");
    return language != null ? language : PlainTextLanguage.INSTANCE;
  }

  @Override
  public @Nullable Language getLanguage(VirtualFile file, Project project) {
    if (!FILE_NAME.equals(file.getName()) || !file.isValid()) {
      return null;
    }

    TimestampedData data = file.getUserData(CHANGEABLE_CONFIG_TYPE_KEY);
    long fileTimeStamp = file.getTimeStamp();
    if (data == null || data.timeStamp != fileTimeStamp) {
      data = new TimestampedData(fileTimeStamp, isJsonDetected(file));
      file.putUserData(CHANGEABLE_CONFIG_TYPE_KEY, data);
    }
    return data.isJsonDetected ? JsonLanguage.INSTANCE : getYamlLanguage();
  }

  private boolean isJsonDetected(VirtualFile file) {
    byte[] buffer;
    try (InputStream stream = file.getInputStream()) {
      buffer = stream.readNBytes(64);
    }
    catch (FileNotFoundException e) {
      return true;
    }
    catch (IOException e) {
      LOG.warn("Failed to read first 64 bytes of " + file.getPath(), e);
      return true;
    }

    String str = new String(buffer, file.getCharset());
    for (int i = 0; i < str.length(); i++) {
      char element = str.charAt(i);
      if (element > ' ') {
        return element == '[' || element == '{' || element == '/';
      }
    }
    return true;
  }

  private static final class TimestampedData {
    private final long timeStamp;
    private final boolean isJsonDetected;

    private TimestampedData(long timeStamp, boolean isJsonDetected) {
      this.timeStamp = timeStamp;
      this.isJsonDetected = isJsonDetected;
    }
  }
}
