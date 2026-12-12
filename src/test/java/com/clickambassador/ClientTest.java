package com.clickambassador;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.clickambassador.errors.ApiConnectionException;
import com.clickambassador.errors.ConflictException;
import com.clickambassador.errors.InternalServerException;
import com.clickambassador.errors.InvalidRequestException;
import com.clickambassador.errors.RateLimitedException;
import com.clickambassador.errors.UnsupportedException;
import com.clickambassador.models.Brand;
import com.clickambassador.models.CampaignSummary;
import com.clickambassador.models.PublicCampaignCard;
import com.clickambassador.params.AnalyticsOrganizationGetParams;
import com.clickambassador.params.BrandsCreateParams;
import com.clickambassador.params.CampaignsListParams;
import com.clickambassador.params.TokensCreateParams;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class ClientTest {
  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final String BRAND =
      "{\"id\":\"b1\",\"orgId\":\"o1\",\"name\":\"Acme\",\"logoUrl\":null,\"website\":null,"
          + "\"createdAt\":\"2026-01-02T03:04:05.000Z\"}";

  private static String error(String code, String message) {
    return "{\"error\":{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}}";
  }

  @Test
  void versionMatchesTheBuild() {
    assertEquals(System.getProperty("sdk.version"), Version.VERSION);
  }

  @Test
  void sendsTokenUserAgentAndAFreshIdempotencyKeyPerMutatingCall() throws Exception {
    try (MockApi api = new MockApi(call -> MockApi.Answer.json(201, "{\"data\":" + BRAND + "}"))) {
      ClickAmbassador client = api.client("ca_org_secret");
      BrandsCreateParams params = BrandsCreateParams.builder().name("Acme").build();
      Brand brand = client.brands().create(params);
      client.brands().create(params);
      client.brands().create(params, RequestOptions.idempotencyKey("mine"));

      assertEquals("Acme", brand.name());
      MockApi.Call first = api.calls.get(0);
      assertEquals("POST", first.method());
      assertEquals("/api/v1/brands", first.path());
      assertEquals("Bearer ca_org_secret", first.header("Authorization"));
      assertEquals("clickambassador-java/" + Version.VERSION, first.header("User-Agent"));
      assertEquals("{\"name\":\"Acme\"}", first.body());
      assertNotNull(first.header("Idempotency-Key"));
      assertFalse(first.header("Idempotency-Key").equals(api.calls.get(1).header("Idempotency-Key")));
      assertEquals("mine", api.calls.get(2).header("Idempotency-Key"));
    }
  }

  @Test
  void readsCarryNoIdempotencyKey() throws Exception {
    try (MockApi api = new MockApi(call -> MockApi.Answer.json(200, "{\"data\":[]}"))) {
      api.client("ca_org_x").brands().list();
      assertNull(api.calls.get(0).header("Idempotency-Key"));
    }
  }

  @Test
  void unsetFieldsAreNotSentAndNullIsSentAsNull() throws Exception {
    TokensCreateParams params = TokensCreateParams.builder()
        .name("ci").scopes(List.of("campaigns:read")).dailySpendCapCents(null).build();
    assertEquals("{\"name\":\"ci\",\"scopes\":[\"campaigns:read\"],\"dailySpendCapCents\":null}",
        MAPPER.writeValueAsString(params.body()));
    assertThrows(IllegalStateException.class, () -> TokensCreateParams.builder().name("ci").build());
  }

  @Test
  void retriesRateLimitsHonouringRetryAfterWithTheSameKey() throws Exception {
    AtomicInteger n = new AtomicInteger();
    try (MockApi api = new MockApi(call -> n.getAndIncrement() == 0
        ? new MockApi.Answer(429, error("rate_limited", "slow down"), Map.of("Retry-After", "2"))
        : MockApi.Answer.json(201, "{\"data\":" + BRAND + "}"))) {
      api.client("ca_org_x").brands().create(BrandsCreateParams.builder().name("Acme").build());
      assertEquals(2, api.calls.size());
      assertEquals(List.of(2000L), api.sleeps);
      assertEquals(api.calls.get(0).header("Idempotency-Key"), api.calls.get(1).header("Idempotency-Key"));
    }
  }

  @Test
  void givesUpAfterMaxRetriesWithBackoffBetween() throws Exception {
    try (MockApi api = new MockApi(call -> MockApi.Answer.json(503, "<html>bad gateway</html>"))) {
      InternalServerException e =
          assertThrows(InternalServerException.class, () -> api.client("ca_org_x").brands().list());
      assertEquals(503, e.status());
      assertEquals("internal", e.code());
      assertEquals(3, api.calls.size());
      assertEquals(2, api.sleeps.size());
      assertTrue(api.sleeps.get(0) >= 250 && api.sleeps.get(0) <= 500, api.sleeps.toString());
      assertTrue(api.sleeps.get(1) >= 500 && api.sleeps.get(1) <= 1000, api.sleeps.toString());

      api.calls.clear();
      assertThrows(InternalServerException.class,
          () -> api.client("ca_org_x").brands().list(RequestOptions.builder().maxRetries(0).build()));
      assertEquals(1, api.calls.size());
    }
  }

  @Test
  void doesNotRetryWhatCannotSucceed() throws Exception {
    try (MockApi api = new MockApi(call -> call.path().endsWith("/brands")
        ? MockApi.Answer.json(501, error("unsupported", "not on this platform"))
        : MockApi.Answer.json(409, error("conflict", "already published")))) {
      ClickAmbassador client = api.client("ca_org_x");
      assertThrows(UnsupportedException.class, () -> client.brands().list());
      ConflictException e = assertThrows(ConflictException.class, () -> client.campaigns().publish("c1"));
      assertEquals("already published", e.getMessage());
      assertEquals(2, api.calls.size());
    }
  }

  @Test
  void mapsInvalidWithFieldDetailsAndRequestId() throws Exception {
    String body = "{\"error\":{\"code\":\"invalid\",\"message\":\"The request is not valid\","
        + "\"details\":[{\"path\":\"name\",\"message\":\"Too short\"}]}}";
    try (MockApi api = new MockApi(call ->
        new MockApi.Answer(422, body, Map.of("Content-Type", "application/json", "CF-Ray", "abc-EWR")))) {
      InvalidRequestException e = assertThrows(InvalidRequestException.class,
          () -> api.client("ca_org_x").brands().create(BrandsCreateParams.builder().name("").build()));
      assertEquals(422, e.status());
      assertEquals("invalid", e.code());
      assertEquals("The request is not valid", e.getMessage());
      assertEquals(List.of(new com.clickambassador.errors.ApiException.Detail("name", "Too short")), e.details());
      assertEquals("abc-EWR", e.requestId());
    }
  }

  @Test
  void rateLimitedCarriesRetryAfterWhenRetriesAreOff() throws Exception {
    try (MockApi api = new MockApi(call ->
        new MockApi.Answer(429, error("rate_limited", "slow down"), Map.of("Retry-After", "17")))) {
      RateLimitedException e = assertThrows(RateLimitedException.class,
          () -> api.client("ca_org_x").brands().list(RequestOptions.builder().maxRetries(0).build()));
      assertEquals(17, e.retryAfter().toSeconds());
    }
  }

  @Test
  void networkErrorsAreRetriedThenReported() {
    ClickAmbassador.Builder builder = ClickAmbassador.builder().apiKey("ca_org_x").baseUrl("http://127.0.0.1:1");
    List<Long> sleeps = new ArrayList<>();
    builder.sleeper = sleeps::add;
    assertThrows(ApiConnectionException.class, () -> builder.build().brands().list());
    assertEquals(2, sleeps.size());
  }

  @Test
  void iteratesEveryPageByOffset() throws Exception {
    try (MockApi api = new MockApi(call -> {
      int offset = call.query().contains("offset=")
          ? Integer.parseInt(call.query().replaceAll(".*offset=(\\d+).*", "$1")) : 0;
      StringBuilder data = new StringBuilder();
      for (int i = offset; i < Math.min(offset + 2, 5); i++) {
        data.append(data.length() == 0 ? "" : ",").append("{\"id\":\"b" + i + "\",\"name\":\"n\"}");
      }
      return MockApi.Answer.json(200,
          "{\"data\":[" + data + "],\"pagination\":{\"limit\":2,\"offset\":" + offset + ",\"total\":5}}");
    })) {
      List<String> ids = new ArrayList<>();
      for (CampaignSummary c : api.client("ca_org_x").campaigns()
          .listAll(CampaignsListParams.builder().limit(2).status("active").build())) {
        ids.add(c.id());
      }
      assertEquals(List.of("b0", "b1", "b2", "b3", "b4"), ids);
      assertEquals(3, api.calls.size());
      assertEquals("limit=2&status=active&offset=4", api.calls.get(2).query());
    }
  }

  @Test
  void iteratesEveryPageByNumberWithoutCredentials() throws Exception {
    String card = "{\"id\":\"%s\",\"name\":\"n\",\"description\":null,\"type\":\"clipping\",\"status\":\"active\","
        + "\"accessMode\":\"open\",\"platforms\":[],\"industry\":null,\"startsAt\":null,\"endsAt\":null,"
        + "\"orgName\":\"o\",\"brand\":null,\"headline\":{\"type\":\"clipping\"},\"summary\":null,\"coverUrl\":null}";
    try (MockApi api = new MockApi(call -> {
      int page = call.query() != null && call.query().contains("page=")
          ? Integer.parseInt(call.query().replaceAll(".*page=(\\d+).*", "$1")) : 1;
      return MockApi.Answer.json(200, "{\"data\":[" + String.format(card, "c" + page) + "],\"pagination\":{\"page\":"
          + page + ",\"pageSize\":1,\"hasMore\":" + (page < 3) + "}}");
    })) {
      List<String> ids = new ArrayList<>();
      for (PublicCampaignCard c : api.client(null).publicApi().campaigns().listAll()) {
        ids.add(c.id());
      }
      assertEquals(List.of("c1", "c2", "c3"), ids);
      assertNull(api.calls.get(0).header("Authorization"));
      assertThrows(IllegalStateException.class, () -> api.client(null).me().get());
    }
  }

  @Test
  void dryRunIsSentOnlyWhereSupported() throws Exception {
    try (MockApi api = new MockApi(call -> MockApi.Answer.json(200, "{\"data\":" + BRAND + "}"))) {
      ClickAmbassador client = api.client("ca_org_x");
      assertThrows(IllegalArgumentException.class,
          () -> client.brands().create(BrandsCreateParams.builder().name("Acme").build(), RequestOptions.dryRun()));
      assertEquals(0, api.calls.size());
      assertTrue(Operations.CAMPAIGNS_PUBLISH.dryRun());
      client.request("campaigns.publish", Map.of("id", "c 1"), RequestOptions.dryRun());
      assertEquals("/api/v1/campaigns/c%201/publish", api.calls.get(0).path());
      assertEquals("dry_run=true", api.calls.get(0).query());
    }
  }

  @Test
  void requestByIdSplitsPathQueryAndBodyAndReturnsTheWholeAnswer() throws Exception {
    try (MockApi api = new MockApi(call -> MockApi.Answer.json(200, "{\"data\":" + BRAND + "}"))) {
      ClickAmbassador client = api.client("ca_org_x");
      JsonNode answer = client.request("brands.update", Map.of("id", "b1", "name", "New"));
      assertEquals("Acme", answer.at("/data/name").asText());
      assertEquals("/api/v1/brands/b1", api.calls.get(0).path());
      assertEquals("{\"name\":\"New\"}", api.calls.get(0).body());
      assertThrows(IllegalArgumentException.class, () -> client.request("brands.update", Map.of("name", "New")));
      assertThrows(IllegalArgumentException.class, () -> client.request("nope.nothing", Map.of()));
    }
  }

  @Test
  void csvReportsAreAskedForAsCsv() throws Exception {
    try (MockApi api = new MockApi(call -> new MockApi.Answer(200, "creator,views\nann,3\n", Map.of("Content-Type", "text/csv")))) {
      String csv = api.client("ca_org_x").analytics().organization()
          .getCsv(AnalyticsOrganizationGetParams.builder().report("financial").build());
      assertEquals("creator,views\nann,3\n", csv);
      assertEquals("text/csv", api.calls.get(0).header("Accept"));
      assertEquals("report=financial", api.calls.get(0).query());
    }
  }

  @Test
  void environmentConfiguresTheClientAndArgumentsWin() throws Exception {
    try (MockApi api = new MockApi(call -> MockApi.Answer.json(200, "{\"data\":[]}"))) {
      Map<String, String> env = Map.of("CLICKAMBASSADOR_API_KEY", "ca_org_env", "CLICKAMBASSADOR_BASE_URL", api.url());
      ClickAmbassador.Builder fromEnv = ClickAmbassador.builder();
      fromEnv.env = env::get;
      fromEnv.build().brands().list();
      assertEquals("Bearer ca_org_env", api.calls.get(0).header("Authorization"));

      ClickAmbassador.Builder explicit = ClickAmbassador.builder().apiKey("ca_org_arg");
      explicit.env = env::get;
      explicit.build().brands().list();
      assertEquals("Bearer ca_org_arg", api.calls.get(1).header("Authorization"));
    }
  }
}
