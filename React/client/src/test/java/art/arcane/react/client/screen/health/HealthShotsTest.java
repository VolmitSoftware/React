package art.arcane.react.client.screen.health;

import art.arcane.react.client.data.FixtureServer;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.Place;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.screen.controls.ControlsPlace;
import art.arcane.react.client.screen.load.LoadPlace;
import art.arcane.react.client.screen.maps.MapsPlace;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiMouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Offscreen PNGs of HEALTH inside the console frame: healthy, degraded, loading, error, scrubbed, a stored window. */
class HealthShotsTest {
  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  @Test
  void healthInEverySkin() throws IOException {
    for (Style style : Style.values()) {
      for (Theme theme : List.of(Theme.MONO, Theme.CYAN)) {
        String suffix = style.id() + "-" + theme.id();
        shot("healthy-" + suffix, style, theme, 640, 360, 2.0, (FixtureServer server) -> {
        }, null);
        shot("small-" + suffix, style, theme, 320, 180, 4.0, (FixtureServer server) -> {
        }, null);
      }
      shot("degraded-" + style.id(), style, Theme.MONO, 640, 360, 2.0, HealthShotsTest::degraded, null);
      shot("loading-" + style.id(), style, Theme.MONO, 640, 360, 2.0, FixtureServer::silenceAll, null);
      shot("error-" + style.id(), style, Theme.MONO, 640, 360, 2.0, (FixtureServer server) ->
          server.fail("/api/v1/incidents", 500, "error-404.json"), "1h");
      shot("hour-" + style.id(), style, Theme.MONO, 640, 360, 2.0, (FixtureServer server) -> server.fail(
          "/api/v1/metrics/range?range=1h&ids=tick-time,ticks-per-second,memory-used,gc-time-percent,entities,"
              + "chunks,players", 200, "health-range-1h.json"), "1h");
      shot("scrub-" + style.id(), style, Theme.CYAN, 640, 360, 2.0, HealthShotsTest::degraded, "scrub");
    }
  }

  private static void degraded(FixtureServer server) {
    server.fail("/api/v1/incidents", 200, "health-incidents-active.json");
    server.fail("/api/v1/summary", 200, "health-summary-active.json");
  }

  private static void shot(String name, Style style, Theme theme, int width, int height, double scale,
      Consumer<FixtureServer> setup, String mode) throws IOException {
    FixtureServer server = FixtureServer.load("paper", ClientRole.ADMIN);
    setup.accept(server);
    Motion.clock(server::now);
    Tokens.look(new ClientLook(theme, style));
    List<Supplier<Place>> places = List.of(() -> new HealthPlace(server.api, server.feed, null, ZoneOffset.UTC),
        LoadPlace::new, MapsPlace::new, ControlsPlace::new);
    ConsoleScreen screen = new ConsoleScreen(server.session, places, Route.parse("health"));
    screen.init(width, height);
    SoftwareDraw scratch = new SoftwareDraw(width, height, scale);
    try {
      screen.render(scratch, -1, -1, server.now());
      screen.current().qa("health", new String[] {"window", "1h".equals(mode) ? "1h" : "5m"});
      server.streamAll();
      for (int round = 0; round < 5; round++) {
        screen.render(scratch, -1, -1, server.now());
        server.settle();
        server.advance(100L);
      }
      if ("scrub".equals(mode)) {
        screen.mouse(new UiMouseEvent(UiMouseEvent.Action.MOVE, width * 0.4, height * 0.62, 0, 0));
        screen.render(scratch, (int) (width * 0.4), (int) (height * 0.62), server.now());
      }
    } finally {
      scratch.dispose();
    }
    server.advance(1_000L);
    int mouseX = "scrub".equals(mode) ? (int) (width * 0.4) : -1;
    int mouseY = "scrub".equals(mode) ? (int) (height * 0.62) : -1;
    Path out = Shots.directory().resolve("health").resolve(name.toLowerCase(Locale.ROOT) + ".png");
    Files.createDirectories(out.getParent());
    Shots.png((UiDraw draw) -> screen.render(draw, mouseX, mouseY, server.now()), width, height, scale, out);
    screen.closed();
    Motion.clock(null);
    assertTrue(Files.size(out) > 0, name);
  }
}
