package art.arcane.react.client.server;

import art.arcane.react.api.monitor.MonitorSuppression;
import art.arcane.react.api.monitor.configuration.MonitorConfiguration;
import art.arcane.react.api.monitor.configuration.MonitorGroup;
import art.arcane.react.api.web.WebConfiguration;
import art.arcane.react.api.web.dto.IncidentSummaryDto;
import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.client.link.ApiResponse;
import art.arcane.react.client.link.ApiTunnel;
import art.arcane.react.client.link.ClientLink;
import art.arcane.react.client.link.ClientRoles;
import art.arcane.react.client.protocol.BodyCodec;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientProtocol;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.FrameCodec;
import art.arcane.react.client.protocol.FrameFragments;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.MapInputKind;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.server.maps.ClientMapsHandler;
import art.arcane.react.client.server.maps.ClientMapsSink;
import art.arcane.react.platform.ReactPlayer;
import art.arcane.react.platform.Subscription;
import art.arcane.react.platform.WebMetricsSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

class ClientUiServiceTest {
  private static final UUID PLAYER = UUID.randomUUID();

  private final Set<String> permissions = new HashSet<>();
  private final List<ServerFrame> received = new ArrayList<>();
  private final List<Set<String>> tunnelScopes = new ArrayList<>();
  private final WebConfiguration.Client config = new WebConfiguration.Client();
  private final FrameFragments.Assembler assembler = new FrameFragments.Assembler(FrameLimits.MAX_S2C_FRAME_BYTES);
  private WebMetricsSource.Frame metrics = HudStreamTest.frame(1, "20.0", "12.1", "400");
  private long now = 1_000_000L;
  private boolean channelOpen = true;
  private boolean blockTunnel;
  private ClientUiService service;
  private ClientMapsHandler maps = ClientMapsHandler.NONE;

  @BeforeEach
  void start() {
    service = new ClientUiService(new Host(), () -> new Link(), () -> now, Runnable::run, new DirectExecutor(), maps);
    service.start();
  }

  @AfterEach
  void stop() {
    service.stop();
    MonitorSuppression.clear();
  }

  @Test
  void aRegisteredChannelIsOfferedEveryServedCapability() {
    service.registered(PLAYER);

    ServerFrame.Offer offer = only(ServerFrame.Offer.class);
    Assertions.assertEquals(ClientProtocol.VERSION, offer.version());
    Assertions.assertEquals(ClientCapabilities.ALL & ~(ClientCapabilities.MAPS | ClientCapabilities.MAP_PROJECTIONS), offer.mask());
  }

  @Test
  void helloIsAcceptedWithTheRoleCatalogAndMonitor() {
    grant(ClientRoles.VIEWER_PERMISSION, ClientRoles.ADMIN_PERMISSION);
    hello(true);

    ServerFrame.Accept accept = only(ServerFrame.Accept.class);
    Assertions.assertEquals(ClientRole.ADMIN, accept.role());
    Assertions.assertEquals("Plugin", accept.ownerNoun());
    Assertions.assertEquals(ClientCapabilities.ALL & ~(ClientCapabilities.MAPS | ClientCapabilities.MAP_PROJECTIONS), accept.mask());
    Assertions.assertEquals(3, only(ServerFrame.Catalog.class).entries().size());
    ServerFrame.Monitor monitor = only(ServerFrame.Monitor.class);
    Assertions.assertEquals("CPU", monitor.groups().get(0).name());
    Assertions.assertEquals(List.of(0, 1), monitor.groups().get(0).indexes());
    Assertions.assertEquals(1, count(ServerFrame.Revisions.class));
  }

  @Test
  void aViewerNegotiatesNoOperateOrAdminCapability() {
    grant(ClientRoles.VIEWER_PERMISSION);
    hello(false);

    ServerFrame.Accept accept = only(ServerFrame.Accept.class);
    Assertions.assertEquals(ClientRole.VIEWER, accept.role());
    Assertions.assertFalse(ClientCapabilities.has(accept.mask(), ClientCapabilities.OPERATE));
    Assertions.assertFalse(ClientCapabilities.has(accept.mask(), ClientCapabilities.ADMIN));
  }

