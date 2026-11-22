package art.arcane.react.client.screen.controls;

import art.arcane.react.api.web.dto.ActionDescriptorDto;
import art.arcane.react.client.data.Access;
import art.arcane.react.client.protocol.ClientRole;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccessTest {
  @Test
  void rolesMatchTheServerScopes() {
    ActionDescriptorDto safe = new ActionDescriptorDto();
    ActionDescriptorDto destructive = new ActionDescriptorDto();
    destructive.destructive = true;
    assertFalse(Access.operate(ClientRole.VIEWER));
    assertFalse(Access.run(ClientRole.VIEWER, safe));
    assertTrue(Access.operate(ClientRole.OPERATOR));
    assertTrue(Access.run(ClientRole.OPERATOR, safe));
    assertFalse(Access.run(ClientRole.OPERATOR, destructive));
    assertFalse(Access.admin(ClientRole.OPERATOR));
    assertTrue(Access.run(ClientRole.ADMIN, destructive));
    assertTrue(Access.admin(ClientRole.ADMIN));
  }
}
