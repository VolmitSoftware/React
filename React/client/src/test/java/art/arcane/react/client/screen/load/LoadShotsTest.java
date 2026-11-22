package art.arcane.react.client.screen.load;

import art.arcane.react.client.data.FixtureServer;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.Place;
import art.arcane.react.client.screen.Places;
import art.arcane.react.client.screen.Route;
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
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Offscreen PNGs of LOAD over captured burner payloads: each dimension in data, loading, empty and error states. */
class LoadShotsTest {
  private static final List<String> ROUTES = List.of("load/owner", "load/world", "load/chunk",
      "load/chunk?capture=mhq3k2a1-4f2a9c");

  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  @Test
  void everyDimensionInEverySkin() throws IOException {
    for (Style style : Style.values()) {
      for (String route : ROUTES) {
        String name = name(route) + "-" + style.id();
        shot(name + "-mono", route, style, Theme.MONO, 640, 360, 2.0, "neoforge", ClientRole.ADMIN, null);
        shot(name + "-cyan", route, style, Theme.CYAN, 640, 360, 2.0, "neoforge", ClientRole.ADMIN, null);
        shot(name + "-small", route, style, Theme.MONO, 320, 180, 4.0, "neoforge", ClientRole.ADMIN, null);
      }
    }
  }

  @Test
  void loadingEmptyErrorAndViewerStates() throws IOException {
    for (String route : List.of("load/owner", "load/world", "load/chunk")) {
      shot(name(route) + "-loading", route, Style.WIRE, Theme.MONO, 640, 360, 2.0, "neoforge", ClientRole.ADMIN,
          FixtureServer::silenceAll);
    }
    shot("owner-error", "load/owner", Style.WIRE, Theme.MONO, 640, 360, 2.0, "paper", ClientRole.ADMIN,
        (FixtureServer server) -> server.fail(OwnerDimension.PATH, 404, "error-404.json"));
    shot("owner-forbidden", "load/owner", Style.WIRE, Theme.MONO, 640, 360, 2.0, "paper", ClientRole.ADMIN,
        (FixtureServer server) -> server.fail(OwnerDimension.PATH, 403, "error-403.json"));
    shot("world-paper", "load/world", Style.WIRE, Theme.AMBER, 640, 360, 2.0, "paper", ClientRole.ADMIN, null);
    shot("owner-paper", "load/owner", Style.WIRE, Theme.AMBER, 640, 360, 2.0, "paper", ClientRole.ADMIN, null);
    shot("chunk-empty", "load/chunk", Style.WIRE, Theme.MONO, 640, 360, 2.0, "paper", ClientRole.ADMIN, null);
    shot("chunk-viewer", "load/chunk", Style.WIRE, Theme.MONO, 640, 360, 2.0, "neoforge", ClientRole.VIEWER, null);
    shot("owner-regular", "load/owner", Style.WIRE, Theme.MONO, 480, 270, 2.0, "neoforge", ClientRole.ADMIN, null);
  }

  private static String name(String route) {
    String bare = route.substring("load/".length());
    return bare.startsWith("chunk?capture") ? "capture" : bare;
  }

  private static void shot(String name, String route, Style style, Theme theme, int width, int height, double scale,
      String platform, ClientRole role, Consumer<FixtureServer> setup) throws IOException {
    long surfaces = SurfaceSlot.usedBytes();
    FixtureServer server = FixtureServer.load(platform, role);
    if (setup != null) {
      setup.accept(server);
    }
    Motion.clock(server::now);
    Tokens.look(new ClientLook(theme, style));
    LoadSources sources = new LoadSources(server.api, server.feed, server.session, ZoneOffset.UTC);
    List<Supplier<Place>> places = List.of(Places.ALL.get(0), () -> new LoadPlace(sources), Places.ALL.get(2),
        Places.ALL.get(3));
    ConsoleScreen screen = new ConsoleScreen(server.session, places, Route.parse(route));
    screen.init(width, height);
    SoftwareDraw scratch = new SoftwareDraw(width, height, scale);
    try {
      server.streamAll();
      for (int round = 0; round < 8; round++) {
        screen.render(scratch, -1, -1, server.now());
        server.settle();
        server.advance(100L);
      }
    } finally {
      scratch.dispose();
    }
    server.advance(1_000L);
    Path out = Shots.directory().resolve("load-" + name.toLowerCase(Locale.ROOT) + ".png");
    Shots.png((UiDraw draw) -> screen.render(draw, -1, -1, server.now()), width, height, scale, out);
    screen.closed();
    Motion.clock(null);
    assertTrue(Files.size(out) > 0, name);
    assertEquals(surfaces, SurfaceSlot.usedBytes(), name + " kept surfaces after closing");
  }
}
