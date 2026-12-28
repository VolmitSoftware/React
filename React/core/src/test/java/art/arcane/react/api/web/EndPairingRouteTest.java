package art.arcane.react.api.web;

import art.arcane.react.api.web.network.NetworkProtocol;
import art.arcane.react.api.web.pairing.WebTokens;
import art.arcane.react.platform.WebHost;
import art.arcane.react.platform.WebMetricsSource;
import org.eclipse.jetty.http.HttpTester;
import org.eclipse.jetty.server.Connector;
import org.eclipse.jetty.server.LocalConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.time.Duration;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code DELETE /api/v1/token} on the real routes, through the in-process connector: no port is bound. */
class EndPairingRouteTest {
  private static final String PAGE = "https://react.volmitsoftware.com";

  @TempDir
  private File dataFolder;
  private ReactWebServer server;
  private LocalConnector connector;

  @BeforeEach
  void start() throws Exception {
    WebConfiguration configuration = new WebConfiguration();
    configuration.setListenerEnabled(false);
    server = new ReactWebServer(new MinimalHost()) {
      @Override
      protected void executeAsync(Runnable runnable) {
        Thread.ofVirtual().start(runnable);
      }
    };
    server.setConfig(configuration);
    server.setDataFolder(dataFolder);
    server.setAuditLog(audit());
    server.start();
    server.postStart();
    server.awaitStart(5000L);
    connector = Stream.of(server.getApp().jettyServer().server().getConnectors())
        .filter((Connector each) -> each instanceof LocalConnector)
        .map((Connector each) -> (LocalConnector) each)
        .findFirst().orElseThrow();
    assertEquals(1, server.getApp().jettyServer().server().getConnectors().length, "nothing but the in-process connector");
  }

  @AfterEach
  void stop() {
    server.stop();
  }

  @Test
  void aBrowserEndsItsOwnPairingWithoutACounter() throws Exception {
    String own = bearer(WebRole.VIEWER, "console");
    String other = bearer(WebRole.VIEWER, "console");

    HttpTester.Response ended = send("DELETE", "/api/v1/token", own);

    assertEquals(204, ended.getStatus());
    assertEquals("", ended.getContent() == null ? "" : ended.getContent());
    assertEquals(PAGE, ended.get("Access-Control-Allow-Origin"));
    assertEquals(401, send("GET", "/api/v1/whoami", own).getStatus());
    assertTrue(send("GET", "/api/v1/whoami", own).getContent().contains("token_revoked"));
    assertEquals(200, send("GET", "/api/v1/whoami", other).getStatus(), "only its own");
    assertTrue(audit().tail(1).get(0).contains("\"actor\":\"web:" + own.substring(0, own.indexOf('.')) + "\",\"op\":\"revoke\""));
  }

  @Test
  void aRepeatGetsTheSameAnswer() throws Exception {
    String own = bearer(WebRole.OPERATOR, "console");
    assertEquals(204, send("DELETE", "/api/v1/token", own).getStatus());
    assertEquals(204, send("DELETE", "/api/v1/token", own).getStatus());
  }

  @Test
  void aTokenTheServerDoesNotKnowIsRefused() throws Exception {
    assertEquals(401, send("DELETE", "/api/v1/token", null).getStatus());
    assertEquals(401, send("DELETE", "/api/v1/token", "tok_AAAAAAAAAAAAAAAA." + "A".repeat(43)).getStatus());
    assertEquals(0, server.getTokens().list().size());
  }

  @Test
  void theTokenOfTheNetworkStays() throws Exception {
    String network = bearer(WebRole.ADMIN, NetworkProtocol.TOKEN_ISSUER);

    assertEquals(403, send("DELETE", "/api/v1/token", network).getStatus());
    assertEquals(1, server.getTokens().list().size());
  }

  private HttpTester.Response send(String method, String path, String bearer) throws Exception {
    String request = method + " " + path + " HTTP/1.1\r\nHost: localhost\r\nOrigin: " + PAGE + "\r\n"
        + (bearer == null ? "" : "Authorization: Bearer " + bearer + "\r\n") + "Connection: close\r\n\r\n";
    return HttpTester.parseResponse(connector.getResponse(request));
  }

  private String bearer(WebRole role, String issuer) throws Exception {
    WebTokens tokens = server.getTokens();
    WebTokens.Link link = tokens.pair(new WebTokens.Grant("", role.scopes(), Duration.ofDays(1), issuer, Optional.empty()));
    return tokens.redeem(link.tokenId(), link.secret(), Optional.empty()).bearer();
  }

  private AuditLog audit() {
    return new AuditLog(dataFolder) {
      @Override
      protected void schedule(Runnable task) {
        task.run();
      }
    };
  }

  private record MinimalHost() implements WebHost {
    @Override
    public Optional<WebConfiguration> loadConfiguration() {
      return Optional.empty();
    }

    @Override
    public WebMetricsSource metrics() {
      return WebMetricsSource.empty();
    }
  }
}
