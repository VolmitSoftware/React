package art.arcane.react.client.screen.health;

import art.arcane.react.client.screen.Route;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiMouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealthPlaceTest {
  private static final Pattern ROW = Pattern.compile("([a-z0-9-]+)\\*?\\[([^=\\]]*)=([^\\]]*?) n=(\\d+)]");

  @TempDir
  Path config;

  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restore() {
    HealthFixture.disposeAll();
    LookReset.reset();
  }

  @Test
  void capturedPayloadsFillEveryRowWithReadableNamesInEverySkin() {
    for (String platform : List.of("paper", "neoforge")) {
      HealthFixture fixture = new HealthFixture(platform, config, 640, 360).settle();
      for (Style style : Style.values()) {
        Tokens.look(new ClientLook(Theme.CYAN, style));
        fixture.frames(1);
      }
      String state = fixture.state();
      assertTrue(state.startsWith("ok"), state);
      assertTrue(state.contains("state=Normal"), state);
      Matcher rows = ROW.matcher(state);
      int count = 0;
      while (rows.find()) {
        count++;
        String id = rows.group(1);
        String label = rows.group(2);
        assertFalse(label.equals(id) || label.contains("-") || label.contains("_"), "raw label " + label);
        assertFalse(rows.group(3).startsWith(Tokens.MISSING), id + " has no value on " + platform);
        assertTrue(Integer.parseInt(rows.group(4)) > 100, id + " has no history on " + platform);
        assertFalse(rows.group(3).matches(".*[A-Z]{3,}.*"), "tag in unit " + rows.group(3));
      }
      assertEquals(HealthPlace.DEFAULT_ROWS.size(), count, state);
      assertTrue(state.contains("Heap used="), state);
      assertTrue(Pattern.compile("Heap used=[0-9.]+ / [0-9.]+ GB").matcher(state).find(), state);
      assertTrue(state.contains("Tick time p95=") && !state.contains("P95PING") && !state.contains("BACKLOG"), state);
      fixture.place.closed();
      fixture.place.dispose();
    }
  }

  @Test
  void aHealthyTickTraceIsScaledToTheBudgetAndReadsFlatNearZero() {
    HealthFixture fixture = new HealthFixture("paper", config, 640, 360).settle();
    String state = fixture.state();
    Matcher budget = Pattern.compile("budget=([0-9.]+)").matcher(state);
    assertTrue(budget.find(), state);
    float limit = Float.parseFloat(budget.group(1));
    Matcher tick = Pattern.compile("tick=([0-9.]+) ms").matcher(state);
    assertTrue(tick.find(), state);
    assertTrue(Float.parseFloat(tick.group(1)) < limit * 0.25F, state);
  }

  @Test
  void longerWindowsAskTheServersHistoryForEveryRow() {
    HealthFixture fixture = new HealthFixture("paper", config, 640, 360).settle();
    fixture.place.window(HealthWindow.HOUR);
    fixture.frames(2);
    String expected = "/api/v1/metrics/range?range=1h&ids=tick-time,ticks-per-second,memory-used,gc-time-percent,"
        + "entities,chunks,players";
    assertTrue(fixture.server.requested().contains(expected), fixture.server.requested().toString());
    assertEquals("1h", fixture.memory.window());
    fixture.place.window(HealthWindow.FIVE_MINUTES);
    fixture.frames(1);
    assertTrue(fixture.state().contains("window=5m"));
  }

  @Test
  void pinsAddRowsThatSurviveANewPlaceAndUnpinRemovesThem() {
    HealthFixture fixture = new HealthFixture("paper", config, 640, 360).settle();
    assertTrue(fixture.place.pin("gc-pause-p95"));
    assertFalse(fixture.place.pin("ticks-per-second"), "shown by default");
    fixture.frames(1);
    assertTrue(fixture.state().contains("gc-pause-p95*[GC pause p95="), fixture.state());
    HealthFixture again = new HealthFixture("paper", config, 640, 360).settle();
    assertTrue(again.state().contains("gc-pause-p95*"), again.state());
    assertTrue(again.place.unpin("gc-pause-p95"));
    assertFalse(again.state().contains("gc-pause-p95"));
  }

  @Test
  void theScrubCursorPrintsEveryRowAtThatInstant() {
    HealthFixture fixture = new HealthFixture("paper", config, 640, 360).settle();
    String state = fixture.place.qa("health", new String[] {"scrub", "0.5", "memory-used"});
    fixture.frames(1);
    assertTrue(fixture.state().matches(".*cursor=\\d\\d:\\d\\d:\\d\\d.*"), fixture.state());
    fixture.place.qa("health", new String[] {"scrub", "off"});
    fixture.frames(1);
    assertTrue(fixture.state().endsWith("cursor=off"), state);
  }

  @Test
  void openIncidentsListAndOpenLoadOnTheirWindow() {
    HealthFixture fixture = new HealthFixture("paper", config, 640, 360);
    fixture.server.fail("/api/v1/incidents", 200, "health-incidents-active.json");
    fixture.server.fail("/api/v1/summary", 200, "health-summary-active.json");
    fixture.settle();
    String state = fixture.state();
    assertTrue(state.contains("state=Active") && state.contains("open=2"), state);
    assertTrue(state.contains("Scheduler backlog=340") && !state.contains("BACKLOG"), state);
    fixture.place.qa("health", new String[] {"incident"});
    Route route = fixture.routes.get(fixture.routes.size() - 1);
    assertEquals("load", route.place());
    assertEquals("owner", route.segment(1));
    assertTrue(route.param("window").matches("\\d+"), route.format());
  }

  @Test
  void aPinRouteFromLoadAddsTheRow() {
    HealthFixture fixture = new HealthFixture("paper", config, 640, 360).settle();
    fixture.place.navigate(Route.of("health").with("pin", "gc-pause-p95"));
    assertTrue(fixture.state().contains("gc-pause-p95*"), fixture.state());
    assertEquals(Route.of("health"), fixture.place.route());
  }

  @Test
  void addAsksThePaletteForMetrics() {
    HealthFixture fixture = new HealthFixture("paper", config, 640, 360).settle();
    fixture.place.render(fixture.draw, fixture.context.set(-1, -1, fixture.server.now()));
    boolean pressed = false;
    for (int y = 0; y < 360 && !pressed; y += 2) {
      for (int x = 0; x < 640 && !pressed; x += 4) {
        if (fixture.place.components().get(3).contains(x, y)) {
          fixture.place.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, 0, 0));
          pressed = true;
        }
      }
    }
    assertTrue(pressed);
    assertEquals(List.of("METRIC"), fixture.palettes);
  }

  @Test
  void closedPlaceStopsAsking() {
    HealthFixture fixture = new HealthFixture("paper", config, 640, 360).settle();
    fixture.place.closed();
    int before = fixture.server.requested().size();
    for (int frame = 0; frame < 100; frame++) {
      fixture.server.advance(1_000L);
      fixture.server.settle();
    }
    assertEquals(before, fixture.server.requested().size());
  }

  @Test
  void idlePlaceAsksAtMostOncePerSecond() {
    HealthFixture fixture = new HealthFixture("neoforge", config, 640, 360).settle();
    int before = fixture.server.requested().size();
    for (int frame = 0; frame < 1_200; frame++) {
      fixture.server.advance(50L);
      fixture.frames(0);
    }
    int requests = fixture.server.requested().size() - before;
    assertTrue(requests <= 60, requests + " requests in 60 s");
  }

  @Test
  void steadyRendersAllocateNothing() {
    com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    HealthFixture fixture = new HealthFixture("neoforge", config, 640, 360).settle();
    long settled = fixture.server.now() + 60_000L;
    Motion.clock(() -> settled);
    long allocated;
    try {
      for (int warm = 0; warm < 1_000; warm++) {
        fixture.place.render(fixture.draw, fixture.context.set(320, 200, settled));
      }
      long start = threads.getCurrentThreadAllocatedBytes();
      for (int frame = 0; frame < 1_000; frame++) {
        fixture.place.render(fixture.draw, fixture.context.set(320, 200, settled));
      }
      allocated = threads.getCurrentThreadAllocatedBytes() - start;
    } finally {
      Motion.clock(null);
    }
    assertTrue(allocated < 12_288L, "allocated " + allocated + " bytes over 1000 frames");
  }
}
