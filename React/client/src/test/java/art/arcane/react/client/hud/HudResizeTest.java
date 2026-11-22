package art.arcane.react.client.hud;

import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Layout math of the adaptive widgets and the editor's two-axis resize. */
class HudResizeTest {
  @TempDir
  Path directory;
  private HudRenderer renderer;
  private final StubDraw draw = new StubDraw(640, 360);

  @BeforeEach
  void setUp() {
    Tokens.look(ClientLook.DEFAULT);
    renderer = new HudRenderer(FixtureHudData.sequence(), new HudStore(directory, (String message) -> {
    }));
    renderer.install();
  }

  @AfterEach
  void tearDown() {
    renderer.close();
    Tokens.look(ClientLook.DEFAULT);
  }

  @Test
  void cardReflowsByShape() {
    MonitorWidget.Card card = new MonitorWidget.Card();
    MonitorWidget.card(140, 137, 4, true, card);
    assertTrue(card.tick);
    assertEquals(2, card.columns);
    assertEquals(4, card.shown);
    assertEquals(27, card.chartH);

    MonitorWidget.card(80, 320, 5, true, card);
    assertEquals(1, card.columns);
    assertEquals(5, card.shown);
    assertTrue(card.chartH > 100, "a tall card gives its spare height to the chart");

    MonitorWidget.card(300, 260, 5, true, card);
    assertEquals(3, card.columns, "five stats even out to three and two");
    assertEquals(5, card.shown);
    assertTrue(card.chartH > 26);

    MonitorWidget.card(140, 100, 5, true, card);
    assertTrue(card.shown < 5, "a short card drops the lowest stats");
    assertTrue(card.shown >= 2);

    MonitorWidget.card(140, 100, 5, false, card);
    assertFalse(card.tick, "a graph elsewhere showing tick time takes the tick row out");
    assertEquals(0, card.chartH);
    assertTrue(card.shown >= 4);
  }

  @Test
  void monitorFormFollowsTheBoxAlone() {
    assertEquals(MonitorWidget.Form.ROW, MonitorWidget.form(400, 20));
    assertEquals(MonitorWidget.Form.ROW, MonitorWidget.form(60, 23));
    assertEquals(MonitorWidget.Form.ROW, MonitorWidget.form(400, 40), "too short for tiles or a card");
    assertEquals(MonitorWidget.Form.TILES, MonitorWidget.form(400, 56));
    assertEquals(MonitorWidget.Form.TILES, MonitorWidget.form(100, 44));
    assertEquals(MonitorWidget.Form.CARD, MonitorWidget.form(96, 44), "not wider than 2.2 times its height");
    assertEquals(MonitorWidget.Form.CARD, MonitorWidget.form(140, 145));
    assertEquals(MonitorWidget.Form.CARD, MonitorWidget.form(70, 240));
  }

  @Test
  void monitorTakesTheSameFormAndSizeInEverySkin() {
    HudLayout layout = HudPresets.minimal();
    int[][] boxes = {{300, 18}, {140, 130}, {320, 70}, {90, 260}};
    for (int[] box : boxes) {
      HudWidgetSpec monitor = layout.widget("monitor-1");
      renderer.applyLayout(layout.replaced(monitor.placed(monitor.placement().sized(box[0], box[1]))));
      String reference = null;
      for (Style style : Style.values()) {
        Tokens.style(style);
        renderer.layout(draw, 1_000L, false);
        HudRect rect = renderer.rect(renderer.config().activeLayout().indexOf("monitor-1"));
        String shape = rect.x + "," + rect.y + " " + rect.w + "x" + rect.h + " "
            + MonitorWidget.form(rect.w, rect.h);
        if (reference == null) {
          reference = shape;
        } else {
          assertEquals(reference, shape, style + " " + box[0] + "x" + box[1]);
        }
      }
    }
  }

