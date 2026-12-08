package art.arcane.react.client.server;

import art.arcane.react.api.monitor.MonitorSuppression;
import art.arcane.react.api.monitor.configuration.MonitorConfiguration;
import art.arcane.react.api.monitor.configuration.MonitorGroup;
import art.arcane.react.api.sampler.Sampler;
import art.arcane.react.api.sampler.SamplerHosts;
import art.arcane.react.api.web.WebConfiguration;
import art.arcane.react.api.web.WebLog;
import art.arcane.react.api.web.WebRevisions;
import art.arcane.react.api.web.dto.IncidentSummaryDto;
import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.client.server.maps.ClientMapsHandler;
import art.arcane.react.client.server.maps.MapCreation;
import art.arcane.react.client.server.screens.NativeScreens;
import art.arcane.react.client.link.ApiResponse;
import art.arcane.react.client.link.ClientInbound;
import art.arcane.react.client.link.ClientLink;
import art.arcane.react.client.link.ClientLinks;
import art.arcane.react.client.link.ClientRoles;
import art.arcane.react.client.protocol.BodyCodec;
import art.arcane.react.client.protocol.BodyEncoding;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientNegotiation;
import art.arcane.react.client.protocol.ClientProtocol;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.EventKind;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.protocol.ScreenKind;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.platform.ReactPlayer;
import art.arcane.react.platform.Subscription;
import art.arcane.react.platform.WebMetricsSource;
import art.arcane.react.util.common.scheduling.J;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The server side of the React client: negotiates sessions, streams subscribed samplers, runs tunnelled API requests,
 * pushes revisions and events, and holds back the action bar monitor of players whose client draws its own. All
 * session state lives on one service thread; transports only decode and hand frames over, so the server thread pays
 * nothing beyond that. Players without a session cost nothing.
 */
public final class ClientUiService implements ClientInbound {
  static final long TICK_MILLIS = 50L;
  static final long SLOW_TICK_MILLIS = 1_000L;
  private static final int REQUEST_QUEUE = 64;
  private static final ObjectMapper JSON = JsonMapper.builder().build();
  static final String MAPS_UNAVAILABLE = "unavailable";
  private static volatile ClientUiService current;

  private final ClientServerHost host;
  private final ClientWire wire;
  private final LongSupplier clock;
  private final Executor serial;
  private final ExecutorService requests;
  private final ScheduledExecutorService scheduler;
  private final ClientMapsHandler maps;
  private final Map<UUID, ClientSession> sessions = new ConcurrentHashMap<>();
  private final NativeScreens screens;
  private final NativeScreens.Gateway gateway = new NativeScreens.Gateway() {
    @Override
    public boolean ready(UUID playerId, int capability) {
      ClientSession session = sessions.get(playerId);
      return running && session != null && session.has(capability);
    }

    @Override
    public Boolean monitorVisible(UUID playerId) {
      ClientSession session = sessions.get(playerId);
      return running && session != null && session.has(ClientCapabilities.HUD) ? session.monitorVisible : null;
    }

    @Override
    public boolean send(UUID playerId, ServerFrame frame) {
      ClientSession session = sessions.get(playerId);
      if (!running || session == null) {
        return false;
      }
      if (frame instanceof ServerFrame.Screen && ((ServerFrame.Screen) frame).kind() == ScreenKind.MONITOR) {
        replaceVanilla(session, true);
      }
      return ClientUiService.this.send(session, frame) >= 0;
    }
  };
  private final ByteRate rate = new ByteRate();
  private final AtomicLong requestCount = new AtomicLong();
  private HudCatalog catalog = HudCatalog.EMPTY;
  private WebRevisions.Snapshot revisions;
  private int incidentsOpen = -1;
  private String profilerKey;
  private long lastSlowTick = Long.MIN_VALUE;
  private Subscription quits = Subscription.NONE;
  private volatile boolean running;

  /** A service on its own thread and request pool, sending through {@link ClientLinks#link()}. */
  public ClientUiService(ClientServerHost host) {
    this(host, ClientLinks::link, System::currentTimeMillis, null, newRequestPool(),
        ClientMapsHandler.create(() -> host.config().getMapsMaxBytesPerSecond()), NativeScreens.shared());
  }

  ClientUiService(ClientServerHost host, Supplier<ClientLink> link, LongSupplier clock, Executor serial,
                  ExecutorService requests, ClientMapsHandler maps) {
    this(host, link, clock, serial, requests, maps, new NativeScreens((UUID id, Runnable task) -> task.run()));
  }