  @Test
  void aPlayerWithoutReactUseIsReset() {
    hello(false);

    Assertions.assertEquals(0, count(ServerFrame.Accept.class));
    Assertions.assertEquals("not_permitted", only(ServerFrame.Reset.class).reason());
  }

  @Test
  void theMonitorSubscriptionStreamsKeyframeThenDeltas() {
    grant(ClientRoles.VIEWER_PERMISSION);
    hello(false);
    received.clear();
    send(new ClientFrame.Subscribe(250, List.of(ClientFrame.Subscribe.MONITOR)));
    service.tick();

    ServerFrame.Hud keyframe = only(ServerFrame.Hud.class);
    Assertions.assertTrue(keyframe.keyframe());
    Assertions.assertEquals(2, keyframe.entries().size());

    received.clear();
    now += 300L;
    service.tick();
    Assertions.assertEquals(0, count(ServerFrame.Hud.class));

    metrics = HudStreamTest.frame(2, "19.5", "12.1", "400");
    now += 300L;
    service.tick();
    ServerFrame.Hud delta = only(ServerFrame.Hud.class);
    Assertions.assertFalse(delta.keyframe());
    Assertions.assertEquals(1, delta.entries().size());
    Assertions.assertEquals("19.5", delta.entries().get(0).display());
  }

  @Test
  void requestsCarryExactlyTheRoleScopesAndTheClientActor() throws ClientProtocolException {
    grant(ClientRoles.VIEWER_PERMISSION);
    hello(false);
    send(new ClientFrame.Request(7, RequestMethod.POST, "/api/v1/profiler", new byte[0]));

    Assertions.assertEquals(List.of(Set.of("read")), tunnelScopes);
    ServerFrame.Response response = only(ServerFrame.Response.class);
    Assertions.assertEquals(7, response.id());
    Assertions.assertEquals(403, response.status());

    grant(ClientRoles.ADMIN_PERMISSION);
    send(new ClientFrame.Request(8, RequestMethod.GET, "/api/v1/summary", new byte[0]));
    Assertions.assertEquals(Set.of("read", "op:execute", "admin"), tunnelScopes.get(1));
    ServerFrame.Response answer = last(ServerFrame.Response.class);
    Assertions.assertEquals(200, answer.status());
    String body = new String(BodyCodec.decode(answer.encoding(), answer.body(), 1 << 20), StandardCharsets.UTF_8);
    Assertions.assertTrue(body.contains("client:Steve"), body);
  }

  @Test
  void refusedPathsAnswer403BeforeTheConcurrencyLimit() {
    grant(ClientRoles.VIEWER_PERMISSION, ClientRoles.ADMIN_PERMISSION);
    hello(false);
    blockTunnel = true;
    send(new ClientFrame.Request(1, RequestMethod.GET, "/api/v1/summary", new byte[0]));
    send(new ClientFrame.Request(2, RequestMethod.GET, "/api/v1/summary", new byte[0]));
    send(new ClientFrame.Request(3, RequestMethod.GET, "/api/v1/logs", new byte[0]));
    send(new ClientFrame.Request(4, RequestMethod.POST, "/api/v1/console/execute", new byte[0]));
    send(new ClientFrame.Request(5, RequestMethod.GET, "/api/v1/summary", new byte[0]));

    Assertions.assertEquals(List.of(403, 403, 429), statuses());
    permissions.clear();
    send(new ClientFrame.Request(6, RequestMethod.GET, "/api/v1/summary", new byte[0]));
    Assertions.assertEquals(403, last(ServerFrame.Response.class).status());
    Assertions.assertTrue(tunnelScopes.isEmpty());
  }

  @Test
  void largeAnswersAreDeflated() {
    grant(ClientRoles.VIEWER_PERMISSION);
    hello(false);
    send(new ClientFrame.Request(9, RequestMethod.GET, "/api/v1/big", new byte[0]));

    Assertions.assertEquals(art.arcane.react.client.protocol.BodyEncoding.DEFLATE, only(ServerFrame.Response.class).encoding());
  }

