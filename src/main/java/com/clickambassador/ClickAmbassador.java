package com.clickambassador;

import com.clickambassador.resources.Resources;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.function.Function;
import java.util.function.LongConsumer;

/**
 * The Click Ambassador API client. One object, safe to share between threads.
 *
 * <pre>{@code
 * ClickAmbassador client = ClickAmbassador.fromEnv();            // CLICKAMBASSADOR_API_KEY
 * Me me = client.me().get();
 * for (CampaignSummary c : client.campaigns().listAll()) { ... } // an organization token (ca_org_...)
 * client.creator().campaigns().list();                           // a creator token (ca_cre_...)
 * client.publicApi().campaigns().list();                         // no token at all
 * }</pre>
 *
 * The resources are generated from the API's OpenAPI document; see {@link Resources} for the list.
 */
public final class ClickAmbassador extends Resources {
  /** Where the API lives unless {@code CLICKAMBASSADOR_BASE_URL} or the builder says otherwise. */
  public static final String DEFAULT_BASE_URL = "https://clickambassador.com";

  private final Transport transport;

  private ClickAmbassador(Transport transport) {
    super(transport);
    this.transport = transport;
  }

  /** A client with the token of {@code CLICKAMBASSADOR_API_KEY} and the defaults. */
  public static ClickAmbassador fromEnv() {
    return builder().build();
  }

  /** A client with this token and the defaults. */
  public static ClickAmbassador withApiKey(String apiKey) {
    return builder().apiKey(apiKey).build();
  }

  public static Builder builder() {
    return new Builder();
  }

  /**
   * Runs any operation by id with one flat map of its path, query and body fields, and returns the whole JSON
   * answer. For an operation this version of the SDK has no method for, or to work untyped.
   */
  public JsonNode request(String operationId, Map<String, ?> params) {
    return request(operationId, params, null);
  }

  /** As {@link #request(String, Map)}, with options. */
  public JsonNode request(String operationId, Map<String, ?> params, RequestOptions options) {
    return transport.request(Operations.get(operationId), params, options);
  }

  /** Runs one of the {@link Operations} constants with a flat map of its fields and returns the typed result. */
  public <T> T request(Operation<T> operation, Map<String, ?> params, RequestOptions options) {
    return transport.requestTyped(operation, params, options);
  }

  public static final class Builder {
    private String apiKey;
    private String baseUrl;
    private Duration timeout = Duration.ofSeconds(30);
    private Duration connectTimeout = Duration.ofSeconds(10);
    private int maxRetries = 2;
    private HttpClient httpClient;
    Function<String, String> env = System::getenv;
    boolean strict;
    LongConsumer sleeper = Builder::sleep;

    private Builder() {}

    /** The token: {@code ca_org_...} to act in an organization, {@code ca_cre_...} to act as a creator. */
    public Builder apiKey(String apiKey) {
      this.apiKey = apiKey;
      return this;
    }

    /** The API's origin. Default: {@code CLICKAMBASSADOR_BASE_URL}, else {@value #DEFAULT_BASE_URL}. */
    public Builder baseUrl(String baseUrl) {
      this.baseUrl = baseUrl;
      return this;
    }

    /** The time one attempt may take. Default 30 seconds. */
    public Builder timeout(Duration timeout) {
      this.timeout = timeout;
      return this;
    }

    /** The time connecting may take. Default 10 seconds. Ignored when {@link #httpClient} is given. */
    public Builder connectTimeout(Duration connectTimeout) {
      this.connectTimeout = connectTimeout;
      return this;
    }

    /**
     * How often a failed attempt is repeated (429, 5xx and network errors; with backoff, honouring Retry-After).
     * Default 2; 0 turns retries off.
     */
    public Builder maxRetries(int maxRetries) {
      this.maxRetries = maxRetries;
      return this;
    }

    /** Your own HTTP client (proxy, TLS, executor). */
    public Builder httpClient(HttpClient httpClient) {
      this.httpClient = httpClient;
      return this;
    }

    public ClickAmbassador build() {
      String key = present(apiKey) ? apiKey : env.apply("CLICKAMBASSADOR_API_KEY");
      String url = present(baseUrl) ? baseUrl : env.apply("CLICKAMBASSADOR_BASE_URL");
      HttpClient http = httpClient != null ? httpClient
          : HttpClient.newBuilder().connectTimeout(connectTimeout).build();
      return new ClickAmbassador(new Transport(
          present(key) ? key : null, present(url) ? url : DEFAULT_BASE_URL, timeout, maxRetries, http, strict,
          sleeper));
    }

    private static boolean present(String value) {
      return value != null && !value.isBlank();
    }

    private static void sleep(long millis) {
      try {
        Thread.sleep(millis);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
  }
}
