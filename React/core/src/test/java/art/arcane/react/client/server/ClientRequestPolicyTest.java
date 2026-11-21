package art.arcane.react.client.server;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ClientRequestPolicyTest {
  @Test
  void readsAndControlsPass() {
    Assertions.assertNull(ClientRequestPolicy.refusal("/api/v1/summary"));
    Assertions.assertNull(ClientRequestPolicy.refusal("/api/v1/metrics/range?ids=tps&from=0"));
    Assertions.assertNull(ClientRequestPolicy.refusal("/api/v1/snapshots/abc"));
    Assertions.assertNull(ClientRequestPolicy.refusal("/api/v1/profiler/tree?owner=react&minPercent=0.5"));
    Assertions.assertNull(ClientRequestPolicy.refusal("/api/v1/heatmaps?q=a%20b"));
  }

  @Test
  void browserOnlyRoutesAreRefused() {
    for (String path : new String[]{"/api/v1/pair", "/api/v1/network/register", "/api/v1/console/execute",
        "/api/v1/console", "/api/v1/logs", "/api/v1/logs?limit=5", "/api/v1/snapshots/abc/export",
        "/api/v1/PAIR", "/api/v1/logs/"}) {
      Assertions.assertEquals("client_refused", ClientRequestPolicy.refusal(path), path);
    }
  }

  @Test
  void disguisedPathsAreInvalid() {
    for (String path : new String[]{"/api/v1/c%6fnsole/execute", "/api/v1/logs;x", "/api/v1//logs",
        "/api/v1/x/../logs", "/api/v1/summary HTTP/1.1\r\nX: y", "/api/v2/summary", "/api/v1/é"}) {
      Assertions.assertEquals("invalid_path", ClientRequestPolicy.refusal(path), path);
    }
  }
}
