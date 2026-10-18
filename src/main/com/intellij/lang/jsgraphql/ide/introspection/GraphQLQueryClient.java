package com.intellij.lang.jsgraphql.ide.introspection;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigEndpoint;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLConfigSecurity;
import com.intellij.lang.jsgraphql.ide.config.model.GraphQLProjectConfig;
import com.intellij.lang.jsgraphql.ide.notifications.GraphQLNotificationUtil;
import com.intellij.lang.jsgraphql.types.util.EscapeUtil;
import com.intellij.lang.jsgraphql.ui.GraphQLUIProjectService;
import consulo.annotation.component.ComponentScope;
import consulo.annotation.component.ServiceAPI;
import consulo.annotation.component.ServiceImpl;
import consulo.application.util.registry.Registry;
import consulo.component.ProcessCanceledException;
import consulo.http.HttpCertificateManager;
import consulo.http.HttpProxyManager;
import consulo.logging.Logger;
import consulo.project.Project;
import consulo.project.ProjectPropertiesComponent;
import consulo.project.ui.notification.NotificationType;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.jspecify.annotations.Nullable;

import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyManagementException;
import java.security.KeyStoreException;
import java.security.NoSuchAlgorithmException;
import java.security.UnrecoverableKeyException;
import java.security.cert.CertificateException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CancellationException;

@ServiceAPI(ComponentScope.PROJECT)
@ServiceImpl
@Singleton
public final class GraphQLQueryClient {
  private static final Logger LOG = Logger.getInstance(GraphQLQueryClient.class);

  private static final String APPLICATION_JSON = "application/json; charset=UTF-8";

  private final Project myProject;
  private final HttpProxyManager myHttpProxyManager;
  private final HttpCertificateManager myHttpCertificateManager;

  @Inject
  public GraphQLQueryClient(Project project, HttpProxyManager httpProxyManager, HttpCertificateManager httpCertificateManager) {
    myProject = project;
    myHttpProxyManager = httpProxyManager;
    myHttpCertificateManager = httpCertificateManager;
  }

  public static GraphQLQueryClient getInstance(Project project) {
    return project.getInstance(GraphQLQueryClient.class);
  }

  @SuppressWarnings("unchecked")
  public static Map<String, Object> parseResponseJsonAsMap(String responseJson) {
    Map<String, Object> response = new Gson().fromJson(sanitizeResponseJson(responseJson), Map.class);
    if (response == null) {
      throw new JsonSyntaxException("Invalid introspection JSON value");
    }
    return response;
  }

  public static JsonObject parseResponseJson(String responseJson) {
    JsonObject response = new Gson().fromJson(sanitizeResponseJson(responseJson), JsonObject.class);
    if (response == null) {
      throw new JsonSyntaxException("Invalid introspection JSON value");
    }
    return response;
  }

  /**
   * Ensures that the JSON response falls within the GraphQL specification character range such that it can be expressed as valid GraphQL SDL in the editor
   *
   * @param responseJson the JSON to sanitize
   * @return a sanitized version where the character ranges are within those allowed by the GraphQL Language Specification
   */
  private static String sanitizeResponseJson(String responseJson) {
    // Strip out emojis (e.g. the one in the GitHub schema) since they're outside the allowed range
    //noinspection RegExpDuplicateAlternationBranch
    return responseJson.replaceAll("[🌀-🙏]|[🚀-🛿]", "");
  }

  public static String prepareQueryPayload(String query) {
    return "{\"query\": \"" + EscapeUtil.escapeJsonString(query) + "\"}";
  }

  public @Nullable String sendRequest(GraphQLConfigEndpoint endpoint, String payload) {
    return sendRequest(endpoint, payload, null);
  }

  public @Nullable String sendRequest(GraphQLConfigEndpoint endpoint, String payload, @Nullable Runnable retryAction) {
    HttpRequest request = createRequest(endpoint, payload, retryAction);
    if (request == null) {
      return null;
    }
    return sendRequest(endpoint, request, retryAction);
  }

  public @Nullable HttpRequest createRequest(GraphQLConfigEndpoint endpoint, String payload) {
    return createRequest(endpoint, payload, null);
  }

  public @Nullable HttpRequest createRequest(GraphQLConfigEndpoint endpoint, String payload, @Nullable Runnable retryAction) {
    String url = endpoint.getUrl();
    if (url == null) {
      LOG.warn("Endpoint URL is null, unable to create request");
      return null;
    }

    try {
      HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofMillis(Registry.intValue("graphql.request.timeout", 15000)))
        .header("Content-Type", APPLICATION_JSON)
        .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8));
      GraphQLUIProjectService.setHeadersFromOptions(endpoint, builder);
      return builder.build();
    }
    catch (Exception e) { // IllegalStateException | IllegalArgumentException
      GraphQLNotificationUtil.handleGenericRequestError(myProject, url, e, NotificationType.ERROR, retryAction);
      return null;
    }
  }

  public @Nullable String sendRequest(GraphQLConfigEndpoint endpoint, HttpRequest request) {
    return sendRequest(endpoint, request, null);
  }

  public @Nullable String sendRequest(GraphQLConfigEndpoint endpoint, HttpRequest request, @Nullable Runnable retryAction) {
    String url = endpoint.getUrl();
    if (url == null) {
      LOG.warn("Endpoint URL is null, skipping sending request");
      return null;
    }
    GraphQLProjectConfig config = endpoint.getConfig();
    GraphQLConfigSecurity sslConfig = config != null ? GraphQLConfigSecurity.getSecurityConfig(config) : null;

    try (HttpClient httpClient = createHttpClient(url, sslConfig)) {
      HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
      return response.body();
    }
    catch (ProcessCanceledException | CancellationException e) {
      throw e;
    }
    catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return null;
    }
    catch (Exception e) { // IOException | GeneralSecurityException
      GraphQLNotificationUtil.handleGenericRequestError(myProject, url, e, NotificationType.WARNING, retryAction);
      return null;
    }
  }

  public HttpClient createHttpClient(String url, @Nullable GraphQLConfigSecurity sslConfig)
    throws NoSuchAlgorithmException, KeyManagementException, KeyStoreException, IOException, UnrecoverableKeyException,
           CertificateException {
    boolean trustAllHosts = isTrustAllHosts();
    HttpClient.Builder builder = HttpClient.newBuilder()
      .version(HttpClient.Version.HTTP_1_1)
      .connectTimeout(Duration.ofMillis(Registry.intValue("graphql.request.connect.timeout", 5000)))
      .proxy(myHttpProxyManager.getProxySelector())
      .authenticator(myHttpProxyManager.getProxyAuthenticator())
      .followRedirects(HttpClient.Redirect.NORMAL)
      .sslContext(createSSLContext(trustAllHosts));
    GraphQLIntrospectionSSLBuilder.loadCustomSSLConfiguration(sslConfig, builder, trustAllHosts);
    return builder.build();
  }

  private SSLContext createSSLContext(boolean trustAllHosts) throws NoSuchAlgorithmException, KeyManagementException {
    if (!trustAllHosts) {
      return myHttpCertificateManager.getSslContext();
    }
    return GraphQLIntrospectionSSLBuilder.createHostnameIgnoringSSLContext(
      myHttpCertificateManager.getDefaultKeyManagers(),
      myHttpCertificateManager.getTrustManager()
    );
  }

  private boolean isTrustAllHosts() {
    return ProjectPropertiesComponent.getInstance(myProject).isTrueValue(GraphQLIntrospectionService.GRAPHQL_TRUST_ALL_HOSTS);
  }
}
