package com.intellij.lang.jsgraphql.ide.config.model;

import com.intellij.lang.jsgraphql.ide.config.GraphQLConfigUtil;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Objects;

public final class GraphQLConfigSecurity {
  private static final String EXTENSION_SSL = "sslConfiguration";

  private static final String CLIENT_CERTIFICATE = "clientCertificate";
  private static final String CLIENT_CERTIFICATE_KEY = "clientCertificateKey";
  private static final String PATH = "path";
  private static final String FORMAT = "format";

  private static final String UNSUPPORTED_CERT_ERROR = "Unsupported certificate format, only PEM is currently supported";

  public static @Nullable GraphQLConfigSecurity getSecurityConfig(@Nullable GraphQLProjectConfig config) {
    if (config == null) {
      return null;
    }

    Map<String, @Nullable Object> extensions = config.getExtensions();
    Map<String, @Nullable Object> sslExtension = GraphQLConfigUtil.parseMap(extensions.get(EXTENSION_SSL));
    if (sslExtension == null || sslExtension.isEmpty()) {
      return null;
    }

    GraphQLConfigSecurity sslConfig = new GraphQLConfigSecurity();

    Map<String, @Nullable Object> clientCertificate = GraphQLConfigUtil.parseMap(sslExtension.get(CLIENT_CERTIFICATE));
    if (clientCertificate != null && !clientCertificate.isEmpty()) {
      sslConfig.setClientCertificate(readCertificate(clientCertificate));
    }

    Map<String, @Nullable Object> clientCertificateKey = GraphQLConfigUtil.parseMap(sslExtension.get(CLIENT_CERTIFICATE_KEY));
    if (clientCertificateKey != null && !clientCertificateKey.isEmpty()) {
      sslConfig.setClientCertificateKey(readCertificate(clientCertificateKey));
    }

    return sslConfig;
  }

  private static GraphQLConfigCertificate readCertificate(Map<String, @Nullable Object> clientCertificate) {
    GraphQLConfigCertificate certificate = new GraphQLConfigCertificate();
    certificate.setPath((String)clientCertificate.get(PATH));
    String certFormat = (String)clientCertificate.get(FORMAT);
    if (certFormat != null && !certFormat.equalsIgnoreCase(GraphQLConfigCertificate.Encoding.PEM.name())) {
      // TODO: return null and show notification instead
      throw new RuntimeException(UNSUPPORTED_CERT_ERROR);
    }
    certificate.setFormat(GraphQLConfigCertificate.Encoding.PEM);
    return certificate;
  }

  private @Nullable GraphQLConfigCertificate clientCertificate;
  private @Nullable GraphQLConfigCertificate clientCertificateKey;

  public GraphQLConfigSecurity() {
    this(null, null);
  }

  public GraphQLConfigSecurity(@Nullable GraphQLConfigCertificate clientCertificate, @Nullable GraphQLConfigCertificate clientCertificateKey) {
    this.clientCertificate = clientCertificate;
    this.clientCertificateKey = clientCertificateKey;
  }

  public @Nullable GraphQLConfigCertificate getClientCertificate() {
    return clientCertificate;
  }

  public void setClientCertificate(@Nullable GraphQLConfigCertificate clientCertificate) {
    this.clientCertificate = clientCertificate;
  }

  public @Nullable GraphQLConfigCertificate getClientCertificateKey() {
    return clientCertificateKey;
  }

  public void setClientCertificateKey(@Nullable GraphQLConfigCertificate clientCertificateKey) {
    this.clientCertificateKey = clientCertificateKey;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof GraphQLConfigSecurity that)) {
      return false;
    }
    return Objects.equals(clientCertificate, that.clientCertificate) && Objects.equals(clientCertificateKey, that.clientCertificateKey);
  }

  @Override
  public int hashCode() {
    return Objects.hash(clientCertificate, clientCertificateKey);
  }

  @Override
  public String toString() {
    return "GraphQLConfigSecurity(clientCertificate=" + clientCertificate + ", clientCertificateKey=" + clientCertificateKey + ")";
  }
}