  @Test
  void slabPicksColumnsByAspect() {
    MonitorWidget.Tiles tiles = new MonitorWidget.Tiles();
    MonitorWidget.tiles(146, 99, 6, tiles);
    assertEquals(2, tiles.columns);
    assertEquals(4, tiles.shown);
    MonitorWidget.tiles(420, 56, 6, tiles);
    assertEquals(6, tiles.columns);
    assertEquals(1, tiles.rows);
    MonitorWidget.tiles(70, 320, 6, tiles);
    assertEquals(1, tiles.columns);
    assertEquals(6, tiles.shown);
    MonitorWidget.tiles(200, 200, 6, tiles);
    assertEquals(6, tiles.shown);
  }

  @Test
  void otherWidgetsAdaptToTheirBox() {
    assertTrue(GaugeWidget.bar(200, 40));
    assertFalse(GaugeWidget.bar(64, 61));
    assertTrue(GaugeWidget.column(60, 240));
    assertFalse(GaugeWidget.column(64, 61));
    assertEquals(5, OwnersWidget.rows(100, 8));
    assertEquals(1, OwnersWidget.columns(200, 3, 8));
    assertEquals(2, OwnersWidget.columns(260, 3, 8));
    assertEquals(3, OwnersWidget.columns(400, 1, 5));
    assertEquals(1, OwnersWidget.columns(260, 8, 8));
    assertTrue(GraphWidget.points(300) > GraphWidget.points(80));
    assertEquals(1, MapWidget.pixelsPerMapPixel(128, 128, 92, 92, 2.0));
    assertEquals(4, MapWidget.pixelsPerMapPixel(128, 128, 300, 300, 2.0));
    assertEquals(-3, MapWidget.pixelsPerMapPixel(256, 128, 60, 60, 2.0));
  }

  @Test
  void edgesGrabOneOrTwoSides() {
    HudRect rect = new HudRect().set(100, 100, 80, 40);
    assertEquals(HudSnap.RIGHT, HudEditScreen.edgesAt(rect, 181, 120));
    assertEquals(HudSnap.LEFT, HudEditScreen.edgesAt(rect, 99, 120));
    assertEquals(HudSnap.BOTTOM, HudEditScreen.edgesAt(rect, 140, 141));
    assertEquals(HudSnap.TOP | HudSnap.RIGHT, HudEditScreen.edgesAt(rect, 180, 100));
    assertEquals(0, HudEditScreen.edgesAt(rect, 140, 120));
    assertEquals(0, HudEditScreen.edgesAt(rect, 300, 300));
  }

  @Test
  void resizeSnapsOnlyTheMovingEdge() {
    HudSnap snap = new HudSnap();
    HudRect other = new HudRect().set(200, 0, 50, 50);
    HudRect moving = new HudRect().set(100, 100, 98, 40);
    snap.snapEdges(moving, HudSnap.RIGHT, List.of(other), 1, 640, 360);
    assertEquals(100, moving.x);
    assertEquals(100, moving.w);
    assertEquals(200, snap.guideX);
    moving.set(100, 3, 50, 40);
    snap.snapEdges(moving, HudSnap.TOP, List.of(), 0, 640, 360);
    assertEquals(0, moving.y);
    assertEquals(43, moving.h);
  }

