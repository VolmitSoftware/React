package art.arcane.react.client.hud;

import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Offscreen PNGs of every data widget in thin and tall, short and wide, small and large boxes, in all three styles, at
 * a layout factor of 1 and GUI scale 2, under {@code shots/hud-resize}.
 */
class HudResizeShotsTest {
  private static final String[] KINDS = {"tall", "wide", "small", "large"};
  private static final int[][] BOXES = {{74, 300}, {420, 34}, {70, 56}, {300, 210}};
  private static final int CANVAS_W = 640;
  private static final int GAP = 8;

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
  void everyWidgetAtEveryShapeInEveryStyle() throws IOException {
    for (Style style : Style.values()) {
      for (int kind = 0; kind < KINDS.length; kind++) {
        shoot(style, Theme.MONO, kind);
      }
      shoot(style, Theme.CYAN, 3);
      shoot(style, Theme.AMBER, 0);
    }
  }

  @Test
  void editModeWhileResizing() throws IOException {
    for (Style style : Style.values()) {
      for (int gui = 1; gui <= 4; gui++) {
        Tokens.look(new ClientLook(Theme.CYAN, style));
        clock[0] += 10_000L;
        renderer.applyLayout(HudPresets.operator());
        HudEditScreen edit = new HudEditScreen(renderer);
        int screenW = 1920 / gui;
        int screenH = 1080 / gui;
        Path out = Shots.png((UiDraw draw) -> {
          edit.init(draw.width(), draw.height());
          edit.render(draw, -1, -1, clock[0]);
          HudRect monitor = new HudRect().set(renderer.rect(edit.layout().indexOf("monitor-1")));
          int toX = monitor.right() + screenW / 5;
          int toY = monitor.y + 20;
          edit.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, monitor.right(), monitor.bottom(),
              UiKeys.MOUSE_LEFT, 0));
          edit.mouse(new UiMouseEvent(UiMouseEvent.Action.DRAG, toX, toY, UiKeys.MOUSE_LEFT, 0));
          draw.fill(0, 0, draw.width(), draw.height(), Shots.BACKDROP);
          edit.render(draw, toX, toY, clock[0]);
        }, screenW, screenH, gui, Shots.directory().resolve("hud-resize").resolve("edit-row-" + style.id() + "-gui"
            + gui + ".png"));
        edit.closed();
        assertTrue(out.toFile().length() > 0);
      }
    }
  }

  private void shoot(Style style, Theme theme, int kind) throws IOException {
    Tokens.look(new ClientLook(theme, style));
    clock[0] += 10_000L;
    int w = BOXES[kind][0];
    int h = BOXES[kind][1];
    List<HudWidgetSpec> widgets = new ArrayList<>();
    int x = GAP;
    int y = GAP;
    int rowH = 0;
    String[][] kinds = {{"monitor-1", "monitor", ""}, {"graph-1", "graph", HudStatus.MSPT},
        {"graph-2", "graph", HudStatus.MEMORY}, {"gauge-1", "gauge", HudStatus.TPS}, {"owners-1", "owners", ""},
        {"alerts-1", "alerts", ""}};
    for (String[] widget : kinds) {
      if (x + w > CANVAS_W - GAP) {
        x = GAP;
        y += rowH + GAP;
        rowH = 0;
      }
      HudWidgetType type = HudWidgetType.byId(widget[1]);
      String variant = widget[0].equals("graph-2") ? HudWidgetSpec.AREA : HudWidgetSpec.LINE;
      widgets.add(new HudWidgetSpec(widget[0], type, widget[2], type == HudWidgetType.GRAPH ? variant : "",
          new HudPlacement(HudAnchor.TOP_LEFT, x, y, w, h, 1.0, 1.0, true)));
      x += w + GAP;
      rowH = Math.max(rowH, h);
    }
    int canvasH = Math.max(360, y + rowH + GAP);
    renderer.applyLayout(new HudLayout(HudPresets.DIAGNOSTICS, widgets));
    Path out = Shots.png((UiDraw draw) -> renderer.render(draw, clock[0]), CANVAS_W, canvasH, 2,
        Shots.directory().resolve("hud-resize").resolve(String.join("-", KINDS[kind], style.id(), theme.id())
            + ".png"));
    assertTrue(out.toFile().length() > 0);
  }
}
