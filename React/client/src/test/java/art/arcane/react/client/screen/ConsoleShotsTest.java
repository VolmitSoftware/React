package art.arcane.react.client.screen;

import art.arcane.react.client.data.FixtureServer;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.observe.HeatmapTab;
import art.arcane.react.client.screen.observe.MemoryTab;
import art.arcane.react.client.screen.observe.OverviewTab;
import art.arcane.react.client.screen.observe.OwnersTab;
import art.arcane.react.client.screen.observe.Sources;
import art.arcane.react.client.screen.observe.TimingsTab;
import art.arcane.react.client.screen.observe.WorldTab;
import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.testing.English;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Offscreen PNGs of the console over captured burner payloads: every observe tab, style and state. */
class ConsoleShotsTest {
  private static final List<String> TABS = List.of("overview", "timings", "memory", "world", "owners", "heatmap");
  /** The burner whose capture shows each tab best: Paper has the richer stream, NeoForge the owners and heat cells. */
  private static final Map<String, String> PLATFORM = Map.of("overview", "paper", "timings", "paper", "memory",
      "paper", "world", "neoforge", "owners", "neoforge", "heatmap", "neoforge");
  private static final Map<Style, Theme> COLOURED = Map.of(Style.WIRE, Theme.CYAN, Style.STRIP, Theme.AMBER,
      Style.SLAB, Theme.ICE);
  private static final int W = 640;
  private static final int H = 360;

  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restore() {
    Tokens.look(ClientLook.DEFAULT);
    Motion.clock(null);
  }

  @Test
  void everyTabInEveryStyle() throws IOException {
    for (Style style : Style.values()) {
      for (String tab : TABS) {
        shot(tab + "-" + name(style) + "-mono", tab, PLATFORM.get(tab), style, Theme.MONO, W, H, 2.0,
            (FixtureServer server) -> {
            });
        shot(tab + "-" + name(style) + "-" + COLOURED.get(style).id(), tab, PLATFORM.get(tab), style,
            COLOURED.get(style), W, H, 2.0, (FixtureServer server) -> {
            });
      }
    }
  }

  @Test
  void otherPlatformAndSmallScreen() throws IOException {
    for (String tab : TABS) {
      String other = "paper".equals(PLATFORM.get(tab)) ? "neoforge" : "paper";
      shot(tab + "-wire-mono-" + other, tab, other, Style.WIRE, Theme.MONO, W, H, 2.0, (FixtureServer server) -> {
      });
      shot(tab + "-wire-mono-small", tab, PLATFORM.get(tab), Style.WIRE, Theme.MONO, 427, 240, 3.0,
          (FixtureServer server) -> {
          });
    }
  }

  @Test
  void loadingErrorAndPermissionStates() throws IOException {
    for (Style style : Style.values()) {
      String suffix = "-" + name(style) + "-mono";
      shot("state-loading" + suffix, "overview", "paper", style, Theme.MONO, W, H, 2.0, FixtureServer::silenceAll);
      shot("state-no-permission" + suffix, "owners", "paper", style, Theme.MONO, W, H, 2.0,
          (FixtureServer server) -> server.fail("/api/v1/owners/cost", 403, "error-403.json"));
      shot("state-error" + suffix, "heatmap", "neoforge", style, Theme.MONO, W, H, 2.0,
          (FixtureServer server) -> server.fail("/api/v1/heatmaps/chunk-load-gen-cost-map", 404, "error-404.json"));
      shot("state-offline" + suffix, "overview", "paper", style, Theme.MONO, W, H, 2.0,
          (FixtureServer server) -> server.session.reset());
      shot("state-connecting" + suffix, "overview", "paper", style, Theme.MONO, W, H, 2.0,
          (FixtureServer server) -> {
            server.session.reset();
            server.session.offered();
          });
      shot("state-viewer" + suffix, "overview", "paper", style, Theme.MONO, W, H, 2.0,
          (FixtureServer server) -> server.accept(ClientRole.VIEWER));
    }
  }

  private static void shot(String name, String tabId, String platform, Style style, Theme theme, int width, int height,
      double scale, Consumer<FixtureServer> setup) throws IOException {
    FixtureServer server = FixtureServer.load(platform, ClientRole.ADMIN);
    setup.accept(server);
    Motion.clock(server::now);
    Tokens.look(new ClientLook(theme, style));
    Sources sources = new Sources(server.api, server.feed, server.session);
    List<Supplier<ConsoleTab>> factories = new ArrayList<>(List.of(() -> new OverviewTab(sources),
        () -> new TimingsTab(sources), () -> new MemoryTab(sources), () -> new WorldTab(sources),
        () -> new OwnersTab(sources), () -> new HeatmapTab(sources)));
    factories.addAll(ConsoleTabs.ALL.subList(TABS.size(), ConsoleTabs.ALL.size()));
    ConsoleScreen screen = new ConsoleScreen(server.session, factories);
    screen.init(width, height);
    SoftwareDraw scratch = new SoftwareDraw(width, height, scale);
    try {
      screen.render(scratch, -1, -1, server.now());
      screen.open(tabId, null);
      server.streamAll();
      for (int round = 0; round < 5; round++) {
        screen.render(scratch, -1, -1, server.now());
        server.settle();
        server.advance(100L);
      }
    } finally {
      scratch.dispose();
    }
    server.advance(1_000L);
    Path out = Shots.directory().resolve(name.toLowerCase(Locale.ROOT) + ".png");
    Shots.png((UiDraw draw) -> screen.render(draw, -1, -1, server.now()), width, height, scale, out);
    screen.closed();
    assertTrue(Files.size(out) > 0, name);
  }

  private static String name(Style style) {
    return style.id();
  }
}