  @Test
  void dragResizesEachAxisClampsAndUndoes() {
    renderer.applyLayout(HudPresets.operator());
    HudEditScreen screen = new HudEditScreen(renderer);
    screen.init(640, 360);
    screen.render(draw, 0, 0, 0L);
    int index = screen.layout().indexOf("graph-1");
    HudRect rect = new HudRect().set(renderer.rect(index));

    drag(screen, rect.x, rect.y + rect.h / 2, rect.x - 60, rect.y + rect.h / 2);
    HudPlacement placement = screen.layout().widget("graph-1").placement();
    assertEquals(rect.w + 60.0, placement.width());
    assertEquals(rect.h, placement.height());
    screen.render(draw, 0, 0, 0L);
    assertEquals(rect.right(), renderer.rect(index).right(), "the right edge stays put");

    rect.set(renderer.rect(index));
    drag(screen, rect.x + rect.w / 2, rect.y, rect.x + rect.w / 2, rect.y - 50);
    screen.render(draw, 0, 0, 0L);
    assertEquals(rect.h + 50, renderer.rect(index).h);
    assertEquals(rect.w, renderer.rect(index).w);

    rect.set(renderer.rect(index));
    drag(screen, rect.x, rect.y, rect.right() - 2, rect.bottom() - 2);
    screen.render(draw, 0, 0, 0L);
    HudWidget widget = renderer.widget(index);
    Size minimum = new Size();
    widget.minimum(minimum);
    assertEquals(minimum.width, renderer.rect(index).w);
    assertEquals(minimum.height, renderer.rect(index).h);

    rect.set(renderer.rect(index));
    drag(screen, rect.x, rect.y, -500, -500);
    screen.render(draw, 0, 0, 0L);
    assertEquals(0, renderer.rect(index).x);
    assertEquals(0, renderer.rect(index).y);
    assertEquals(4, screen.undoDepth());
    for (int step = 0; step < 4; step++) {
      screen.undo();
    }
    assertEquals(HudPresets.operator().widget("graph-1"), screen.layout().widget("graph-1"));
  }

  @Test
  void controlArrowsResizeAndShiftArrowsMoveFurther() {
    HudEditScreen screen = new HudEditScreen(renderer);
    screen.init(640, 360);
    screen.render(draw, 0, 0, 0L);
    screen.select("monitor-1");
    HudRect rect = new HudRect().set(renderer.rect(screen.layout().indexOf("monitor-1")));
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.RIGHT, 0, UiKeys.MOD_CONTROL));
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.DOWN, 0, UiKeys.MOD_SHIFT | UiKeys.MOD_CONTROL));
    HudPlacement placement = screen.layout().widget("monitor-1").placement();
    assertEquals(rect.w + 1.0, placement.width());
    assertEquals(rect.h + 4.0, placement.height());
    assertEquals(1, screen.undoDepth(), "consecutive resizes undo as one step");
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.RIGHT, 0, UiKeys.MOD_SHIFT));
    assertEquals(10.0, screen.layout().widget("monitor-1").placement().offsetX());
  }

  @Test
  void resizedWidgetsRenderWithoutAllocating() {
    HudLayout layout = HudPresets.diagnostics();
    for (HudWidgetSpec spec : layout.widgets()) {
      layout = layout.replaced(spec.placed(spec.placement().sized(90, 200)));
    }
    for (Style style : Style.values()) {
      Tokens.style(style);
      renderer.applyLayout(layout);
      for (int frame = 0; frame < 3_000; frame++) {
        renderer.render(draw, 1_000L);
      }
      com.sun.management.ThreadMXBean threads =
          (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
      long thread = Thread.currentThread().getId();
      long before = threads.getThreadAllocatedBytes(thread);
      for (int frame = 0; frame < 1_000; frame++) {
        renderer.render(draw, 1_000L);
      }
      long allocated = threads.getThreadAllocatedBytes(thread) - before;
      assertTrue(allocated < 2_048L, style + " allocated " + allocated + " bytes over 1000 frames");
    }
  }

  private static void drag(HudEditScreen screen, double fromX, double fromY, double toX, double toY) {
    screen.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, fromX, fromY, UiKeys.MOUSE_LEFT, 0));
    screen.mouse(new UiMouseEvent(UiMouseEvent.Action.DRAG, toX, toY, UiKeys.MOUSE_LEFT, 0));
    screen.mouse(new UiMouseEvent(UiMouseEvent.Action.RELEASE, toX, toY, UiKeys.MOUSE_LEFT, 0));
  }
}
