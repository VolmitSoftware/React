package art.arcane.react.client.screen;

import art.arcane.react.client.data.FixtureServer;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.controls.ControlsPlace;
import art.arcane.react.client.screen.health.HealthPlace;
import art.arcane.react.client.screen.load.LoadPlace;
import art.arcane.react.client.screen.maps.MapsPlace;
import art.arcane.react.client.screen.observe.MemoryTab;
import art.arcane.react.client.screen.observe.OverviewTab;
import art.arcane.react.client.screen.observe.Sources;
import art.arcane.react.client.screen.observe.TimingsTab;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.SurfaceSlot;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Offscreen PNGs of the console shell over captured burner payloads, with the stub places, in every skin. */
class ConsoleShotsTest {
  private static final List<String> ROUTES = List.of("health", "health/memory", "load/owner", "load/call", "maps",
      "controls");

  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  @Test
  void everyPlaceInEverySkin() throws IOException {
    for (Style style : Style.values()) {
      for (String route : ROUTES) {
        String name = route.replace('/', '-') + "-" + style.id();
        shot(name + "-mono", route, style, Theme.MONO, 640, 360, 2.0, ClientRole.ADMIN, null);
        shot(name + "-cyan", route, style, Theme.CYAN, 640, 360, 2.0, ClientRole.ADMIN, null);
      }
      shot("health-" + style.id() + "-small", "health", style, Theme.MONO, 320, 180, 4.0, ClientRole.ADMIN, null);
      shot("health-" + style.id() + "-regular", "health", style, Theme.AMBER, 480, 270, 2.0, ClientRole.ADMIN, null);
      shot("controls-" + style.id() + "-viewer", "controls", style, Theme.MONO, 640, 360, 2.0, ClientRole.VIEWER,
          null);
      shot("palette-" + style.id(), "load/owner", style, Theme.MONO, 640, 360, 2.0, ClientRole.ADMIN, "");
      shot("palette-" + style.id() + "-query", "health", style, Theme.CYAN, 640, 360, 2.0, ClientRole.ADMIN, "o");
      shot("palette-" + style.id() + "-none", "health", style, Theme.MONO, 640, 360, 2.0, ClientRole.ADMIN, "zzq");
      shot("palette-" + style.id() + "-small", "maps", style, Theme.MONO, 320, 180, 4.0, ClientRole.ADMIN, "a");
    }
  }

  private static void shot(String name, String route, Style style, Theme theme, int width, int height, double scale,
      ClientRole role, String palette) throws IOException {
    long surfaces = SurfaceSlot.usedBytes();
    FixtureServer server = FixtureServer.load("paper", role);
    Motion.clock(server::now);
    Tokens.look(new ClientLook(theme, style));
    Sources sources = new Sources(server.api, server.feed, server.session);
    List<Supplier<Place>> places = List.of(
        () -> new HealthPlace(List.of(() -> new OverviewTab(sources), () -> new TimingsTab(sources),
            () -> new MemoryTab(sources))), LoadPlace::new, MapsPlace::new, ControlsPlace::new);
    ConsoleScreen screen = new ConsoleScreen(server.session, server.feed, places, Route.parse(route), new Router());
    screen.init(width, height);
    SoftwareDraw scratch = new SoftwareDraw(width, height, scale);
    try {
      server.streamAll();
      for (int round = 0; round < 5; round++) {
        screen.render(scratch, -1, -1, server.now());
        server.settle();
        server.advance(100L);
      }
    } finally {
      scratch.dispose();
    }
    if (palette != null) {
      screen.palette(palette);
    }
    server.advance(1_000L);
    Path out = Shots.directory().resolve("console-" + name.toLowerCase(Locale.ROOT) + ".png");
    Shots.png((UiDraw draw) -> screen.render(draw, -1, -1, server.now()), width, height, scale, out);
    screen.closed();
    assertTrue(Files.size(out) > 0, name);
    assertEquals(surfaces, SurfaceSlot.usedBytes(), name + " kept surfaces after closing");
  }
}
