package art.arcane.react.client.screen;

import art.arcane.react.client.data.FixtureServer;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.controls.ControlsPlace;
import art.arcane.react.client.screen.health.HealthPlace;
import art.arcane.react.client.screen.load.LoadPlace;
import art.arcane.react.client.screen.maps.MapsPlace;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.testing.RecordingDraw;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.NullDraw;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.TextFit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every console place at the small scaled widths: no string carrying a number is ever cut to an ellipsis. */
class ValueFitTest {
  private static final List<String> ROUTES = List.of("health", "health/memory", "load/owner",
      "load/owner?owner=neoforge&window=5m", "load/owner?owner=minecraft&window=5m", "load/world",
      "load/world?world=minecraft:overworld", "load/chunk", "load/chunk?capture=mhq3k2a1-4f2a9c", "load/call",
      "load/call?owner=React", "maps", "controls", "controls/server/main/general", "controls/client/monitor",
      "controls/client/hud", "controls/actions", "controls/features");
  /** The game's families draw wider than the software canvas; measure across that spread. */
  private static final double[] WIDEN = {1.0, 1.15, 1.3, 1.45};
  private static final int[][] SIZES = {{427, 240, 3}, {640, 360, 2}};

  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restore() {
    LookReset.reset();
    Motion.clock(null);
  }

  @Test
  void numbersAreNeverEllipsized() {
    List<String> cut = new ArrayList<>();
    for (String platform : List.of("paper", "neoforge")) {
      for (Style style : Style.values()) {
        for (int[] size : SIZES) {
          for (double widen : WIDEN) {
            for (String route : ROUTES) {
              for (String text : render(platform, route, style, size[0], size[1], size[2], widen)) {
                if (text.contains(TextFit.ELLIPSIS) && text.chars().anyMatch(Character::isDigit)) {
                  cut.add(platform + " " + style.id() + " " + size[0] + "x" + size[1] + "@" + widen + " " + route
                      + ": " + text);
                }
              }
            }
          }
        }
      }
    }
    assertTrue(cut.isEmpty(), String.join("\n", cut));
  }

  private static List<String> render(String platform, String route, Style style, int width, int height,
      double scale, double widen) {
    FixtureServer server = FixtureServer.load(platform, ClientRole.ADMIN);
    Motion.clock(server::now);
    Tokens.look(new ClientLook(Theme.MONO, style));
    List<Supplier<Place>> places = List.of(
        () -> new HealthPlace(server.api, server.feed, null, ZoneOffset.UTC), LoadPlace::new, MapsPlace::new,
        ControlsPlace::new);
    ConsoleScreen screen = new ConsoleScreen(server.session, server.feed, places, Route.parse(route), new Router());
    screen.init(width, height);
    RecordingDraw draw = new RecordingDraw(new NullDraw(width, height, scale) {
      @Override
      public int textWidth(String text, UiFont font, boolean strong) {
        return SoftwareDraw.measureText(text, font, strong);
      }
    }, widen);
    try {
      server.streamAll();
      for (int round = 0; round < 8; round++) {
        screen.render(draw, -1, -1, server.now());
        server.settle();
        server.advance(100L);
      }
      server.advance(1_000L);
      draw.clear();
      screen.render(draw, -1, -1, server.now());
    } finally {
      screen.closed();
    }
    return draw.texts();
  }
}
