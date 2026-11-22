package art.arcane.react.client.screen.observe;

import art.arcane.react.client.data.FixtureServer;
import art.arcane.react.client.data.Status;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.testing.NullDraw;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObserveTabsTest {
  private static final List<Function<Sources, ObserveTab>> TABS = List.of(OverviewTab::new, TimingsTab::new,
      MemoryTab::new);
  private static final List<String> PLATFORMS = List.of("paper", "neoforge");

  private final NullDraw draw = new NullDraw(640, 360);
  private final RenderContext context = new RenderContext();

  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restoreLook() {
    Tokens.look(ClientLook.DEFAULT);
  }

  @Test
  void everyTabRendersCapturedPayloadsInEveryStyle() {
    for (String platform : PLATFORMS) {
      for (Function<Sources, ObserveTab> factory : TABS) {
        FixtureServer server = FixtureServer.load(platform, ClientRole.ADMIN);
        ObserveTab tab = open(factory, server);
        for (Style style : Style.values()) {
          Tokens.look(new ClientLook(Theme.CYAN, style));
          render(tab, server);
        }
        assertFalse(server.requested().isEmpty() && !(tab instanceof MemoryTab), tab.id() + " asked for nothing");
        tab.closed();
      }
    }
  }

  @Test
  void noTabAsksMoreThanOncePerSecondWhileIdle() {
    for (Function<Sources, ObserveTab> factory : TABS) {
      FixtureServer server = FixtureServer.load("neoforge", ClientRole.ADMIN);
      ObserveTab tab = open(factory, server);
      render(tab, server);
      int before = server.requested().size();
      for (int frame = 0; frame < 1_200; frame++) {
        server.advance(50L);
        render(tab, server);
      }
      int requests = server.requested().size() - before;
      tab.closed();
      assertTrue(requests <= 60, tab.id() + " sent " + requests + " requests in 60 s");
    }
  }

  @Test
  void closedTabsStopAsking() {
    FixtureServer server = FixtureServer.load("paper", ClientRole.ADMIN);
    ObserveTab tab = open(OverviewTab::new, server);
    render(tab, server);
    tab.closed();
    int before = server.requested().size();
    for (int frame = 0; frame < 100; frame++) {
      server.advance(1_000L);
      server.settle();
    }
    assertEquals(before, server.requested().size());
  }

  @Test
  void steadyRendersAllocateNothing() {
    com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    for (Function<Sources, ObserveTab> factory : TABS) {
      FixtureServer server = FixtureServer.load("neoforge", ClientRole.ADMIN);
      ObserveTab tab = open(factory, server);
      long settled = Motion.now() + 60_000L;
      Motion.clock(() -> settled);
      long allocated;
      try {
        for (int warm = 0; warm < 1_000; warm++) {
          render(tab, server);
        }
        long start = threads.getCurrentThreadAllocatedBytes();
        for (int frame = 0; frame < 1_000; frame++) {
          context.set(320, 200, server.now());
          tab.render(draw, context);
        }
        allocated = threads.getCurrentThreadAllocatedBytes() - start;
      } finally {
        Motion.clock(null);
      }
      tab.closed();
      // One object per frame is at least 16 KB over 1000 frames; JIT warm-up and call-site linking stay below 12 KB.
      assertTrue(allocated < 12_288L, tab.id() + " allocated " + allocated + " bytes over 1000 frames");
    }
  }

  @Test
  void timingsStartOnTickTimesAndToggleSeries() {
    FixtureServer server = FixtureServer.load("paper", ClientRole.VIEWER);
    TimingsTab tab = (TimingsTab) open(TimingsTab::new, server);
    render(tab, server);
    assertEquals(TimingsTab.DEFAULTS, tab.selectedIds());
    assertTrue(server.requested().contains("/api/v1/metrics/range?range=1h&ids=tick-time,tick-ms-p95,tick-ms-p99"));
    tab.toggle("tick-ms-p95");
    tab.toggle("tick-ms-p99");
    tab.toggle("tick-time");
    assertEquals(List.of("tick-time"), tab.selectedIds());
    tab.closed();
  }

  @Test
  void statusComesFromServerThresholds() {
    assertEquals(Tokens.GOOD, Status.tickMs(20.0, 35.0, 50.0));
    assertEquals(Tokens.WARN, Status.tickMs(40.0, 35.0, 50.0));
    assertEquals(Tokens.BAD, Status.tickMs(55.0, 35.0, 50.0));
    assertEquals(0, Status.tickMs(55.0, Double.NaN, 50.0));
    assertEquals(Tokens.WARN, Status.pressureMode("PRESSURE"));
    assertEquals(Tokens.BAD, Status.incidentState("ACTIVE"));
    assertEquals(Tokens.WARN, Status.pressure(0.4));
    assertEquals(0, Status.pressure(0.0));
  }

  private ObserveTab open(Function<Sources, ObserveTab> factory, FixtureServer server) {
    ObserveTab tab = factory.apply(new Sources(server.api, server.feed, server.session));
    tab.bounds(60, 40, 504, 264);
    tab.opened();
    server.streamAll();
    return tab;
  }

  /** Renders, lets the requests that render made go out and come back, and repeats until the data settles. */
  private void render(ConsoleTab tab, FixtureServer server) {
    Motion.clock(server::now);
    for (int round = 0; round < 3; round++) {
      context.set(320, 200, server.now());
      tab.render(draw, context);
      server.settle();
    }
    context.set(320, 200, server.now());
    tab.render(draw, context);
    Motion.clock(null);
  }
}