  @Test
  void mutationsOffRefusesChangesBeforeTheTunnel() {
    config.setMutations(false);
    grant(ClientRoles.VIEWER_PERMISSION, ClientRoles.ADMIN_PERMISSION);
    hello(false);
    send(new ClientFrame.Request(3, RequestMethod.DELETE, "/api/v1/snapshots/x", new byte[0]));

    Assertions.assertTrue(tunnelScopes.isEmpty());
    Assertions.assertEquals(403, only(ServerFrame.Response.class).status());
  }

  @Test
  void replacingTheVanillaMonitorSuppressesItUntilWithdrawn() {
    grant(ClientRoles.VIEWER_PERMISSION);
    hello(true);
    Assertions.assertTrue(MonitorSuppression.suppressed(PLAYER));

    send(new ClientFrame.HudMode(false, false));
    Assertions.assertFalse(MonitorSuppression.suppressed(PLAYER));

    send(new ClientFrame.HudMode(true, true));
    Assertions.assertTrue(MonitorSuppression.suppressed(PLAYER));

    send(new ClientFrame.Hello(ClientProtocol.WITHDRAW, 0, false));
    Assertions.assertFalse(MonitorSuppression.suppressed(PLAYER));
  }

  @Test
  void quittingOrAFailedSendRestoresTheVanillaMonitor() {
    grant(ClientRoles.VIEWER_PERMISSION);
    hello(true);
    service.left(PLAYER);
    Assertions.assertFalse(MonitorSuppression.suppressed(PLAYER));

    hello(true);
    Assertions.assertTrue(MonitorSuppression.suppressed(PLAYER));
    channelOpen = false;
    send(new ClientFrame.Subscribe(250, List.of("tps")));
    service.tick();
    Assertions.assertFalse(MonitorSuppression.suppressed(PLAYER));
    Assertions.assertTrue(service.status().sessions().isEmpty());
  }

  @Test
  void withTheHudOffTheVanillaMonitorStays() {
    config.setHud(false);
    grant(ClientRoles.VIEWER_PERMISSION);
    hello(true);

    Assertions.assertFalse(MonitorSuppression.suppressed(PLAYER));
    Assertions.assertFalse(ClientCapabilities.has(only(ServerFrame.Accept.class).mask(), ClientCapabilities.HUD));
  }

  @Test
  void mapsAnswerUnavailableUntilAHandlerIsInstalled() {
    grant(ClientRoles.VIEWER_PERMISSION);
    hello(false);
    send(new ClientFrame.MapList());
    send(new ClientFrame.MapOpen(4, "hub", 2, 2));
    send(new ClientFrame.MapInput(4, MapInputKind.CLICK, 0.5F, 0.5F, 0));

    Assertions.assertEquals("[]", new String(only(ServerFrame.MapListing.class).json(), StandardCharsets.UTF_8));
    ServerFrame.MapClosed closed = only(ServerFrame.MapClosed.class);
    Assertions.assertEquals(4, closed.handle());
    Assertions.assertEquals(ClientUiService.MAPS_UNAVAILABLE, closed.reason());
  }

  @Test
  void aMapsHandlerIsOfferedAndGetsMapFramesWithASink() {
    List<String> calls = new ArrayList<>();
    service.stop();
    maps = new ClientMapsHandler() {
      @Override
      public void received(UUID playerId, ClientFrame frame, ClientMapsSink sink) {
        Assertions.fail("Expected the negotiated map capabilities");
      }

      @Override
      public void received(UUID playerId, ClientFrame frame, boolean projections, ClientMapsSink sink) {
        Assertions.assertTrue(projections);
        calls.add(frame.getClass().getSimpleName());
        if (frame instanceof ClientFrame.MapOpen) {
          Assertions.assertTrue(sink.send(new ServerFrame.MapClosed(((ClientFrame.MapOpen) frame).handle(), "done")));
        }
      }

      @Override
      public void left(UUID playerId) {
        calls.add("left");
      }

      @Override
      public void stop() {
        calls.add("stop");
      }
    };
    start();
    grant(ClientRoles.VIEWER_PERMISSION);
    hello(false);
    Assertions.assertTrue(ClientCapabilities.has(only(ServerFrame.Accept.class).mask(), ClientCapabilities.MAPS));
    send(new ClientFrame.MapList());
    send(new ClientFrame.MapOpen(1, "hub", 1, 1));
    send(new ClientFrame.MapClose(1));
    service.left(PLAYER);

    Assertions.assertEquals(List.of("MapList", "MapOpen", "MapClose", "left"), calls);
    Assertions.assertEquals("done", only(ServerFrame.MapClosed.class).reason());
  }

