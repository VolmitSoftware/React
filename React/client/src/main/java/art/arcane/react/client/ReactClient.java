package art.arcane.react.client;

import art.arcane.react.client.data.ApiClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.hud.HudQa;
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
import art.arcane.react.client.screen.Places;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiHost;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiSurfaces;

import java.util.ArrayDeque;
import java.util.Arrays;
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
  /** Payloads per second kept under the server's limit, so bursts queue here instead of costing a reset. */
  private static final int SEND_BUDGET = FrameLimits.MAX_FRAMES_PER_SECOND - 8;
  private static final int MAX_QUEUED = 512;
  private static final long[] SENT_AT = new long[SEND_BUDGET];
  private static final ArrayDeque<byte[]> QUEUED = new ArrayDeque<>();
  private static int sentCursor;
  private static volatile ClientPlatform platform;
  private static volatile boolean replaceVanilla;
  private static volatile boolean monitorVisible;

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
    Places.install();
    ConsoleScreen.install();
    HudQa.install();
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
      List<byte[]> payloads = FRAGMENTS.split(FrameCodec.encode(frame), current.transport().maxPayloadBytes());
      synchronized (QUEUED) {
        if (QUEUED.size() + payloads.size() > MAX_QUEUED) {
          warn("Dropped a React UI frame: the send queue is full");
          return false;
        }
        QUEUED.addAll(payloads);
        drain(current, Motion.now());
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

  /** The key {@code bind} is bound to now, so screens can honour it while the game ignores key mappings. */
  public static int boundKey(ClientKeyBind bind) {
    ClientKey key = KEYS.get(bind);
    return key == null ? UiKeys.UNBOUND : key.boundKey();
  }

  public static boolean replaceVanilla() {
    return replaceVanilla;
  }

  /**
   * Whether React's HUD replaces the server's action bar monitor for this player, and whether the HUD shows its
   * monitor; the server hears of a change, or of both again when {@code always}.
   */
  public static void hudMode(boolean replace, boolean monitor, boolean always) {
    boolean changed = replace != replaceVanilla || monitor != monitorVisible;
    replaceVanilla = replace;
    monitorVisible = monitor;
    if ((changed || always) && SESSION.state() == ClientSession.State.READY) {
      send(new ClientFrame.HudMode(replace, monitor));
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
    if (consume(ClientKeyBind.PALETTE)) {
      ConsoleScreen.openPalette();
    }
    ClientPlatform current = platform;
    if (current != null && current.transport().open()) {
      synchronized (QUEUED) {
        drain(current, Motion.now());
      }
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

  private static void drain(ClientPlatform current, long nowMs) {
    while (!QUEUED.isEmpty()) {
      long oldest = SENT_AT[sentCursor];
      if (oldest != 0L && nowMs - oldest < 1000L) {
        return;
      }
      SENT_AT[sentCursor] = nowMs;
      sentCursor = (sentCursor + 1) % SENT_AT.length;
      current.transport().send(QUEUED.poll());
    }
  }

  private static void sendHello() {
    send(new ClientFrame.Hello(ClientProtocol.VERSION, CLIENT_MASK, replaceVanilla));
  }

  private static void resetSession() {
    ASSEMBLER.reset();
    synchronized (QUEUED) {
      QUEUED.clear();
      Arrays.fill(SENT_AT, 0L);
    }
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