  ClientUiService(ClientServerHost host, Supplier<ClientLink> link, LongSupplier clock, Executor serial,
                  ExecutorService requests, ClientMapsHandler maps, NativeScreens screens) {
    this.host = Objects.requireNonNull(host, "host");
    this.screens = Objects.requireNonNull(screens, "screens");
    this.maps = Objects.requireNonNull(maps, "maps");
    this.wire = new ClientWire(link, clock);
    this.clock = Objects.requireNonNull(clock, "clock");
    this.requests = Objects.requireNonNull(requests, "requests");
    if (serial == null) {
      this.scheduler = Executors.newSingleThreadScheduledExecutor((Runnable task) -> {
        Thread thread = new Thread(task, "React Client");
        thread.setDaemon(true);
        return thread;
      });
      this.serial = scheduler;
    } else {
      this.scheduler = null;
      this.serial = serial;
    }
  }

  /** The running service, or null. */
  public static ClientUiService current() {
    return current;
  }

  /** Installs this service as the {@code react:ui} session layer and starts its clock. */
  public void start() {
    running = true;
    current = this;
    ClientLinks.inbound(this);
    screens.install(gateway);
    quits = host.quits(this::left);
    if (scheduler != null) {
      scheduler.scheduleAtFixedRate(this::safeTick, TICK_MILLIS, TICK_MILLIS, TimeUnit.MILLISECONDS);
    }
  }

  /** Resets every client, restores their action bar monitors and stops the service. */
  public void stop() {
    running = false;
    quits.cancel();
    quits = Subscription.NONE;
    if (ClientLinks.inbound() == this) {
      ClientLinks.inbound(ClientInbound.NONE);
    }
    if (current == this) {
      current = null;
    }
    screens.uninstall(gateway);
    Runnable shutdown = () -> {
      for (ClientSession session : new ArrayList<>(sessions.values())) {
        wire.send(session.id, new ServerFrame.Reset("stopped"));
        end(session.id);
      }
      wire.clear();
      try {
        maps.stop();
      } catch (RuntimeException failure) {
        WebLog.warn("React client maps did not stop: " + failure.getMessage(), failure);
      }
    };
    if (scheduler != null) {
      try {
        scheduler.submit(shutdown).get(2, TimeUnit.SECONDS);
      } catch (Exception ignored) {
        shutdown.run();
      }
      scheduler.shutdownNow();
    } else {
      shutdown.run();
    }
    requests.shutdownNow();
  }

  @Override
  public void registered(UUID playerId) {
    execute(() -> {
      int mask = serverMask(host.config());
      if (mask != 0 && !sessions.containsKey(playerId)) {
        wire.send(playerId, new ServerFrame.Offer(ClientProtocol.VERSION, mask));
      }
    });
  }

  @Override
  public void received(UUID playerId, byte[] payload) {
    if (!running || payload == null) {
      return;
    }
    wire.receive(playerId, payload, new ClientWire.Inbound() {
      @Override
      public void frame(UUID id, ClientFrame frame) {
        execute(() -> handle(id, frame));
      }

      @Override
      public void violated(UUID id, String summary) {
        execute(() -> {
          if (sessions.containsKey(id)) {
            WebLog.warn("Reset the React client of " + id + " after " + summary);
            wire.send(id, new ServerFrame.Reset("violations"));
            end(id);
          }
        });
      }
    });
  }

  @Override
  public void left(UUID playerId) {
    execute(() -> {
      end(playerId);
      wire.forget(playerId);
    });
  }

  /** What {@code /react client status} reports. */
  public Status status() {
    long now = clock.getAsLong();
    List<SessionStatus> list = new ArrayList<>();
    for (ClientSession session : sessions.values()) {
      list.add(new SessionStatus(session.id, session.name, session.role, session.mask, session.replaceVanilla,
          session.hud.subscribed(), session.hud.period(), session.hud.bytesPerSecond(now), session.bytes.get(),
          session.served.get()));
    }
    list.sort((SessionStatus a, SessionStatus b) -> a.name().compareToIgnoreCase(b.name()));
    WebConfiguration.Client config = host.config();
    return new Status(config.isEnabled(), List.copyOf(list), rate.perSecond(now), requestCount.get());
  }

  public record Status(boolean enabled, List<SessionStatus> sessions, long bytesPerSecond, long requests) {
  }