  @Test
  void nativeScreensFollowTheSessionAndItsScreensCapability() {
    service.stop();
    art.arcane.react.client.server.screens.NativeScreens screens =
        new art.arcane.react.client.server.screens.NativeScreens((UUID id, Runnable task) -> task.run());
    service = new ClientUiService(new Host(), () -> new Link(), () -> now, Runnable::run, new DirectExecutor(), maps, screens);
    service.start();
    Assertions.assertFalse(screens.ready(PLAYER, 0));

    grant(ClientRoles.VIEWER_PERMISSION);
    hello(false);
    Assertions.assertTrue(screens.ready(PLAYER, 0));
    Assertions.assertTrue(screens.ready(PLAYER, ClientCapabilities.HUD));
    Assertions.assertTrue(screens.monitor(PLAYER, true));
    Assertions.assertEquals(art.arcane.react.client.protocol.ScreenKind.MONITOR, last(ServerFrame.Screen.class).kind());
    Assertions.assertTrue(MonitorSuppression.suppressed(PLAYER));

    send(new ClientFrame.Hello(ClientProtocol.VERSION, ClientCapabilities.ALL & ~ClientCapabilities.SCREENS, false));
    Assertions.assertFalse(screens.ready(PLAYER, 0));

    send(new ClientFrame.Hello(ClientProtocol.WITHDRAW, 0, false));
    Assertions.assertFalse(screens.ready(PLAYER, 0));
  }

  @Test
  void monitorCommandsFlipWhatTheHudShows() {
    service.stop();
    art.arcane.react.client.server.screens.NativeScreens screens =
        new art.arcane.react.client.server.screens.NativeScreens((UUID id, Runnable task) -> task.run());
    service = new ClientUiService(new Host(), () -> new Link(), () -> now, Runnable::run, new DirectExecutor(), maps, screens);
    service.start();
    Assertions.assertTrue(screens.monitorToggle(PLAYER, false), "without a client the server flag flips");

    grant(ClientRoles.VIEWER_PERMISSION);
    hello(true);
    send(new ClientFrame.HudMode(true, true));
    Assertions.assertFalse(screens.monitorToggle(PLAYER, false), "a shown HUD monitor hides on the first command");
    send(new ClientFrame.HudMode(true, false));
    Assertions.assertTrue(screens.monitorToggle(PLAYER, true));
    send(new ClientFrame.HudMode(true, true));
    Assertions.assertFalse(screens.monitorToggle(PLAYER, true));
  }

  @Test
  void disablingTheClientResetsSessions() {
    grant(ClientRoles.VIEWER_PERMISSION);
    hello(true);
    config.setEnabled(false);
    service.tick();

    Assertions.assertEquals("disabled", last(ServerFrame.Reset.class).reason());
    Assertions.assertFalse(MonitorSuppression.suppressed(PLAYER));
    Assertions.assertEquals(0, service.serverMask(config));
  }

  private List<Integer> statuses() {
    List<Integer> statuses = new ArrayList<>();
    for (ServerFrame frame : received) {
      if (frame instanceof ServerFrame.Response) {
        statuses.add(((ServerFrame.Response) frame).status());
      }
    }
    return statuses;
  }

  private void grant(String... nodes) {
    permissions.addAll(List.of(nodes));
  }

  private void hello(boolean replaceVanilla) {
    send(new ClientFrame.Hello(ClientProtocol.VERSION, ClientCapabilities.ALL, replaceVanilla));
  }

  private void send(ClientFrame frame) {
    try {
      service.received(PLAYER, FrameCodec.encode(frame));
    } catch (ClientProtocolException exception) {
      throw new AssertionError(exception);
    }
  }

