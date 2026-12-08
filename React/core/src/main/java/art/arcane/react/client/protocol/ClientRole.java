package art.arcane.react.client.protocol;

import java.util.Set;

/** What a negotiated player may do. The code is the {@code u8 role} of {@code Accept}. */
public enum ClientRole {
  VIEWER(0, ClientCapabilities.HUD | ClientCapabilities.API | ClientCapabilities.EVENTS | ClientCapabilities.MAPS
      | ClientCapabilities.SCREENS | ClientCapabilities.MAP_PROJECTIONS,
      Set.of("read")),
  OPERATOR(1, VIEWER.mask | ClientCapabilities.OPERATE, Set.of("read", "op:execute")),
  ADMIN(2, OPERATOR.mask | ClientCapabilities.ADMIN, Set.of("read", "op:execute", "admin"));

  private static final ClientRole[] BY_CODE = values();

  private final int code;
  private final int mask;
  private final Set<String> scopes;

  ClientRole(int code, int mask, Set<String> scopes) {
    this.code = code;
    this.mask = mask;
    this.scopes = scopes;
  }

  public int code() {
    return code;
  }

  /** The capabilities this role may negotiate. */
  public int mask() {
    return mask;
  }

  /** The web API scopes a client request carries for this role. */
  public Set<String> scopes() {
    return scopes;
  }

  public boolean atLeast(ClientRole other) {
    return code >= other.code;
  }

  public static ClientRole byCode(int code) {
    if (code < 0 || code >= BY_CODE.length) {
      throw new IllegalArgumentException("unknown role " + code);
    }
    return BY_CODE[code];
  }
}