  public record SessionStatus(UUID id, String name, ClientRole role, int mask, boolean replaceVanilla, int samplers,
                              int periodMs, long hudBytesPerSecond, long bytes, long requests) {
  }

  void tick() {
    if (!running) {
      return;
    }
    WebConfiguration.Client config = host.config();
    if (!config.isEnabled()) {
      for (ClientSession session : new ArrayList<>(sessions.values())) {
        wire.send(session.id, new ServerFrame.Reset("disabled"));
        end(session.id);
      }
      return;
    }
    if (sessions.isEmpty()) {
      return;
    }
    long now = clock.getAsLong();
    boolean slow = lastSlowTick == Long.MIN_VALUE || now - lastSlowTick >= SLOW_TICK_MILLIS;
    if (slow) {
      lastSlowTick = now;
      slowTick(config);
    }
    pushRevisions();
    if (!config.isHud()) {
      return;
    }
    WebMetricsSource.Frame frame = null;
    for (ClientSession session : sessions.values()) {
      if (!session.has(ClientCapabilities.HUD) || !session.hud.active()) {
        continue;
      }
      if (frame == null) {
        frame = host.metrics().currentFrame();
        refreshCatalog(frame);
      }
      ServerFrame.Hud hud = session.hud.poll(frame, catalog, now);
      if (hud == null) {
        continue;
      }
      int written = send(session, hud);
      if (written >= 0) {
        session.hud.sent(now, written, config.getMaxBytesPerSecond());
      }
    }
  }

  private void slowTick(WebConfiguration.Client config) {
    boolean events = false;
    for (ClientSession session : new ArrayList<>(sessions.values())) {
      Optional<ReactPlayer> player = host.player(session.id);
      if (player.isEmpty()) {
        end(session.id);
        continue;
      }
      Optional<ClientRole> role = ClientRoles.resolve(player.get()::hasPermission);
      if (role.isEmpty()) {
        wire.send(session.id, new ServerFrame.Reset("not_permitted"));
        end(session.id);
        continue;
      }
      session.role = role.get();
      events |= session.has(ClientCapabilities.EVENTS);
      if (session.has(ClientCapabilities.HUD)) {
        refreshMonitor(session, false);
        markDemand(session.hud.ids());
      }
    }
    if (events) {
      pushEvents();
    }
  }

  private void handle(UUID playerId, ClientFrame frame) {
    if (!running) {
      return;
    }
    if (frame instanceof ClientFrame.Hello) {
      hello(playerId, (ClientFrame.Hello) frame);
      return;
    }
    ClientSession session = sessions.get(playerId);
    if (session == null) {
      return;
    }
    if (frame instanceof ClientFrame.Subscribe) {
      subscribe(session, (ClientFrame.Subscribe) frame);
    } else if (frame instanceof ClientFrame.Request) {
      request(session, (ClientFrame.Request) frame);
    } else if (frame instanceof ClientFrame.Cancel) {
      session.cancelled.add(((ClientFrame.Cancel) frame).id());
    } else if (frame instanceof ClientFrame.HudMode) {
      ClientFrame.HudMode mode = (ClientFrame.HudMode) frame;
      replaceVanilla(session, mode.replaceVanilla());
      session.monitorVisible = mode.monitorVisible();
    } else if (frame instanceof ClientFrame.ScreenClick || frame instanceof ClientFrame.ScreenInput
        || frame instanceof ClientFrame.ScreenClosed) {
      if (session.has(ClientCapabilities.SCREENS)) {
        screens.received(playerId, frame);
      }
    } else if (frame instanceof ClientFrame.MapCreate) {
      createMap(session, (ClientFrame.MapCreate) frame);
    } else {
      maps(session, frame);
    }
  }

