package art.arcane.react.client.ui.kit;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.NullDraw;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KitLogicTest {
  private final long[] now = {10_000L};

  @BeforeEach
  void clock() {
    Motion.clock(() -> now[0]);
  }

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  private static UiKeyEvent press(int key, int modifiers) {
    return new UiKeyEvent(UiKeyEvent.Action.PRESS, key, 0, modifiers);
  }

  private static UiMouseEvent mouse(UiMouseEvent.Action action, double x, double y) {
    return new UiMouseEvent(action, x, y, 0, 0);
  }

  @Test
  void tableColumnsSplitFixedAndWeighted() {
    List<Table.Column> columns = List.of(new Table.Column("Mod", 2, 0, Table.Align.LEFT),
        new Table.Column("ms", 0, 30, Table.Align.RIGHT), new Table.Column("Share", 1, 0, Table.Align.LEFT));
    int[] x = new int[3];
    int[] w = new int[3];
    Table.layout(columns, 200, 6, x, w);
    assertArrayEquals(new int[] {105, 30, 53}, w);
    assertArrayEquals(new int[] {0, 111, 147}, x);
    assertEquals(200, x[2] + w[2]);
    Table.layout(columns, 20, 6, x, w);
    assertEquals(0, w[0]);
    assertEquals(30, w[1]);
  }

  @Test
  void tableKeysMoveSelectionAndRevealIt() {
    Table table = new Table(List.of(new Table.Column("A", 1, 0, Table.Align.LEFT)));
    table.bounds(0, 0, 100, Tokens.ROW * 4);
    List<Integer> picks = new ArrayList<>();
    table.onSelect(picks::add);
    table.rows(50, (int row, int column) -> "r");
    table.key(press(UiKeys.DOWN, 0));
    table.key(press(UiKeys.END, 0));
    assertEquals(List.of(0, 49), picks);
    assertEquals(table.body().maxOffset(), table.body().target());
    table.key(press(UiKeys.HOME, 0));
    assertEquals(0, table.body().target());
    assertEquals(2, table.rowAt(5, Tokens.ROW * 4 - 1));
  }

  @Test
  void sliderSnapsToStepsAndMapsPixels() {
    assertEquals(0.5, Slider.snap(0.52, 0, 1, 0.25), 1e-9);
    assertEquals(1.0, Slider.snap(7, 0, 1, 0.25), 1e-9);
    assertEquals(10.0, Slider.snap(10.0, 10, 20, 3), 1e-9);
    assertEquals(19.0, Slider.snap(19.9, 10, 20, 3), 1e-9);
    assertEquals(0.37, Slider.snap(0.37, 0, 1, 0), 1e-9);
    assertEquals(0.0, Slider.valueAt(0, 10, 104, 0, 100, 1), 1e-9);
    assertEquals(100.0, Slider.valueAt(500, 10, 104, 0, 100, 1), 1e-9);
    assertEquals(50.0, Slider.valueAt(10 + 2 + 50, 10, 104, 0, 100, 1), 1e-9);
    List<Double> seen = new ArrayList<>();
    Slider slider = new Slider(0, 10, 2, 4, seen::add);
    slider.key(press(UiKeys.RIGHT, 0));
    slider.key(press(UiKeys.PAGE_UP, 0));
    slider.key(press(UiKeys.HOME, 0));
    assertEquals(List.of(6.0, 10.0, 0.0), seen);
  }

  @Test
  void sliderDragsAcrossItsTrack() {
    List<Double> seen = new ArrayList<>();
    Slider slider = new Slider(0, 100, 0, 0, seen::add);
    slider.bounds(0, 0, 104, 10);
    assertTrue(slider.mouse(mouse(UiMouseEvent.Action.PRESS, 52, 5)));
    assertTrue(slider.dragging());
    slider.mouse(mouse(UiMouseEvent.Action.DRAG, 200, 5));
    slider.mouse(mouse(UiMouseEvent.Action.RELEASE, 200, 5));
    assertFalse(slider.dragging());
    assertEquals(100.0, slider.value(), 1e-9);
    assertEquals(50.0, seen.get(0), 1e-9);
  }

  @Test
  void stepperClampsAndReports() {
    List<Long> seen = new ArrayList<>();
    Stepper stepper = new Stepper(0, 20, 5, 10, seen::add);
    stepper.key(press(UiKeys.RIGHT, 0));
    stepper.key(press(UiKeys.RIGHT, UiKeys.MOD_SHIFT));
    stepper.key(press(UiKeys.HOME, 0));
    stepper.key(press(UiKeys.LEFT, 0));
    assertEquals(List.of(15L, 20L, 0L), seen);
  }

  @Test
  void scrollEasesToItsTargetAndClamps() {
    ScrollArea area = new ScrollArea();
    area.bounds(0, 0, 100, 50);
    area.contentHeight(500);
    area.step(now[0]);
    assertTrue(area.scroll(10, 10, -1));
    assertEquals(ScrollArea.WHEEL_STEP, area.target());
    now[0] += 16;
    area.step(now[0]);
    assertTrue(area.offset() > 0 && area.offset() < ScrollArea.WHEEL_STEP);
    now[0] += 1000;
    area.step(now[0]);
    assertEquals(ScrollArea.WHEEL_STEP, area.offset());
    area.scrollBy(10_000);
    assertEquals(450, area.target());
    area.reveal(10, 24);
    assertEquals(10, area.target());
    area.contentHeight(20);
    assertEquals(0, area.target());
    assertFalse(area.scroll(10, 10, -1));
  }

  @Test
  void scrollReducedMotionJumps() {
    Motion.reduced(true);
    ScrollArea area = new ScrollArea();
    area.bounds(0, 0, 100, 50);
    area.contentHeight(500);
    area.step(now[0]);
    area.scrollBy(100);
    area.step(now[0] + 1);
    assertEquals(100, area.offset());
  }

  @Test
  void scrollbarThumbDrags() {
    ScrollArea area = new ScrollArea();
    area.bounds(0, 0, 100, 100);
    area.contentHeight(400);
    assertTrue(area.mouse(mouse(UiMouseEvent.Action.PRESS, 99, 5)));
    area.mouse(mouse(UiMouseEvent.Action.DRAG, 99, 1000));
    assertEquals(300, area.offset());
    assertTrue(area.mouse(mouse(UiMouseEvent.Action.RELEASE, 99, 1000)));
    assertFalse(area.mouse(mouse(UiMouseEvent.Action.PRESS, 10, 5)));
  }

  @Test
  void nestedScissorsBalance() {
    NullDraw draw = new NullDraw(400, 300, 2.0);
    RenderContext context = new RenderContext().set(-1, -1, now[0]);
    ScrollArea outer = new ScrollArea();
    outer.bounds(0, 0, 200, 100);
    outer.contentHeight(400);
    Table inner = new Table(List.of(new Table.Column("A", 1, 0, Table.Align.LEFT)));
    inner.bounds(0, 0, 180, 80);
    inner.rows(30, (int row, int column) -> "x");
    outer.begin(draw);
    inner.render(draw, context);
    outer.end(draw);
    outer.render(draw, context);
    assertEquals(0, draw.scissorDepth);
    assertEquals(0, draw.poseDepth);
    assertEquals(2, draw.maxScissorDepth);
  }

  @Test
  void treeKeysExpandCollapseAndClimb() {
    int[] depths = {0, 1, 2, 1, 0};
    boolean[] open = {true, true, false, false, false};
    List<Integer> toggled = new ArrayList<>();
    TreeList tree = new TreeList();
    tree.bounds(0, 0, 200, 100);
    tree.rows(5, new TreeList.Rows() {
      @Override
      public int depth(int row) {
        return depths[row];
      }

      @Override
      public String label(int row) {
        return "n" + row;
      }

      @Override
      public boolean expandable(int row) {
        return row < 2;
      }

      @Override
      public boolean expanded(int row) {
        return open[row];
      }
    });
    tree.onToggle(toggled::add);
    assertEquals(1, tree.parent(2));
    assertEquals(0, tree.parent(3));
    assertEquals(4, tree.parent(4));
    tree.select(2);
    tree.key(press(UiKeys.LEFT, 0));
    assertEquals(1, tree.selected());
    tree.key(press(UiKeys.LEFT, 0));
    assertEquals(List.of(1), toggled);
    tree.select(0);
    tree.key(press(UiKeys.RIGHT, 0));
    assertEquals(1, tree.selected());
    assertTrue(tree.activate());
    assertEquals(List.of(1, 1), toggled);
  }

  @Test
  void focusChainCyclesSkipsAndMovesSpatially() {
    Button a = new Button("a", null, () -> {
    });
    Button b = new Button("b", null, () -> {
    });
    Button c = new Button("c", null, () -> {
    });
    Button below = new Button("d", null, () -> {
    });
    a.bounds(0, 0, 20, 10);
    b.bounds(30, 0, 20, 10);
    c.bounds(60, 0, 20, 10);
    below.bounds(30, 40, 20, 10);
    b.enabled(false);
    FocusChain chain = new FocusChain().add(a).add(b).add(c).add(below);
    chain.key(press(UiKeys.TAB, 0));
    assertSame(a, chain.current());
    assertTrue(a.showsFocus());
    chain.key(press(UiKeys.TAB, 0));
    assertSame(c, chain.current());
    assertFalse(a.focused());
    chain.key(press(UiKeys.TAB, UiKeys.MOD_SHIFT));
    assertSame(a, chain.current());
    chain.key(press(UiKeys.TAB, UiKeys.MOD_SHIFT));
    assertSame(below, chain.current());
    chain.key(press(UiKeys.UP, 0));
    assertSame(a, chain.current());
    chain.mouse(mouse(UiMouseEvent.Action.PRESS, 65, 5));
    assertSame(c, chain.current());
    assertFalse(c.showsFocus());
    chain.mouse(mouse(UiMouseEvent.Action.PRESS, 300, 300));
    assertEquals(null, chain.current());
  }

  @Test
  void focusedButtonActivatesWithEnterAndSpace() {
    int[] runs = {0};
    Button button = new Button("go", null, () -> runs[0]++);
    button.bounds(0, 0, 20, 10);
    FocusChain chain = new FocusChain().add(button);
    chain.step(1);
    chain.key(press(UiKeys.ENTER, 0));
    chain.key(press(UiKeys.SPACE, 0));
    assertEquals(2, runs[0]);
    button.mouse(mouse(UiMouseEvent.Action.PRESS, 5, 5));
    assertTrue(button.pressed());
    button.mouse(mouse(UiMouseEvent.Action.RELEASE, 50, 5));
    assertEquals(2, runs[0]);
    button.mouse(mouse(UiMouseEvent.Action.PRESS, 5, 5));
    button.mouse(mouse(UiMouseEvent.Action.RELEASE, 5, 5));
    assertEquals(3, runs[0]);
  }

  @Test
  void textFieldEditsWithSelectionAndLimit() {
    List<String> seen = new ArrayList<>();
    TextField field = new TextField("react", seen::add);
    field.maxLength(8);
    field.focused(true);
    field.key(press(UiKeys.HOME, 0));
    field.key(press(UiKeys.RIGHT, UiKeys.MOD_SHIFT));
    field.key(press(UiKeys.RIGHT, UiKeys.MOD_SHIFT));
    field.character('X', 0);
    assertEquals("Xact", field.value());
    field.key(press(UiKeys.END, 0));
    field.replace("123456789");
    assertEquals("Xact1234", field.value());
    field.key(press(UiKeys.BACKSPACE, 0));
    assertEquals("Xact123", field.value());
    field.key(press(UiKeys.A, UiKeys.MOD_CONTROL));
    field.key(press(UiKeys.DELETE, 0));
    assertEquals("", field.value());
    assertFalse(field.character(10, 0));
    assertEquals(4, seen.size());
  }

  @Test
  void textFitCutsWithEllipsisAndCaches() {
    NullDraw draw = new NullDraw(100, 100, 1.0);
    TextFit fit = new TextFit();
    String text = "KineticNetwork.update";
    String cut = fit.fit(draw, 0, text, 40, art.arcane.react.client.ui.UiFont.BODY, false);
    assertTrue(cut.endsWith(TextFit.ELLIPSIS));
    assertTrue(draw.textWidth(cut, art.arcane.react.client.ui.UiFont.BODY) <= 40);
    assertSame(cut, fit.fit(draw, 0, text, 40, art.arcane.react.client.ui.UiFont.BODY, false));
    assertSame(text, fit.fit(draw, 1, text, 1000, art.arcane.react.client.ui.UiFont.BODY, false));
  }

  @Test
  void donutFoldsRanksPastSixIntoOther() {
    Donut donut = new Donut();
    donut.bounds(0, 0, 60, 60);
    donut.data(new float[] {9, 8, 7, 6, 5, 4, 3, 2, 1}, 9);
    donut.render(new NullDraw(200, 200, 1.0), new RenderContext().set(-1, -1, now[0]));
    assertEquals(Tokens.SERIES_COUNT + 1, donut.slices());
    donut.data(new float[] {3, 1}, 2);
    donut.render(new NullDraw(200, 200, 1.0), new RenderContext().set(-1, -1, now[0]));
    assertEquals(2, donut.slices());
    assertEquals(0, donut.sliceAt(55, 30, 1.0));
    assertEquals(-1, donut.sliceAt(30, 30, 1.0));
  }

  @Test
  void gaugeTweensItsFill() {
    Gauge gauge = new Gauge("tps");
    gauge.value(1.0F, "20", "", 0);
    assertEquals(0.0F, gauge.shown(now[0]), 1e-6);
    now[0] += Tokens.TWEEN_MS;
    assertEquals(1.0F, gauge.shown(now[0]), 1e-6);
  }

  @Test
  void heatGridZoomsAboutThePointerAndSelects() {
    HeatGrid grid = new HeatGrid();
    grid.bounds(0, 0, 100, 100);
    grid.data(10, 10, new float[100], 0, 1);
    int before = grid.cellAt(55, 55);
    grid.zoomAt(55, 55, 2.0F);
    assertEquals(2.0F, grid.zoom());
    assertEquals(before, grid.cellAt(55, 55));
    int[] picked = {-1, -1};
    grid.onSelect((int column, int row) -> {
      picked[0] = column;
      picked[1] = row;
    });
    grid.mouse(mouse(UiMouseEvent.Action.PRESS, 55, 55));
    grid.mouse(mouse(UiMouseEvent.Action.RELEASE, 55, 55));
    assertEquals(before % 10, picked[0]);
    grid.key(press(UiKeys.RIGHT, 0));
    assertEquals(before % 10 + 1, picked[0]);
  }

  @Test
  void glideSlidesBetweenSamples() {
    Glide glide = new Glide();
    assertTrue(glide.arrive(1, 0));
    assertEquals(1.0F, glide.progress(0));
    assertTrue(glide.arrive(2, 500));
    assertFalse(glide.arrive(2, 600));
    assertEquals(0.2F, glide.progress(600), 1e-6);
    assertEquals(1.0F, glide.progress(2000));
    FloatRing ring = new FloatRing(4);
    ring.push(1);
    assertEquals(1L, ring.revision());
  }

  @Test
  void confirmCancelsWithEscapeAndConfirmsWithEnter() {
    int[] confirmed = {0};
    Confirm confirm = new Confirm();
    confirm.bounds(0, 0, 400, 300);
    confirm.open("Delete snapshot", "Delete", () -> confirmed[0]++);
    assertTrue(confirm.key(press(UiKeys.ENTER, 0)));
    assertEquals(0, confirmed[0]);
    assertFalse(confirm.isOpen());
    confirm.open("Delete snapshot", "Delete", () -> confirmed[0]++);
    confirm.key(press(UiKeys.TAB, 0));
    confirm.key(press(UiKeys.ENTER, 0));
    assertEquals(1, confirmed[0]);
    confirm.open("Delete snapshot", "Delete", () -> confirmed[0]++);
    assertTrue(confirm.key(press(UiKeys.ESCAPE, 0)));
    assertFalse(confirm.isOpen());
    assertFalse(confirm.key(press(UiKeys.ESCAPE, 0)));
  }

  @Test
  void tabsMoveWithArrowsAndClicks() {
    List<Integer> picks = new ArrayList<>();
    Tabs tabs = new Tabs(List.of("One", "Two", "Three"), List.of());
    tabs.bounds(0, 0, 90, 16);
    tabs.onSelect(picks::add);
    tabs.render(new NullDraw(200, 100, 1.0), new RenderContext().set(-1, -1, now[0]));
    tabs.key(press(UiKeys.LEFT, 0));
    tabs.mouse(mouse(UiMouseEvent.Action.PRESS, 40, 5));
    assertEquals(List.of(2, 1), picks);
  }

  @Test
  void narrowGraphRangesKeepDistinctAxisLabels() {
    assertEquals("20", AreaGraph.format(19.97F));
    assertEquals("19.97", AreaGraph.axis(19.97F, true));
    assertEquals("20", AreaGraph.axis(20.0F, true));
    assertEquals("35.3", AreaGraph.axis(35.31F, false));
  }
}
