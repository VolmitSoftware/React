package art.arcane.react.client.server.maps;

import art.arcane.react.api.rendering.MapDelivery;
import art.arcane.react.api.rendering.MapRendererRegistry;
import art.arcane.react.api.rendering.MapRuntime;
import art.arcane.react.api.rendering.MapRuntimeConfig;
import art.arcane.react.api.rendering.ProjectedMapRenderer;
import art.arcane.react.api.rendering.ReactRenderer;
import art.arcane.react.api.web.WebLog;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.MapProjection;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.platform.MapRenderTarget;
import art.arcane.react.platform.PlatformScheduler;
import art.arcane.react.platform.ReactPlatform;
import art.arcane.react.platform.ReactPlatforms;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Updates client map views on the platform's global thread while any view is open. Chart views sample their data at
 * a bounded cadence. Pixel views use the held-map redraw interval. Both share the player's map byte budget.
 */
public final class ClientMapService implements ClientMapsHandler {
  static final String CLOSED_UNAVAILABLE = "unavailable";
  static final String CLOSED_UNKNOWN = "unknown";
  static final String CLOSED_LIMIT = "limit";
  static final String CLOSED_GRID = "grid";
  static final String CLOSED_STOPPED = "stopped";
  /** Virtual map ids count down from here, below any id a world or the item tags hand out. */
  private static final int FIRST_VIRTUAL_ID = -1_000_000;
  /** How long one listing answers every {@code MapList}; renderers come and go rarely. */
  private static final long LISTING_REUSE_MS = 10_000L;

  private final Supplier<MapRuntime<?>> runtime;
  private final Predicate<Runnable> scheduleNextTick;
  private final LongSupplier clock;
  private final IntSupplier bytesPerSecond;
  private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
  private final MapDelivery delivery = new MapDelivery();
  private final AtomicInteger virtualIds = new AtomicInteger(FIRST_VIRTUAL_ID);
  private final AtomicBoolean scheduled = new AtomicBoolean();
  private volatile Listing listing;

  /**
   * {@code scheduleNextTick} runs {@link #tick} once on the next server tick and answers false when it cannot;
   * {@code bytesPerSecond} is each player's map allowance, read on every tick.
   */
  public ClientMapService(Supplier<MapRuntime<?>> runtime, Predicate<Runnable> scheduleNextTick, LongSupplier clock,
      IntSupplier bytesPerSecond) {
    this.runtime = runtime;
    this.scheduleNextTick = scheduleNextTick;
    this.clock = clock;
    this.bytesPerSecond = bytesPerSecond;
  }

  static ClientMapService platform(IntSupplier bytesPerSecond) {
    return new ClientMapService(MapRuntime::current, ClientMapService::global, System::currentTimeMillis, bytesPerSecond);
  }

  private static boolean global(Runnable task) {
    ReactPlatform platform = ReactPlatforms.getOrNull();
    if (platform == null) {
      return false;
    }
    PlatformScheduler scheduler = platform.scheduler();
    return scheduler.isActive() && !scheduler.isStopping() && scheduler.global(task, 1);
  }

  @Override
  public void received(UUID playerId, ClientFrame frame, ClientMapsSink sink) {
    received(playerId, frame, false, sink);
  }

  @Override
  public void received(UUID playerId, ClientFrame frame, boolean projections, ClientMapsSink sink) {
    if (frame instanceof ClientFrame.MapList) {
      sink.send(new ServerFrame.MapListing(listing()));
    } else if (frame instanceof ClientFrame.MapOpen) {
      open(playerId, (ClientFrame.MapOpen) frame, projections, sink);
    } else if (frame instanceof ClientFrame.MapClose) {
      Session session = sessions.get(playerId);
      if (session != null) {
        session.close(((ClientFrame.MapClose) frame).handle());
      }
    }
  }

  @Override
  public void left(UUID playerId) {
    Session session = sessions.remove(playerId);
    if (session != null) {
      session.closeAll();
    }
  }

  @Override
  public void stop() {
    for (UUID playerId : sessions.keySet()) {
      left(playerId);
    }
  }

  /** Composes due views and sends what each player has not seen. Runs on the global thread. */
  public void tick() {
    scheduled.set(false);
    long now = clock.getAsLong();
    MapRuntime<?> active = runtime.get();
    if (active == null || !active.isActive()) {
      for (Map.Entry<UUID, Session> entry : sessions.entrySet()) {
        entry.getValue().closeAll(CLOSED_STOPPED);
      }
      sessions.clear();
      return;
    }
    MapRuntimeConfig config = active.config();
    long intervalMs = Math.max(0L, config.getHeldMapRedrawIntervalMs());
    int tileBudget = Math.max(1, config.getMegamapMaxTiles());
    MapRendererRegistry registry = active.registry();
    int rate = bytesPerSecond.getAsInt();
    for (Map.Entry<UUID, Session> entry : sessions.entrySet()) {
      Session session = entry.getValue();
      for (Map.Entry<Integer, ServedMapView> open : session.views.entrySet()) {
        ServedMapView view = open.getValue();
        if (!session.budget.ready(now, rate)) {
          break;
        }
        ServerFrame frame;
        try {
          frame = view.update(registry, intervalMs, tileBudget, now);
        } catch (RuntimeException failure) {
          WebLog.warn("React client map view failed for " + entry.getKey(), failure);
          if (session.views.remove(open.getKey(), view)) {
            view.close();
            session.sink.send(new ServerFrame.MapClosed(open.getKey(), CLOSED_UNAVAILABLE));
          }
          continue;
        }
        if (frame == null || session.views.get(open.getKey()) != view) {
          continue;
        }
        if (!session.sink.send(frame)) {
          left(entry.getKey());
          break;
        }
        if (frame instanceof ServerFrame.MapClosed && session.views.remove(open.getKey(), view)) {
          view.close();
        }
        session.budget.spend(frameBytes(frame));
      }
    }
    sessions.values().removeIf((Session session) -> session.views.isEmpty());
    if (!sessions.isEmpty()) {
      schedule();
    }
  }

