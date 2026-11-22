package art.arcane.react.client.data;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.protocol.BodyCodec;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.ui.Motion;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * The web API over {@code Request} and {@code Response} frames, cached per path. Polled handles refresh while something
 * reads them; one left unread for {@link #IDLE_MS} stops refreshing. Bodies decode off the client thread and land on
 * the next {@link #tick}. A typed handle gets the {@code data} member of the server's envelope, or the whole body when
 * there is no envelope. A type with its own {@code data} property, and {@code JsonNode}, get the whole body.
 */
public final class ApiClient {
  /** A polled handle nobody read for this long stops refreshing. */
  public static final long IDLE_MS = 2_000L;
  /** Longer than the server's own 15 s limit, so its 504 normally arrives first. */
  public static final long TIMEOUT_MS = 20_000L;
  /** The server runs at most this many tunnel requests per player and answers 429 past it. */
  public static final int MAX_IN_FLIGHT = 2;
  public static final int STATUS_BUSY = 429;
  /** How long a request the server turned away as busy waits before it goes again. */
  public static final long BUSY_RETRY_MS = 500L;

  private final Predicate<ClientFrame> sender;
  private final BooleanSupplier ready;
  private final LongSupplier clock;
  private final Executor decoder;
  private final Map<String, ApiHandle<?>> cache = new HashMap<>();
  private final Map<Integer, ApiHandle<?>> inFlight = new HashMap<>();
  private final Deque<ApiHandle<?>> waiting = new ArrayDeque<>();
  private final Queue<Runnable> landed = new ConcurrentLinkedQueue<>();
  private final List<ApiHandle<?>> scratch = new ArrayList<>();
  private Revisions revisions;
  private int nextId = 1;

  public ApiClient() {
    this(ReactClient::send, () -> ReactClient.session().has(ClientCapabilities.API), Motion::now,
        decoderThread());
  }

  ApiClient(Predicate<ClientFrame> sender, BooleanSupplier ready, LongSupplier clock, Executor decoder) {
    this.sender = sender;
    this.ready = ready;
    this.clock = clock;
    this.decoder = decoder;
  }

  /** Registers frame listeners; called once from {@code ReactClient.init}. */
  public void install() {
    ReactClient.listen(ServerFrame.Response.class, this::received);
    ReactClient.listen(ServerFrame.Revisions.class, this::revisions);
    ReactClient.onSession((ClientSession session) -> sessionChanged());
  }

  public void tick(long nowMs) {
    long now = clock.getAsLong();
    Runnable result;
    while ((result = landed.poll()) != null) {
      result.run();
    }
    if (!inFlight.isEmpty()) {
      scratch.clear();
      for (ApiHandle<?> handle : inFlight.values()) {
        if (now - handle.sentAtMs >= TIMEOUT_MS) {
          scratch.add(handle);
        }
      }
      for (ApiHandle<?> handle : scratch) {
        inFlight.remove(handle.requestId);
        sender.test(new ClientFrame.Cancel(handle.requestId));
        handle.failed(ApiHandle.STATUS_UNREACHABLE, "", now);
      }
    }
    if (!ready.getAsBoolean()) {
      return;
    }
    for (int count = waiting.size(); count > 0 && inFlight.size() < MAX_IN_FLIGHT; count--) {
      ApiHandle<?> handle = waiting.poll();
      if (handle.due(now)) {
        dispatch(handle, now);
      } else {
        waiting.add(handle);
      }
    }
    for (ApiHandle<?> handle : cache.values()) {
      if (inFlight.size() >= MAX_IN_FLIGHT) {
        return;
      }
      if (handle.usedAtMs() != Long.MIN_VALUE && now - handle.usedAtMs() <= IDLE_MS && handle.due(now)) {
        dispatch(handle, now);
      }
    }
  }

  /** A handle that refetches {@code path} once its value is older than {@code maxAgeMs}. */
  @SuppressWarnings("unchecked")
  public <T> ApiHandle<T> get(String path, Class<T> type, long maxAgeMs) {
    String key = path + '\n' + type.getName();
    ApiHandle<?> existing = cache.get(key);
    if (existing != null) {
      return (ApiHandle<T>) existing;
    }
    ApiHandle<T> handle = new ApiHandle<>(path, type, RequestMethod.GET, new byte[0], Math.max(0L, maxAgeMs), clock);
    cache.put(key, handle);
    return handle;
  }

  /**
   * A one-shot request; {@code body} is serialized to JSON, null for none. It waits its turn behind
   * {@link #MAX_IN_FLIGHT} requests already out.
   */
  public <T> ApiHandle<T> send(RequestMethod method, String path, Object body, Class<T> type) {
    byte[] bytes;
    try {
      bytes = body == null ? new byte[0] : Json.MAPPER.writeValueAsBytes(body);
    } catch (IOException exception) {
      ApiHandle<T> broken = new ApiHandle<>(path, type, method, new byte[0], Long.MAX_VALUE, clock);
      broken.failed(ApiHandle.STATUS_UNREACHABLE, exception.getMessage(), clock.getAsLong());
      return broken;
    }
    ApiHandle<T> handle = new ApiHandle<>(path, type, method, bytes, Long.MAX_VALUE, clock);
    if (ready.getAsBoolean()) {
      if (inFlight.size() < MAX_IN_FLIGHT && waiting.isEmpty()) {
        dispatch(handle, clock.getAsLong());
      } else {
        waiting.add(handle);
      }
    } else {
      handle.failed(ApiHandle.STATUS_UNREACHABLE, "", clock.getAsLong());
    }
    return handle;
  }


  private void dispatch(ApiHandle<?> handle, long now) {
    int id = nextId;
    nextId = nextId == Integer.MAX_VALUE >>> 4 ? 1 : nextId + 1;
    if (!sender.test(new ClientFrame.Request(id, handle.method(), handle.path(), handle.body()))) {
      handle.failed(ApiHandle.STATUS_UNREACHABLE, "", now);
      return;
    }
    handle.sent(id, now);
    inFlight.put(id, handle);
  }

  void received(ServerFrame.Response response) {
    ApiHandle<?> handle = inFlight.remove(response.id());
    if (handle == null) {
      return;
    }
    decoder.execute(() -> landed.add(decode(handle, response)));
  }

  private <T> Runnable decode(ApiHandle<T> handle, ServerFrame.Response response) {
    int status = response.status();
    try {
      byte[] json = BodyCodec.decode(response.encoding(), response.body(), FrameLimits.MAX_S2C_FRAME_BYTES);
      JsonNode root = json.length == 0 ? null : Json.MAPPER.readTree(json);
      if (status == STATUS_BUSY) {
        return () -> finish(handle, () -> retry(handle));
      }
      if (status < 200 || status >= 300) {
        String message = root == null ? "" : root.path("error").path("message").asText("");
        return () -> finish(handle, () -> handle.failed(status, message, clock.getAsLong()));
      }
      T value;
      if (handle.type() == JsonNode.class) {
        value = handle.type().cast(root);
      } else if (Json.enveloped(handle.type())) {
        value = root == null ? null : Json.MAPPER.treeToValue(root, handle.type());
      } else {
        JsonNode data = root == null ? null : root.has("data") ? root.get("data") : root;
        value = data == null || data.isNull() ? null : Json.MAPPER.treeToValue(data, handle.type());
      }
      return () -> finish(handle, () -> handle.loaded(value, status, clock.getAsLong()));
    } catch (ClientProtocolException | IOException | IllegalArgumentException exception) {
      String message = exception.getMessage();
      return () -> finish(handle, () -> handle.failed(status, message, clock.getAsLong()));
    }
  }

  private void retry(ApiHandle<?> handle) {
    handle.busy(clock.getAsLong() + BUSY_RETRY_MS);
    if (!cache.containsValue(handle)) {
      waiting.add(handle);
    }
  }

  /** Applies a decoded answer unless the handle was cleared or re-sent while it decoded. */
  private void finish(ApiHandle<?> handle, Runnable apply) {
    if (handle.inFlight() && !inFlight.containsKey(handle.requestId)) {
      apply.run();
    }
  }

  void revisions(ServerFrame.Revisions frame) {
    Revisions next;
    try {
      next = Json.MAPPER.readValue(frame.json(), Revisions.class);
    } catch (IOException exception) {
      return;
    }
    Revisions previous = revisions;
    revisions = next;
    if (previous == null) {
      return;
    }
    invalidateWhen(previous.features != next.features, "/api/v1/features");
    invalidateWhen(previous.tweaks != next.tweaks, "/api/v1/tweaks");
    invalidateWhen(previous.config != next.config, "/api/v1/config");
    invalidateWhen(previous.worlds != next.worlds, "/api/v1/worlds");
    invalidateWhen(previous.packs != next.packs, "/api/v1/plugin-api-packs");
    invalidateWhen(previous.actions != next.actions, "/api/v1/actions");
    invalidateWhen(previous.owners != next.owners, "/api/v1/owners");
  }

  private void invalidateWhen(boolean changed, String prefix) {
    if (!changed) {
      return;
    }
    for (ApiHandle<?> handle : cache.values()) {
      if (handle.path().startsWith(prefix)) {
        handle.invalidate();
      }
    }
  }

  void sessionChanged() {
    landed.clear();
    inFlight.clear();
    for (ApiHandle<?> handle : waiting) {
      handle.failed(ApiHandle.STATUS_UNREACHABLE, "", clock.getAsLong());
    }
    waiting.clear();
    revisions = null;
    for (ApiHandle<?> handle : cache.values()) {
      handle.clear();
    }
  }

  private static Executor decoderThread() {
    return Executors.newSingleThreadExecutor((Runnable runnable) -> {
      Thread thread = new Thread(runnable, "React UI decode");
      thread.setDaemon(true);
      return thread;
    });
  }

  /** The {@code WebRevisions.Snapshot} counters. */
  static final class Revisions {
    public long features;
    public long tweaks;
    public long config;
    public long worlds;
    public long packs;
    public long actions;
    public long owners;
  }
}