  private <T extends ServerFrame> T only(Class<T> type) {
    Assertions.assertEquals(1, count(type), type.getSimpleName() + " in " + received);
    return last(type);
  }

  private <T extends ServerFrame> T last(Class<T> type) {
    T found = null;
    for (ServerFrame frame : received) {
      if (type.isInstance(frame)) {
        found = type.cast(frame);
      }
    }
    Assertions.assertNotNull(found, type.getSimpleName());
    return found;
  }

  private int count(Class<? extends ServerFrame> type) {
    int count = 0;
    for (ServerFrame frame : received) {
      if (type.isInstance(frame)) {
        count++;
      }
    }
    return count;
  }

  private final class Link implements ClientLink {
    @Override
    public boolean open(UUID playerId) {
      return channelOpen;
    }

    @Override
    public void send(UUID playerId, byte[] payload) {
      try {
        byte[] whole = assembler.accept(payload);
        if (whole != null) {
          received.add(FrameCodec.decodeServer(whole));
        }
      } catch (ClientProtocolException exception) {
        throw new AssertionError(exception);
      }
    }
  }

  private final class Host implements ClientServerHost {
    @Override
    public WebConfiguration.Client config() {
      return config;
    }

    @Override
    public String serverName() {
      return "Test";
    }

    @Override
    public String platform() {
      return "Paper";
    }

    @Override
    public String ownerNoun() {
      return "Plugin";
    }

    @Override
    public String reactVersion() {
      return "test";
    }

    @Override
    public WebMetricsSource metrics() {
      return () -> metrics;
    }

    @Override
    public ApiTunnel tunnel() {
      return (Set<String> scopes, String actor, String method, String path, byte[] body) -> {
        tunnelScopes.add(scopes);
        if (!method.equals("GET") && !scopes.contains("admin")) {
          return new ApiResponse(403, "{}".getBytes(StandardCharsets.UTF_8));
        }
        String json = path.endsWith("/big") ? "{\"x\":\"" + "a".repeat(4096) + "\"}" : "{\"actor\":\"" + actor + "\"}";
        return new ApiResponse(200, json.getBytes(StandardCharsets.UTF_8));
      };
    }

    @Override
    public Optional<ReactPlayer> player(UUID playerId) {
      return Optional.of(new ReactPlayer() {
        @Override
        public UUID id() {
          return playerId;
        }

        @Override
        public String name() {
          return "Steve";
        }

        @Override
        public Locale locale() {
          return Locale.ROOT;
        }

        @Override
        public boolean hasPermission(String node) {
          return permissions.contains(node);
        }

        @Override
        public void sendMessage(String message) {
        }

        @Override
        public boolean nearby() {
          return false;
        }

        @Override
        public Object handle() {
          return null;
        }
      });
    }

    @Override
    public MonitorConfiguration monitor(UUID playerId) {
      return MonitorConfiguration.builder()
          .group(MonitorGroup.builder().name("CPU").color("#00ff73").sampler("tps").sampler("mspt").sampler("missing").build())
          .build();
    }

    @Override
    public IncidentSummaryDto incidents() {
      IncidentSummaryDto summary = new IncidentSummaryDto();
      summary.state = "normal";
      return summary;
    }

    @Override
    public ProfileDtos.State profiler() {
      return new ProfileDtos.State(false, 10, "server", null, null, 0L, 0L);
    }

    @Override
    public Subscription quits(Consumer<UUID> quit) {
      return Subscription.NONE;
    }
  }

  private final class DirectExecutor extends AbstractExecutorService {
    private boolean shutdown;

    @Override
    public void execute(Runnable command) {
      if (!blockTunnel) {
        command.run();
      }
    }

    @Override
    public void shutdown() {
      shutdown = true;
    }

    @Override
    public List<Runnable> shutdownNow() {
      shutdown = true;
      return List.of();
    }

    @Override
    public boolean isShutdown() {
      return shutdown;
    }

    @Override
    public boolean isTerminated() {
      return shutdown;
    }

    @Override
    public boolean awaitTermination(long timeout, TimeUnit unit) {
      return true;
    }
  }
}
