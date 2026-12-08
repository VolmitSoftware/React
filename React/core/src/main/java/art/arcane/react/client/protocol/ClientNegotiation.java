package art.arcane.react.client.protocol;

/** Both sides agree on the lower version and on the capabilities client, server and role all allow. */
public final class ClientNegotiation {
  private ClientNegotiation() {
  }

  public static int version(int clientVersion, int serverVersion) {
    return Math.max(0, Math.min(clientVersion, serverVersion));
  }

  public static int mask(int clientMask, int serverMask, ClientRole role) {
    int mask = clientMask & serverMask & role.mask() & ClientCapabilities.ALL;
    return (mask & ClientCapabilities.MAPS) == 0 ? mask & ~ClientCapabilities.MAP_PROJECTIONS : mask;
  }
}
