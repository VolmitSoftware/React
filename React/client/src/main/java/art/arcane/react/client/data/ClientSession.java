package art.arcane.react.client.data;

import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.ServerFrame;

/** The negotiated connection to the current server. Only {@code ReactClient} changes it, on the client thread. */
public final class ClientSession {
  private volatile State state = State.OFFLINE;
  private volatile ClientRole role = ClientRole.VIEWER;
  private volatile String serverName = "";
  private volatile String platform = "";
  private volatile String ownerNoun = "";
  private volatile String reactVersion = "";
  private volatile int version;
  private volatile int mask;

  public State state() {
    return state;
  }

  public ClientRole role() {
    return role;
  }

  public String serverName() {
    return serverName;
  }

  public String platform() {
    return platform;
  }

  /** "Mod" or "Plugin", as the server names its owners. */
  public String ownerNoun() {
    return ownerNoun;
  }

  public String reactVersion() {
    return reactVersion;
  }

  public int version() {
    return version;
  }

  public int mask() {
    return mask;
  }

  /** True when the session is ready and negotiated {@code capability}. */
  public boolean has(int capability) {
    return state == State.READY && ClientCapabilities.has(mask, capability);
  }

  public void offered() {
    if (state == State.OFFLINE) {
      state = State.OFFERED;
    }
  }

  public void accept(ServerFrame.Accept accept) {
    version = accept.version();
    mask = accept.mask();
    serverName = accept.serverName();
    platform = accept.platform();
    ownerNoun = accept.ownerNoun();
    reactVersion = accept.reactVersion();
    role = accept.role();
    state = State.READY;
  }

  public void reset() {
    state = State.OFFLINE;
    role = ClientRole.VIEWER;
    serverName = "";
    platform = "";
    ownerNoun = "";
    reactVersion = "";
    version = 0;
    mask = 0;
  }

  public enum State {
    OFFLINE,
    OFFERED,
    READY
  }
}