  private void hello(UUID playerId, ClientFrame.Hello hello) {
    if (hello.version() <= ClientProtocol.WITHDRAW) {
      end(playerId);
      return;
    }
    WebConfiguration.Client config = host.config();
    int serverMask = serverMask(config);
    if (serverMask == 0) {
      wire.send(playerId, new ServerFrame.Reset("disabled"));
      end(playerId);
      return;
    }
    Optional<ReactPlayer> player = host.player(playerId);
    Optional<ClientRole> role = player.flatMap((ReactPlayer online) -> ClientRoles.resolve(online::hasPermission));
    if (role.isEmpty()) {
      wire.send(playerId, new ServerFrame.Reset("not_permitted"));
      end(playerId);
      return;
    }
    end(playerId);
    int version = ClientNegotiation.version(hello.version(), ClientProtocol.VERSION);
    int mask = ClientNegotiation.mask(hello.mask(), serverMask, role.get());
    ClientSession session = new ClientSession(playerId, player.get().name(), mask, role.get());
    sessions.put(playerId, session);
    ServerFrame.Accept accept = new ServerFrame.Accept(version, mask, HudCatalog.clip(host.serverName(), 256),
        HudCatalog.clip(host.platform(), 64), HudCatalog.clip(host.ownerNoun(), 64), HudCatalog.clip(host.reactVersion(), 64),
        role.get());
    if (send(session, accept) < 0) {
      return;
    }
    if (session.has(ClientCapabilities.HUD)) {
      refreshCatalog(host.metrics().currentFrame());
      if (send(session, catalog.frame()) < 0) {
        return;
      }
      if (!refreshMonitor(session, true)) {
        return;
      }
      replaceVanilla(session, hello.replaceVanilla());
    }
    if (session.has(ClientCapabilities.API)) {
      sendRevisions(session, WebRevisions.current());
    }
  }

  private void subscribe(ClientSession session, ClientFrame.Subscribe subscribe) {
    if (!session.has(ClientCapabilities.HUD) || !host.config().isHud()) {
      return;
    }
    if (catalog == HudCatalog.EMPTY) {
      refreshCatalog(host.metrics().currentFrame());
    }
    session.hud.subscribe(subscribe.periodMs(), subscribe.samplerIds(), host.config().getMinHudPeriodMs(),
        session.monitorIds, catalog);
    markDemand(session.hud.ids());
  }

  private void replaceVanilla(ClientSession session, boolean replace) {
    session.replaceVanilla = replace;
    MonitorSuppression.suppress(session.id, replace && session.has(ClientCapabilities.HUD) && host.config().isHud());
  }

  private void createMap(ClientSession session, ClientFrame.MapCreate create) {
    if (!session.has(ClientCapabilities.MAPS)) {
      return;
    }
    Object handle = host.player(session.id).map(ReactPlayer::handle).orElse(null);
    if (handle != null) {
      J.runEntity(handle, () -> MapCreation.create(session.id, handle, create));
    }
  }

  private void maps(ClientSession session, ClientFrame frame) {
    if (!session.has(ClientCapabilities.MAPS) || maps == ClientMapsHandler.NONE) {
      if (frame instanceof ClientFrame.MapList) {
        send(session, new ServerFrame.MapListing("[]".getBytes(StandardCharsets.UTF_8)));
      } else if (frame instanceof ClientFrame.MapOpen) {
        send(session, new ServerFrame.MapClosed(((ClientFrame.MapOpen) frame).handle(), MAPS_UNAVAILABLE));
      }
      return;
    }
    try {
      maps.received(session.id, frame, session.has(ClientCapabilities.MAP_PROJECTIONS),
          (ServerFrame out) -> sessions.get(session.id) == session && send(session, out) >= 0);
    } catch (RuntimeException failure) {
      WebLog.warn("React client maps failed for " + session.name + ": " + failure.getMessage(), failure);
    }
  }

  private void request(ClientSession session, ClientFrame.Request request) {
    if (!session.has(ClientCapabilities.API) || !host.config().isPanels()) {
      respond(session, request.id(), LocalApiTunnel.error(403, "client_api_disabled", "Panels are off on this server"));
      return;
    }
    if (request.method() != RequestMethod.GET && !host.config().isMutations()) {
      respond(session, request.id(), LocalApiTunnel.error(403, "mutations_disabled", "Changes are off on this server"));
      return;
    }
    String refusal = ClientRequestPolicy.refusal(request.path());
    if (refusal != null) {
      respond(session, request.id(), LocalApiTunnel.error(refusal.equals("invalid_path") ? 400 : 403, refusal,
          "Not available to the client"));
      return;
    }
    Optional<ClientRole> role = host.player(session.id)
        .flatMap((ReactPlayer player) -> ClientRoles.resolve(player::hasPermission));
    if (role.isEmpty()) {
      respond(session, request.id(), LocalApiTunnel.error(403, "not_permitted", "Not permitted"));
      return;
    }
    session.role = role.get();
    if (!session.requests.tryAcquire()) {
      respond(session, request.id(), LocalApiTunnel.error(429, "too_many_requests", "Too many requests at once"));
      return;
    }
    session.cancelled.remove(request.id());
    requestCount.incrementAndGet();
    session.served.incrementAndGet();
    try {
      requests.execute(() -> {
        try {
          run(session, request, role.get());
        } finally {
          session.requests.release();
        }
      });
    } catch (RejectedExecutionException busy) {
      session.requests.release();
      respond(session, request.id(), LocalApiTunnel.error(503, "busy", "The server is busy"));
    }
  }

