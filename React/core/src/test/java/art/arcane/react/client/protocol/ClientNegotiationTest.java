package art.arcane.react.client.protocol;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientNegotiationTest {
  @Test
  void versionIsTheLowerOfBoth() {
    assertEquals(1, ClientNegotiation.version(3, 1));
    assertEquals(0, ClientNegotiation.version(0, 1));
  }

  @Test
  void maskIsClientServerAndRole() {
    int viewer = ClientNegotiation.mask(ClientCapabilities.ALL, ClientCapabilities.ALL, ClientRole.VIEWER);
    assertTrue(ClientCapabilities.has(viewer, ClientCapabilities.HUD));
    assertFalse(ClientCapabilities.has(viewer, ClientCapabilities.OPERATE));
    assertEquals(ClientCapabilities.ALL, ClientNegotiation.mask(ClientCapabilities.ALL, ClientCapabilities.ALL, ClientRole.ADMIN));
    assertEquals(ClientCapabilities.HUD, ClientNegotiation.mask(ClientCapabilities.HUD | ClientCapabilities.ADMIN,
        ClientCapabilities.HUD, ClientRole.ADMIN));
  }

  @Test
  void rolesCarryTheirScopes() {
    assertEquals(java.util.Set.of("read"), ClientRole.VIEWER.scopes());
    assertEquals(java.util.Set.of("read", "op:execute", "admin"), ClientRole.ADMIN.scopes());
    assertTrue(ClientRole.ADMIN.atLeast(ClientRole.OPERATOR));
    assertFalse(ClientRole.VIEWER.atLeast(ClientRole.OPERATOR));
    assertEquals(ClientRole.OPERATOR, ClientRole.byCode(1));
    assertThrows(IllegalArgumentException.class, () -> ClientRole.byCode(3));
  }
}
