import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.clickambassador.ClickAmbassador;
import com.clickambassador.errors.UnauthorizedException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Runs against the live API using only what needs no credentials. Skipped when it cannot be reached. */
class LiveExampleTest {
  @BeforeAll
  static void online() {
    boolean reachable;
    try {
      HttpRequest probe = HttpRequest.newBuilder(URI.create(ClickAmbassador.DEFAULT_BASE_URL + "/api/v1/operations"))
          .timeout(Duration.ofSeconds(10)).build();
      reachable = HttpClient.newHttpClient().send(probe, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
    } catch (Exception e) {
      reachable = false;
    }
    assumeTrue(reachable, "the live API is not reachable");
  }

  private static ClickAmbassador client(String apiKey) {
    return ClickAmbassador.builder().apiKey(apiKey).baseUrl(ClickAmbassador.DEFAULT_BASE_URL).build();
  }

  @Test
  void thePublicExampleRuns() {
    PublicMarketplace.main(new String[0]);
  }

  @Test
  void theOperationsIndexAndThePublicReadsDecode() {
    ClickAmbassador client = client(null);
    assertFalse(client.operations().list().isEmpty());
    assertFalse(client.publicApi().levels().list().levels().isEmpty());
    client.publicApi().categories().list();
    client.publicApi().industries().list();
    client.publicApi().companies().list();
    client.publicApi().creators().list();
  }

  @Test
  void aWrongTokenIsUnauthorized() {
    UnauthorizedException e = assertThrows(UnauthorizedException.class, () -> client("ca_org_not_a_token").me().get());
    assertEquals(401, e.status());
    assertEquals("unauthorized", e.code());
  }
}
