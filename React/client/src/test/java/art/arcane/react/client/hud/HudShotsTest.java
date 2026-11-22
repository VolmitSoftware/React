package art.arcane.react.client.hud;

import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * Offscreen PNGs of every preset and of edit mode, in all three styles, on a 1920x1080 window at GUI scales 1 to 4,
 * from {@link FixtureHudData}'s test sequence.
 */
class HudShotsTest {
  private static final int[][] SCREENS = {{1920, 1080, 1}, {960, 540, 2}, {640, 360, 3}, {480, 270, 4}};

  @TempDir
  Path directory;
  private final long[] clock = {100_000L};
  private HudRenderer renderer;

  @BeforeEach
  void setUp() {
    Motion.clock(() -> clock[0]);
    renderer = new HudRenderer(FixtureHudData.sequence(), new HudStore(directory, (String message) -> {
    }));
    renderer.install();
  }

  @AfterEach
  void tearDown() {
    renderer.close();
    Tokens.look(ClientLook.DEFAULT);
    Motion.clock(null);
  }

  @Test
  void presetsInEveryStyle() throws IOException {
    for (String preset : HudPresets.NAMES) {
      for (Style style : Style.values()) {
        look(Theme.MONO, style);
        renderer.apply(renderer.config().withActive(preset));
        for (int[] screen : SCREENS) {
          Path out = Shots.png((UiDraw draw) -> renderer.render(draw, clock[0]), screen[0], screen[1], screen[2],
              file("preset", preset, style, Theme.MONO, screen));
          assertDrawn(out);
        }
      }
    }
  }

  @Test
  void operatorInColouredThemes() throws IOException {
    for (Theme theme : new Theme[] {Theme.CYAN, Theme.AMBER, Theme.ICE}) {
      for (Style style : Style.values()) {
        look(theme, style);
        renderer.apply(renderer.config().withActive(HudPresets.OPERATOR));
        assertDrawn(Shots.png((UiDraw draw) -> renderer.render(draw, clock[0]), 640, 360, 3,
            file("preset", HudPresets.OPERATOR, style, theme, SCREENS[2])));
      }
    }
  }

  @Test
  void editModeInEveryStyle() throws IOException {
    for (Style style : Style.values()) {
      for (int[] screen : SCREENS) {
        look(Theme.CYAN, style);
        renderer.apply(renderer.config().withActive(HudPresets.DIAGNOSTICS)
            .withLayout(HudPresets.diagnostics()));
        HudEditScreen edit = new HudEditScreen(renderer);
        Path out = Shots.png((UiDraw draw) -> {
          edit.init(screen[0], screen[1]);
          edit.render(draw, -1, -1, clock[0]);
          int index = edit.layout().indexOf("graph-1");
          HudRect graph = new HudRect().set(renderer.rect(index));
          HudRect monitor = renderer.rect(edit.layout().indexOf("monitor-1"));
          int pressX = graph.x + graph.w / 2;
          int pressY = graph.y + graph.h / 2;
          edit.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, pressX, pressY, UiKeys.MOUSE_LEFT, 0));
          edit.mouse(new UiMouseEvent(UiMouseEvent.Action.DRAG, pressX + 22, pressY + (monitor.bottom() + 8 - graph.y)
              + 2, UiKeys.MOUSE_LEFT, 0));
          draw.fill(0, 0, draw.width(), draw.height(), Shots.BACKDROP);
          edit.render(draw, pressX + 22, pressY, clock[0]);
        }, screen[0], screen[1], screen[2], file("edit", HudPresets.DIAGNOSTICS, style, Theme.CYAN, screen));
        edit.closed();
        assertDrawn(out);
      }
    }
  }

  @Test
  void editPopoversAndStripInEveryStyle() throws IOException {
    for (Style style : Style.values()) {
      for (int[] screen : SCREENS) {
        look(Theme.MONO, style);
        renderer.apply(renderer.config().withActive(HudPresets.OPERATOR).withLayout(HudPresets.operator()));
        for (String step : new String[] {"strip", "add", "layouts"}) {
          HudEditScreen edit = new HudEditScreen(renderer);
          Path out = Shots.png((UiDraw draw) -> {
            edit.init(screen[0], screen[1]);
            edit.select("graph-1");
            edit.render(draw, -1, -1, clock[0]);
            if (!step.equals("strip")) {
              edit.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.TAB, 0, 0));
              edit.select("graph-1");
              if (step.equals("add")) {
                edit.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.A, 0, 0));
              } else {
                clickLayouts(edit, draw);
              }
            }
            draw.fill(0, 0, draw.width(), draw.height(), Shots.BACKDROP);
            edit.render(draw, -1, -1, clock[0] + 1_000L);
          }, screen[0], screen[1], screen[2], file("edit-" + step, HudPresets.OPERATOR, style, Theme.MONO, screen));
          edit.closed();
          assertDrawn(out);
        }
      }
    }
  }

  /** Presses the dock's layouts button, the first in the bar. */
  private static void clickLayouts(HudEditScreen edit, UiDraw draw) {
    art.arcane.react.client.ui.kit.Component button = edit.chrome().get(0);
    double x = button.x() + button.w() / 2.0;
    double y = button.y() + button.h() / 2.0;
    edit.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, UiKeys.MOUSE_LEFT, 0));
    edit.mouse(new UiMouseEvent(UiMouseEvent.Action.RELEASE, x, y, UiKeys.MOUSE_LEFT, 0));
  }

  private void look(Theme theme, Style style) {
    Tokens.look(new ClientLook(theme, style));
    clock[0] += 10_000L;
  }

  private static Path file(String kind, String name, Style style, Theme theme, int[] screen) {
    String size = screen[0] * screen[2] + "x" + screen[1] * screen[2] + "-gui" + screen[2];
    return Shots.directory().resolve("hud").resolve(String.join("-", kind, name.toLowerCase(Locale.ROOT),
        style.id(), theme.id(), size) + ".png");
  }

  private static void assertDrawn(Path out) throws IOException {
    BufferedImage image = ImageIO.read(out.toFile());
    int changed = 0;
    for (int y = 0; y < image.getHeight(); y += 4) {
      for (int x = 0; x < image.getWidth(); x += 4) {
        if (image.getRGB(x, y) != Shots.BACKDROP) {
          changed++;
        }
      }
    }
    assertNotEquals(0, changed, out.toString());
  }
}