  private void run(ClientSession session, ClientFrame.Request request, ClientRole role) {
    ApiResponse response;
    try {
      response = host.tunnel().request(role.scopes(), ClientRoles.actor(session.name), request.method().name(),
          request.path(), request.body());
    } catch (RuntimeException failure) {
      WebLog.warn("React client request " + request.path() + " failed: " + failure.getMessage(), failure);
      response = LocalApiTunnel.error(500, "internal", "Internal server error");
    }
    if (session.cancelled.remove(request.id())) {
      return;
    }
    respond(session, request.id(), response);
  }

  private void respond(ClientSession session, int id, ApiResponse response) {
    byte[] body = response.body();
    BodyEncoding encoding = BodyEncoding.RAW;
    if (BodyCodec.worthDeflating(body.length)) {
      byte[] deflated = BodyCodec.deflate(body);
      if (deflated.length < body.length) {
        body = deflated;
        encoding = BodyEncoding.DEFLATE;
      }
    }
    ServerFrame.Response frame = new ServerFrame.Response(id, response.status(), encoding, body);
    if (!wire.fits(body.length + 16)) {
      ApiResponse tooLarge = LocalApiTunnel.error(413, "too_large", "The answer is too large for the client");
      frame = new ServerFrame.Response(id, 413, BodyEncoding.RAW, tooLarge.body());
    }
    send(session, frame);
  }

  private void refreshCatalog(WebMetricsSource.Frame frame) {
    if (catalog.matches(frame.values()) && catalog != HudCatalog.EMPTY) {
      return;
    }
    if (catalog == HudCatalog.EMPTY && frame.values().isEmpty()) {
      return;
    }
    boolean replaced = catalog != HudCatalog.EMPTY;
    catalog = HudCatalog.of(catalog.revision() + 1, frame.values());
    if (!replaced) {
      return;
    }
    for (ClientSession session : new ArrayList<>(sessions.values())) {
      if (!session.has(ClientCapabilities.HUD)) {
        continue;
      }
      if (send(session, catalog.frame()) >= 0) {
        refreshMonitor(session, true);
      }
    }
  }

  /** Sends the player's monitor groups when they changed, or always when {@code force}; false when the send failed. */
  private boolean refreshMonitor(ClientSession session, boolean force) {
    MonitorConfiguration configuration = host.monitor(session.id);
    int hash = configuration == null ? 0 : configuration.hashCode();
    if (!force && hash == session.monitorHash) {
      return true;
    }
    session.monitorHash = hash;
    List<ServerFrame.MonitorGroup> groups = new ArrayList<>();
    Set<String> ids = new LinkedHashSet<>();
    List<MonitorGroup> configured = configuration == null || configuration.getGroups() == null
        ? List.of() : configuration.getGroups();
    for (MonitorGroup group : configured) {
      if (groups.size() >= FrameLimits.MAX_MONITOR_GROUPS) {
        break;
      }
      List<Integer> indexes = new ArrayList<>();
      List<String> samplers = group.getSamplers() == null ? List.of() : group.getSamplers();
      for (String samplerId : samplers) {
        int index = catalog.index(samplerId);
        if (index >= 0 && indexes.size() < FrameLimits.MAX_GROUP_SAMPLERS) {
          indexes.add(index);
          ids.add(samplerId);
        }
      }
      groups.add(new ServerFrame.MonitorGroup(HudCatalog.clip(group.getName(), 64), HudCatalog.clip(group.getColor(), 16),
          indexes));
    }
    session.monitorIds = List.copyOf(ids);
    if (session.hud.active()) {
      session.hud.expand(session.monitorIds, catalog);
    }
    return send(session, new ServerFrame.Monitor(groups)) >= 0;
  }

  private void pushRevisions() {
    WebRevisions.Snapshot snapshot = WebRevisions.current();
    if (snapshot == revisions) {
      return;
    }
    boolean first = revisions == null;
    revisions = snapshot;
    if (first) {
      return;
    }
    for (ClientSession session : new ArrayList<>(sessions.values())) {
      if (session.has(ClientCapabilities.API)) {
        sendRevisions(session, snapshot);
      }
    }
  }