  private static int frameBytes(ServerFrame frame) {
    if (!(frame instanceof ServerFrame.MapData data)) {
      return frame instanceof ServerFrame.MapFrame pixels ? pixels.paletteIndices().length + 16 : 32;
    }
    MapProjection projection = data.projection();
    int bytes = 16 + textBytes(projection.title());
    if (projection instanceof MapProjection.Trend trend) {
      return bytes + textBytes(trend.value()) + textBytes(trend.low()) + textBytes(trend.high())
          + 4 * trend.samples().size();
    }
    MapProjection.Bars bars = (MapProjection.Bars) projection;
    bytes += textBytes(bars.status());
    for (MapProjection.Bar row : bars.rows()) {
      bytes += textBytes(row.label()) + textBytes(row.value()) + 4;
    }
    return bytes;
  }

  private static int textBytes(String text) {
    return 2 + text.getBytes(StandardCharsets.UTF_8).length;
  }

  private void open(UUID playerId, ClientFrame.MapOpen open, boolean projections, ClientMapsSink sink) {
    MapRuntime<?> active = runtime.get();
    if (active == null || !active.isActive()) {
      sink.send(new ServerFrame.MapClosed(open.handle(), CLOSED_UNAVAILABLE));
      return;
    }
    if (open.gridW() * open.gridH() > Math.max(1, active.config().getMegamapMaxTiles())) {
      sink.send(new ServerFrame.MapClosed(open.handle(), CLOSED_GRID));
      return;
    }
    ReactRenderer renderer = active.registry().resolve(open.rendererId());
    if (renderer == null || MapRendererRegistry.isUnknown(renderer.getId())) {
      sink.send(new ServerFrame.MapClosed(open.handle(), CLOSED_UNKNOWN));
      return;
    }
    Session session = sessions.computeIfAbsent(playerId,
        (UUID id) -> new Session(sink, new MapByteBudget(clock.getAsLong(), bytesPerSecond.getAsInt())));
    session.sink = sink;
    session.close(open.handle());
    if (session.views.size() >= FrameLimits.MAX_MAP_HANDLES) {
      sink.send(new ServerFrame.MapClosed(open.handle(), CLOSED_LIMIT));
      return;
    }
    ServedMapView view = projections && renderer instanceof ProjectedMapRenderer projected
        ? new ProjectedMapView(open.handle(), projected, new MapRenderTarget(virtualIds.getAndDecrement(), null, playerId),
            open.gridW() * FrameLimits.MAP_TILE_PIXELS)
        : new VirtualMapView(open.handle(), renderer, open.gridW(), open.gridH(), playerId, delivery,
            virtualIds::getAndDecrement);
    session.views.put(open.handle(), view);
    sessions.putIfAbsent(playerId, session);
    schedule();
  }

  private byte[] listing() {
    MapRuntime<?> active = runtime.get();
    MapRendererRegistry registry = active == null || !active.isActive() ? null : active.registry();
    long now = clock.getAsLong();
    int size = registry == null ? 0 : registry.renderers().size();
    Listing current = listing;
    if (current == null || current.registry() != registry || current.size() != size
        || now - current.atMs() > LISTING_REUSE_MS) {
      current = new Listing(registry, size, now, MapListings.json(registry));
      listing = current;
    }
    return current.json();
  }

  private void schedule() {
    if (scheduled.compareAndSet(false, true) && !scheduleNextTick.test(this::tick)) {
      scheduled.set(false);
    }
  }

  private record Listing(MapRendererRegistry registry, int size, long atMs, byte[] json) {
  }

  private static final class Session {
    private final Map<Integer, ServedMapView> views = new ConcurrentHashMap<>();
    private final MapByteBudget budget;
    private volatile ClientMapsSink sink;

    private Session(ClientMapsSink sink, MapByteBudget budget) {
      this.sink = sink;
      this.budget = budget;
    }

    private void close(int handle) {
      ServedMapView removed = views.remove(handle);
      if (removed != null) {
        removed.close();
      }
    }

    private void closeAll() {
      for (Integer handle : views.keySet()) {
        close(handle);
      }
    }

    private void closeAll(String reason) {
      for (Integer handle : views.keySet()) {
        sink.send(new ServerFrame.MapClosed(handle, reason));
      }
      closeAll();
    }
  }
}
