package art.arcane.react.client.server;

import art.arcane.react.api.web.WebAuth;
import art.arcane.react.api.web.WebError;
import art.arcane.react.api.web.pairing.WebToken;
import art.arcane.react.client.link.ApiResponse;
import art.arcane.react.client.protocol.ClientRole;
import io.javalin.Javalin;
import org.eclipse.jetty.server.HttpConnectionFactory;
import org.eclipse.jetty.server.LocalConnector;
import org.eclipse.jetty.server.ServerConnector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Set;

class LocalApiTunnelTest {
  private final ClientTokens tokens = new ClientTokens();
  private LocalConnector local;
  private Javalin app;
  private LocalApiTunnel tunnel;

  @BeforeEach
  void start() {
    app = Javalin.create(cfg -> {
      cfg.jetty.addConnector((server, http) -> {
        ServerConnector connector = new ServerConnector(server);
        connector.setHost("127.0.0.1");
        connector.setPort(0);
        return connector;
      });
      cfg.jetty.addConnector((server, http) -> {
        local = new LocalConnector(server, new HttpConnectionFactory(http));
        return local;
      });
    });
    app.exception(WebError.class, (WebError error, io.javalin.http.Context ctx) -> ctx.status(error.status()).json(error.body()));
    app.before(new ClientTokenGate(tokens));
    app.get("/api/v1/summary", ctx -> {
      WebAuth.requireScope(ctx, "read");
      WebToken token = ctx.attribute("token");
      ctx.result("{\"actor\":\"" + token.id() + "\",\"issuer\":\"" + token.issuer() + "\",\"q\":\"" + ctx.queryParam("q") + "\"}");
    });
    app.post("/api/v1/profiler", ctx -> {
      WebAuth.requireScope(ctx, "admin");
      ctx.result("{\"echo\":" + ctx.body() + "}");
    });
    app.get("/api/v1/logs", ctx -> ctx.result("{\"lines\":[]}"));
    app.get("/api/v1/slow", ctx -> {
      Thread.sleep(2_000L);
      ctx.result("{}");
    });
    app.start();
    tunnel = new LocalApiTunnel(() -> local, tokens, 500L);
  }

  @AfterEach
  void stop() {
    app.stop();
  }

  @Test
  void aViewerReadsWithTheClientActor() {
    ApiResponse response = tunnel.request(ClientRole.VIEWER.scopes(), "client:Steve", "GET", "/api/v1/summary?q=x", new byte[0]);

    Assertions.assertEquals(200, response.status());
    Assertions.assertEquals("{\"actor\":\"client:Steve\",\"issuer\":\"client\",\"q\":\"x\"}", text(response));
  }

  @Test
  void aViewerIsRefusedAMutationAndAnAdminIsNot() {
    byte[] body = "{\"action\":\"start\"}".getBytes(StandardCharsets.UTF_8);

    Assertions.assertEquals(403, tunnel.request(ClientRole.VIEWER.scopes(), "client:Steve", "POST", "/api/v1/profiler", body).status());
    ApiResponse admin = tunnel.request(ClientRole.ADMIN.scopes(), "client:Alex", "POST", "/api/v1/profiler", body);
    Assertions.assertEquals(200, admin.status());
    Assertions.assertEquals("{\"echo\":{\"action\":\"start\"}}", text(admin));
  }

  @Test
  void browserOnlyRoutesNeverReachTheServer() {
    ApiResponse response = tunnel.request(ClientRole.ADMIN.scopes(), "client:Alex", "GET", "/api/v1/logs", new byte[0]);

    Assertions.assertEquals(403, response.status());
    Assertions.assertTrue(text(response).contains("client_refused"));
  }

  @Test
  void aSlowRouteTimesOut() {
    Assertions.assertEquals(504, tunnel.request(Set.of("read"), "client:Steve", "GET", "/api/v1/slow", new byte[0]).status());
  }

  @Test
  void theClientHeaderIsRefusedOnASocket() throws Exception {
    String secret = tokens.secret("client:Steve", ClientRole.ADMIN.scopes());
    HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + app.port() + "/api/v1/summary"))
        .header(ClientTokens.HEADER, secret)
        .GET()
        .build();

    HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

    Assertions.assertEquals(401, response.statusCode());
  }

  @Test
  void anUnknownSecretIsUnauthorized() {
    LocalApiTunnel forged = new LocalApiTunnel(() -> local, new ClientTokens(), 2_000L);
    ClientTokens other = new ClientTokens();
    Assertions.assertNotEquals(other.secret("a", Set.of("read")), tokens.secret("a", Set.of("read")));
    Assertions.assertEquals(401, forged.request(Set.of("read"), "client:Steve", "GET", "/api/v1/summary", new byte[0]).status());
  }

  @Test
  void noConnectorAnswersUnavailable() {
    LocalApiTunnel stopped = new LocalApiTunnel(() -> null, tokens, 500L);
    Assertions.assertEquals(503, stopped.request(Set.of("read"), "client:Steve", "GET", "/api/v1/summary", new byte[0]).status());
  }

  private static String text(ApiResponse response) {
    return new String(response.body(), StandardCharsets.UTF_8);
  }
}
