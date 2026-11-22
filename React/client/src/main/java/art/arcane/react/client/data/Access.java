package art.arcane.react.client.data;

import art.arcane.react.api.web.dto.ActionDescriptorDto;
import art.arcane.react.client.protocol.ClientRole;

/** What a role may change, mirroring the scopes the server checks on each route. */
public final class Access {
  private Access() {
  }

  /** Profiler controls, snapshots, feature and tweak toggles and knobs, ordinary actions: {@code op:execute}. */
  public static boolean operate(ClientRole role) {
    return role.atLeast(ClientRole.OPERATOR);
  }

  /** Global configuration and presets: {@code admin}. */
  public static boolean admin(ClientRole role) {
    return role.atLeast(ClientRole.ADMIN);
  }

  /** Destructive actions also need {@code admin}. */
  public static boolean run(ClientRole role, ActionDescriptorDto action) {
    return action.destructive ? admin(role) : operate(role);
  }
}
