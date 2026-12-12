package com.clickambassador;

import com.clickambassador.errors.ApiConnectionException;
import com.clickambassador.errors.ApiException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongConsumer;

/**
 * Sends requests: authentication, idempotency keys, retries, error mapping and decoding. The generated resource
 * classes call it; applications use {@link ClickAmbassador}.
 */
public final class Transport {
  private static final String USER_AGENT = "clickambassador-java/" + Version.VERSION;
  private static final long BACKOFF_BASE_MILLIS = 500;
  private static final long BACKOFF_MAX_MILLIS = 8_000;
  private static final long RETRY_AFTER_MAX_MILLIS = 60_000;

  private final String apiKey;
  private final String baseUrl;
  private final Duration timeout;
  private final int maxRetries;
  private final HttpClient http;
  private final ObjectMapper mapper;
  private final LongConsumer sleeper;

  Transport(
      String apiKey, String baseUrl, Duration timeout, int maxRetries, HttpClient http, boolean strict,
      LongConsumer sleeper) {
    this.apiKey = apiKey;
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    this.timeout = timeout;
    this.maxRetries = maxRetries;
    this.http = http;
    // New response fields must not break released clients; tests turn strictness on to check the models.
    this.mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, strict);
    this.sleeper = sleeper;
  }

  /** Runs an operation and decodes its answer. */
  public <T> T execute(Operation<T> op, List<String> pathArgs, Params params, RequestOptions options) {
    return execute(op, pathArgs, params == null ? Map.of() : params.query(), params == null ? null : params.body(),
        options);
  }

  <T> T execute(Operation<T> op, List<String> pathArgs, Map<String, ?> query, Object body, RequestOptions options) {
    JsonNode tree = parse(send(op, pathArgs, query, body, options, "application/json"));
    JsonNode value = op.unwrap() ? tree.get("data") : tree;
    try {
      return value == null || value.isNull() ? null : mapper.readValue(mapper.treeAsTokens(value), op.type());
    } catch (IOException e) {
      throw new ApiConnectionException("The answer of " + op.id() + " could not be decoded: " + e.getMessage(), e);
    }
  }

  /** Runs an operation that can answer as CSV and returns the text. */
  public String executeCsv(Operation<?> op, List<String> pathArgs, Params params, RequestOptions options) {
    if (!op.csv()) {
      throw new IllegalArgumentException(op.id() + " has no CSV form");
    }
    return send(op, pathArgs, params == null ? Map.of() : params.query(), null, options, "text/csv");
  }

  /** Every item of a paged list, fetching the following pages as the iteration reaches them. */
  public <T, P extends Paged<T>> Iterable<T> paginate(
      Operation<P> op, List<String> pathArgs, Params params, RequestOptions options) {
    if (op.pageParam() == null) {
      throw new IllegalArgumentException(op.id() + " is not a paged list");
    }
    Map<String, Object> first = new LinkedHashMap<>(params == null ? Map.of() : params.query());
    return () -> new Iterator<T>() {
      private final Map<String, Object> query = new LinkedHashMap<>(first);
      private Iterator<T> items;
      private boolean last;

      @Override
      public boolean hasNext() {
        while (items == null || !items.hasNext()) {
          if (last) {
            return false;
          }
          P page = execute(op, pathArgs, query, null, options);
          List<T> data = page.data() == null ? List.of() : page.data();
          PageInfo info = page.pagination();
          items = data.iterator();
          boolean byOffset = op.pageParam().equals("offset");
          long current = query.get(op.pageParam()) instanceof Number n ? n.longValue() : (byOffset ? 0 : 1);
          long seen = (info != null && info.offset() != null ? info.offset() : byOffset ? current : 0) + data.size();
          last = data.isEmpty()
              || (info != null && Boolean.FALSE.equals(info.hasMore()))
              || (info != null && info.total() != null && seen >= info.total());
          query.put(op.pageParam(), byOffset ? seen : current + 1);
        }
        return true;
      }

      @Override
      public T next() {
        if (!hasNext()) {
          throw new NoSuchElementException();
        }
        return items.next();
      }
    };
  }

  /** The escape hatch: one flat map of path, query and body fields, and the whole JSON answer. */
  JsonNode request(Operation<?> op, Map<String, ?> params, RequestOptions options) {
    Split split = split(op, params);
    return parse(send(op, split.path, split.query, split.body, options, "application/json"));
  }

  <T> T requestTyped(Operation<T> op, Map<String, ?> params, RequestOptions options) {
    Split split = split(op, params);
    return execute(op, split.path, split.query, split.body, options);
  }

  private record Split(List<String> path, Map<String, Object> query, Map<String, Object> body) {}

  private static Split split(Operation<?> op, Map<String, ?> params) {
    Map<String, Object> rest = new LinkedHashMap<>(params == null ? Map.of() : params);
    List<String> path = new ArrayList<>();
    for (String name : op.pathParams()) {
      Object value = rest.remove(name);
      if (value == null) {
        throw new IllegalArgumentException(op.id() + " needs " + name);
      }
      path.add(String.valueOf(value));
    }
    Map<String, Object> query = new LinkedHashMap<>();
    for (String name : op.queryParams()) {
      if (rest.containsKey(name)) {
        query.put(name, rest.remove(name));
      }
    }
    if (!op.hasBody() && !rest.isEmpty()) {
      throw new IllegalArgumentException(op.id() + " takes no " + String.join(", ", rest.keySet()));
    }
    return new Split(path, query, op.hasBody() ? rest : null);
  }

  private JsonNode parse(String text) {
    try {
      return mapper.readTree(text);
    } catch (JsonProcessingException e) {
      throw new ApiConnectionException("The API answered with something that is not JSON", e);
    }
  }

  private String send(
      Operation<?> op, List<String> pathArgs, Map<String, ?> query, Object body, RequestOptions options,
      String accept) {
    RequestOptions opts = options == null ? RequestOptions.none() : options;
    if (opts.isDryRun() && !op.dryRun()) {
      throw new IllegalArgumentException(op.id() + " does not support a dry run");
    }
    String key = opts.apiKeyOrNull() != null ? opts.apiKeyOrNull() : apiKey;
    if (key == null && !op.isPublic()) {
      throw new IllegalStateException(
          op.id() + " needs an API token: pass apiKey(...) to the builder or set CLICKAMBASSADOR_API_KEY");
    }
    String idempotencyKey = !op.mutates() ? null
        : opts.idempotencyKeyOrNull() != null ? opts.idempotencyKeyOrNull() : UUID.randomUUID().toString();

    HttpRequest.Builder request = HttpRequest.newBuilder(uri(op, pathArgs, query, opts.isDryRun()))
        .timeout(opts.timeoutOrNull() != null ? opts.timeoutOrNull() : timeout)
        .header("User-Agent", USER_AGENT)
        .header("Accept", accept);
    if (key != null) {
      request.header("Authorization", "Bearer " + key);
    }
    if (idempotencyKey != null) {
      request.header("Idempotency-Key", idempotencyKey);
    }
    if (op.hasBody()) {
      try {
        String json = mapper.writeValueAsString(body == null ? Map.of() : body);
        request.header("Content-Type", "application/json")
            .method(op.method(), HttpRequest.BodyPublishers.ofString(json));
      } catch (JsonProcessingException e) {
        throw new IllegalArgumentException("The input of " + op.id() + " cannot be written as JSON", e);
      }
    } else {
      request.method(op.method(), HttpRequest.BodyPublishers.noBody());
    }

    // A repeat is safe only when the call changes nothing, lands on the same state, or carries a key.
    boolean repeatable = !op.mutates() || op.idempotent() || idempotencyKey != null;
    int retries = !repeatable ? 0 : opts.maxRetriesOrNull() != null ? opts.maxRetriesOrNull() : maxRetries;
    for (int attempt = 0; ; attempt++) {
      HttpResponse<String> response;
      try {
        response = http.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      } catch (IOException e) {
        if (attempt < retries) {
          sleeper.accept(backoff(attempt));
          continue;
        }
        throw new ApiConnectionException("Could not reach " + baseUrl + ": " + e, e);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new ApiConnectionException("Interrupted while calling " + op.id(), e);
      }
      int status = response.statusCode();
      if (status < 400) {
        return response.body();
      }
      Duration retryAfter = response.headers().firstValue("Retry-After").map(Transport::seconds).orElse(null);
      if (attempt < retries && (status == 429 || (status >= 500 && status != 501))) {
        sleeper.accept(
            retryAfter != null ? Math.min(retryAfter.toMillis(), RETRY_AFTER_MAX_MILLIS) : backoff(attempt));
        continue;
      }
      throw error(response, retryAfter);
    }
  }

  private URI uri(Operation<?> op, List<String> pathArgs, Map<String, ?> query, boolean dryRun) {
    if (pathArgs.size() != op.pathParams().size()) {
      throw new IllegalArgumentException(op.id() + " needs " + String.join(", ", op.pathParams()));
    }
    String path = op.path();
    for (int i = 0; i < pathArgs.size(); i++) {
      if (pathArgs.get(i) == null || pathArgs.get(i).isEmpty()) {
        throw new IllegalArgumentException(op.id() + " needs " + op.pathParams().get(i));
      }
      path = path.replace("{" + op.pathParams().get(i) + "}", encode(pathArgs.get(i)).replace("+", "%20"));
    }
    StringBuilder url = new StringBuilder(baseUrl).append(path);
    char separator = '?';
    for (Map.Entry<String, ?> entry : query.entrySet()) {
      if (entry.getValue() != null) {
        url.append(separator).append(encode(entry.getKey())).append('=').append(encode(String.valueOf(entry.getValue())));
        separator = '&';
      }
    }
    if (dryRun) {
      url.append(separator).append("dry_run=true");
    }
    return URI.create(url.toString());
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private static Duration seconds(String value) {
    try {
      return Duration.ofSeconds(Math.max(0, Long.parseLong(value.trim())));
    } catch (NumberFormatException e) {
      return null; // an HTTP date: fall back to our own backoff
    }
  }

  private static long backoff(int attempt) {
    long ceiling = Math.min(BACKOFF_MAX_MILLIS, BACKOFF_BASE_MILLIS << Math.min(attempt, 10));
    return ceiling / 2 + ThreadLocalRandom.current().nextLong(ceiling / 2 + 1);
  }

  private ApiException error(HttpResponse<String> response, Duration retryAfter) {
    String code = null;
    String message = "HTTP " + response.statusCode();
    List<ApiException.Detail> details = new ArrayList<>();
    try {
      JsonNode error = mapper.readTree(response.body()).path("error");
      if (error.isObject()) {
        code = error.path("code").asText(null);
        message = error.path("message").asText(message);
        for (JsonNode detail : error.path("details")) {
          details.add(new ApiException.Detail(detail.path("path").asText(""), detail.path("message").asText("")));
        }
      }
    } catch (JsonProcessingException e) {
      // Not the API's envelope (a proxy's page, say): the status decides.
    }
    String requestId = null;
    for (String header : List.of("X-Request-Id", "Request-Id", "CF-Ray")) {
      requestId = requestId != null ? requestId : response.headers().firstValue(header).orElse(null);
    }
    return ApiException.of(response.statusCode(), code, message, details, requestId, retryAfter);
  }
}
