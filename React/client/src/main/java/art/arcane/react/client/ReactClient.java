package art.arcane.react.client;

import art.arcane.react.client.data.ApiClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.hud.HudRenderer;
import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientProtocol;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.FrameCodec;
import art.arcane.react.client.protocol.FrameFragments;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.settings.ClientSettingsScreen;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiHost;
import art.arcane.react.client.ui.UiSurfaces;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The client entry point. The loader calls {@link #init} once, then {@link #joined}, {@link #left}, {@link #received},
 * {@link #tick} and {@link #renderHud} on the client thread. Handshake and fragment assembly live here; every other
 * frame goes to the listeners registered with {@link #listen}.
 */
public final class ReactClient {
  public static final int CLIENT_MASK = ClientCapabilities.ALL;

  private static final ClientSession SESSION = new ClientSession();
  private static final HudFeed FEED = new HudFeed();
  private static final ApiClient API = new ApiClient();
  private static final HudRenderer HUD = new HudRenderer();
  private static final FrameFragments FRAGMENTS = new FrameFragments();
  private static final FrameFragments.Assembler ASSEMBLER = new FrameFragments.Assembler(FrameLimits.MAX_S2C_FRAME_BYTES);
  private static final Map<Class<?>, List<Consumer<Object>>> LISTENERS = new ConcurrentHashMap<>();
  private static final List<Consumer<ClientSession>> SESSION_LISTENERS = new CopyOnWriteArrayList<>();
  private static final Map<ClientKeyBind, ClientKey> KEYS = new EnumMap<>(ClientKeyBind.class);
  private static volatile ClientPlatform platform;
  private static volatile boolean replaceVanilla;

  private ReactClient() {
  }

  public static synchronized void init(ClientPlatform clientPlatform) {
    if (platform != null) {
      return;
    }
    platform = clientPlatform;
    Lang.install((String key, Object[] args) -> clientPlatform.host().translate(key, args));
    for (ClientKeyBind bind : ClientKeyBind.values()) {
      KEYS.put(bind, clientPlatform.registerKey(bind));
    }
    FEED.install();
    API.install();
    HUD.install();
    MapClient.install();
  }

  public static ClientPlatform platform() {
    return platform;
  }

  public static UiHost host() {
    ClientPlatform current = platform;
    return current == null ? UiHost.NONE : current.host();
  }

  public static UiSurfaces surfaces() {
    ClientPlatform current = platform;
    return current == null ? UiSurfaces.ARRAY : current.surfaces();
  }

  public static ClientSession session() {
    return SESSION;
  }

  public static HudFeed feed() {
    return FEED;
  }

  public static ApiClient api() {
    return API;
  }

  public static HudRenderer hud() {
    return HUD;
  }

  /** The player joined a world or switched servers. */
  public static void joined() {
    resetSession();
    sendHello();
  }

  /** The player left the server. */
  public static void left() {
    resetSession();
  }

  /** One clientbound payload, a whole frame or a fragment. */
  public static void received(byte[] payload) {
    ServerFrame frame;
    try {
      byte[] whole = ASSEMBLER.accept(payload);
      if (whole == null) {
        return;
      }
      frame = FrameCodec.decodeServer(whole);
    } catch (ClientProtocolException exception) {
      warn("Dropped a React UI frame: " + exception.getMessage());
      return;
    }
    if (frame instanceof ServerFrame.Offer) {
      SESSION.offered();
      sendHello();
      notifySession();
    } else if (frame instanceof ServerFrame.Accept) {
      SESSION.accept((ServerFrame.Accept) frame);
      notifySession();
    } else if (frame instanceof ServerFrame.Reset) {
      SESSION.reset();
      notifySession();
    }
    List<Consumer<Object>> listeners = LISTENERS.get(frame.getClass());
    if (listeners != null) {
      for (Consumer<Object> listener : listeners) {
        listener.accept(frame);
      }
    }
  }

  /** Encodes, fragments and sends {@code frame}; false when no server channel is open. */
  public static boolean send(ClientFrame frame) {
    ClientPlatform current = platform;
    if (current == null || !current.transport().open()) {
      return false;
    }
    try {
      for (byte[] payload : FRAGMENTS.split(FrameCodec.encode(frame), current.transport().maxPayloadBytes())) {
        current.transport().send(payload);
      }
      return true;
    } catch (ClientProtocolException exception) {
      warn("Could not send a React UI frame: " + exception.getMessage());
      return false;
    }
  }

  /** Calls {@code listener} on the client thread for every received frame of {@code type}. */
  @SuppressWarnings("unchecked")
  public static <T extends ServerFrame> void listen(Class<T> type, Consumer<? super T> listener) {
    LISTENERS.computeIfAbsent(type, (Class<?> key) -> new CopyOnWriteArrayList<>()).add((Consumer<Object>) listener);
  }

  /** Calls {@code listener} after every session state change. */
  public static void onSession(Consumer<ClientSession> listener) {
    SESSION_LISTENERS.add(listener);
  }

  public static boolean replaceVanilla() {
    return replaceVanilla;
  }

  /** Whether React's HUD replaces the server's action bar monitor for this player. */
  public static void replaceVanilla(boolean value) {
    replaceVanilla = value;
    if (SESSION.state() == ClientSession.State.READY) {
      send(new ClientFrame.HudMode(value));
    }
  }

  public static void tick(long nowMs) {
    if (consume(ClientKeyBind.CONSOLE)) {
      ConsoleScreen.open();
    }
    if (consume(ClientKeyBind.HUD_EDIT)) {
      HUD.openEditor();
    }
    if (consume(ClientKeyBind.HUD_TOGGLE)) {
      HUD.toggle();
    }
    if (consume(ClientKeyBind.THEME)) {
      Tokens.cycleTheme();
    }
    if (consume(ClientKeyBind.SETTINGS)) {
      ClientSettingsScreen.open();
    }
    FEED.tick(nowMs);
    API.tick(nowMs);
    HUD.tick(nowMs);
  }

  public static void renderHud(UiDraw draw, long nowMs) {
    HUD.render(draw, nowMs);
  }

  private static boolean consume(ClientKeyBind bind) {
    ClientKey key = KEYS.get(bind);
    boolean pressed = false;
    while (key != null && key.consumeClick()) {
      pressed = true;
    }
    return pressed;
  }

  private static void sendHello() {
    send(new ClientFrame.Hello(ClientProtocol.VERSION, CLIENT_MASK, replaceVanilla));
  }

  private static void resetSession() {
    ASSEMBLER.reset();
    boolean changed = SESSION.state() != ClientSession.State.OFFLINE;
    SESSION.reset();
    if (changed) {
      notifySession();
    }
  }

  private static void notifySession() {
    for (Consumer<ClientSession> listener : SESSION_LISTENERS) {
      listener.accept(SESSION);
    }
  }

  private static void warn(String message) {
    ClientPlatform current = platform;
    if (current != null) {
      current.warn(message);
    }
  }
}
