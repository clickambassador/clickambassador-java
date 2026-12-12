package com.clickambassador;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** A local HTTP server that answers with what the test says and remembers what it was asked. */
final class MockApi implements AutoCloseable {
  record Call(String method, String path, String query, Map<String, List<String>> headers, String body) {
    String header(String name) {
      return headers.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(name))
          .map(e -> e.getValue().get(0)).findFirst().orElse(null);
    }
  }

  record Answer(int status, String body, Map<String, String> headers) {
    static Answer json(int status, String body) {
      return new Answer(status, body, Map.of("Content-Type", "application/json"));
    }
  }

  final List<Call> calls = new ArrayList<>();
  final List<Long> sleeps = new ArrayList<>();
  private final HttpServer server;

  MockApi(Function<Call, Answer> handler) throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      Call call = read(exchange);
      synchronized (calls) {
        calls.add(call);
      }
      Answer answer = handler.apply(call);
      answer.headers().forEach((k, v) -> exchange.getResponseHeaders().add(k, v));
      byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(answer.status(), bytes.length);
      exchange.getResponseBody().write(bytes);
      exchange.close();
    });
    server.start();
  }

  private static Call read(HttpExchange exchange) throws IOException {
    return new Call(exchange.getRequestMethod(), exchange.getRequestURI().getRawPath(),
        exchange.getRequestURI().getRawQuery(), Map.copyOf(exchange.getRequestHeaders()),
        new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
  }

  String url() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  /** A client for this server: strict decoding, no real sleeping. */
  ClickAmbassador client(String apiKey) {
    ClickAmbassador.Builder builder = ClickAmbassador.builder().apiKey(apiKey).baseUrl(url());
    builder.env = name -> null;
    builder.strict = true;
    builder.sleeper = sleeps::add;
    return builder.build();
  }

  @Override
  public void close() {
    server.stop(0);
  }
}