  private void sendRevisions(ClientSession session, WebRevisions.Snapshot snapshot) {
    byte[] json = json(snapshot);
    if (json != null) {
      send(session, new ServerFrame.Revisions(json));
    }
  }

  private void pushEvents() {
    IncidentSummaryDto incidents = host.incidents();
    if (incidents != null) {
      int open = incidents.open;
      if (incidentsOpen >= 0 && open != incidentsOpen) {
        broadcast(open > incidentsOpen ? EventKind.INCIDENT_OPEN : EventKind.INCIDENT_CLOSE, json(incidents));
      }
      incidentsOpen = open;
    }
    ProfileDtos.State state = host.profiler();
    if (state != null) {
      String key = state.running() + ":" + state.startedAt() + ":" + state.intervalMs() + ":" + state.threads();
      if (profilerKey != null && !profilerKey.equals(key)) {
        broadcast(EventKind.PROFILER_STATE, json(state));
      }
      profilerKey = key;
    }
  }

  private void broadcast(EventKind kind, byte[] json) {
    if (json == null) {
      return;
    }
    for (ClientSession session : new ArrayList<>(sessions.values())) {
      if (session.has(ClientCapabilities.EVENTS)) {
        send(session, new ServerFrame.Event(kind, json));
      }
    }
  }

  private int send(ClientSession session, ServerFrame frame) {
    int written = wire.send(session.id, frame);
    if (written < 0) {
      execute(() -> {
        if (sessions.get(session.id) == session) {
          WebLog.verbose("React client of " + session.name + " stopped taking frames; using the action bar again");
          end(session.id);
        }
      });
      return -1;
    }
    session.bytes.addAndGet(written);
    rate.add(clock.getAsLong(), written);
    return written;
  }

  private void end(UUID playerId) {
    ClientSession session = sessions.remove(playerId);
    MonitorSuppression.suppress(playerId, false);
    screens.left(playerId);
    if (session == null) {
      return;
    }
    try {
      maps.left(playerId);
    } catch (RuntimeException failure) {
      WebLog.warn("React client maps did not close for " + session.name + ": " + failure.getMessage(), failure);
    }
  }

  int serverMask(WebConfiguration.Client config) {
    int mask = baseMask(config);
    return maps == ClientMapsHandler.NONE ? mask & ~(ClientCapabilities.MAPS | ClientCapabilities.MAP_PROJECTIONS) : mask;
  }

  static int baseMask(WebConfiguration.Client config) {
    if (config == null || !config.isEnabled()) {
      return 0;
    }
    int mask = ClientCapabilities.ALL;
    if (!config.isHud()) {
      mask &= ~ClientCapabilities.HUD;
    }
    if (!config.isPanels()) {
      mask &= ~(ClientCapabilities.API | ClientCapabilities.OPERATE | ClientCapabilities.ADMIN);
    }
    if (!config.isMutations()) {
      mask &= ~(ClientCapabilities.OPERATE | ClientCapabilities.ADMIN);
    }
    return mask;
  }

  private static void markDemand(String[] ids) {
    for (String id : ids) {
      Sampler sampler = SamplerHosts.sampler(id);
      if (sampler != null) {
        sampler.markDemand();
      }
    }
  }

  private static byte[] json(Object value) {
    try {
      return JSON.writeValueAsBytes(value);
    } catch (JsonProcessingException failure) {
      WebLog.warn("Could not encode " + value.getClass().getSimpleName() + " for React clients: " + failure.getMessage());
      return null;
    }
  }

  private void execute(Runnable task) {
    if (!running) {
      return;
    }
    try {
      serial.execute(task);
    } catch (RejectedExecutionException stopped) {
      // The service stopped while the frame was in flight.
    }
  }

  private void safeTick() {
    try {
      tick();
    } catch (Throwable failure) {
      WebLog.warn("React client tick failed: " + failure.getMessage(), failure);
    }
  }

  private static ExecutorService newRequestPool() {
    AtomicInteger sequence = new AtomicInteger();
    ThreadPoolExecutor pool = new ThreadPoolExecutor(FrameLimits.REQUESTS_TOTAL, FrameLimits.REQUESTS_TOTAL, 30L,
        TimeUnit.SECONDS, new ArrayBlockingQueue<>(REQUEST_QUEUE), (Runnable task) -> {
          Thread thread = new Thread(task, "React Client Request " + sequence.incrementAndGet());
          thread.setDaemon(true);
          return thread;
        }, new ThreadPoolExecutor.AbortPolicy());
    pool.allowCoreThreadTimeOut(true);
    return pool;
  }
}
