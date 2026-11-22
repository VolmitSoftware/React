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
    assertEquals(3, runs[0]);
    button.mouse(mouse(UiMouseEvent.Action.RELEASE, 50, 5));
    assertEquals(3, runs[0]);
    button.mouse(mouse(UiMouseEvent.Action.PRESS, 50, 5));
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

  @Test
  void focusScoringPrefersTheAlignedNeighbour() {
    Button origin = new Button("o", null, () -> {
    });
    Button nearOffAxis = new Button("n", null, () -> {
    });
    Button farAligned = new Button("f", null, () -> {
    });
    origin.bounds(0, 0, 20, 16);
    nearOffAxis.bounds(30, 40, 20, 16);
    farAligned.bounds(80, 0, 20, 16);
    FocusChain chain = new FocusChain().add(origin).add(nearOffAxis).add(farAligned);
    chain.focus(origin, true);
    assertTrue(chain.key(press(UiKeys.RIGHT, 0)));
    assertSame(farAligned, chain.current());
    assertFalse(chain.key(press(UiKeys.RIGHT, 0)));
    assertTrue(chain.key(press(UiKeys.DOWN, 0)));
    assertSame(nearOffAxis, chain.current());
  }

  @Test
  void focusReturnsByIdAndAfterAnOverlay() {
    Button first = new Button("a", null, () -> {
    });
    Button second = new Button("b", null, () -> {
    });
    first.id("apply");
    second.id("reset");
    first.bounds(0, 0, 20, 16);
    second.bounds(30, 0, 20, 16);
    FocusChain chain = new FocusChain().add(first).add(second);
    chain.focus(second, true);
    chain.overlayOpened();
    chain.focus(first, true);
    chain.overlayClosed();
    assertSame(second, chain.current());
    Button rebuilt = new Button("b", null, () -> {
    });
    rebuilt.id("reset");
    rebuilt.bounds(30, 0, 20, 16);
    String remembered = chain.focusedId();
    chain.clear();
    chain.add(first).add(rebuilt);
    assertTrue(chain.restore(remembered));
    assertSame(rebuilt, chain.current());
    assertFalse(chain.restore("missing"));
  }

  @Test
  void focusMarkShowsAfterKeysAndHidesOnPointerMove() {
    Button button = new Button("a", null, () -> {
    });
    button.bounds(0, 0, 20, 16);
    FocusChain chain = new FocusChain().add(button);
    chain.key(press(UiKeys.TAB, 0));
    assertTrue(chain.markVisible());
    assertTrue(button.showsFocus());
    chain.mouse(mouse(UiMouseEvent.Action.MOVE, 100, 100));
    assertFalse(chain.markVisible());
    assertFalse(button.showsFocus());
    assertSame(button, chain.current());
    chain.glide(true);
    chain.key(press(UiKeys.TAB, 0));
    assertTrue(chain.markVisible());
    assertFalse(button.showsFocus());
  }

  @Test
  void breadcrumbsDropWholeCrumbsFromTheStart() {
    List<Integer> picked = new ArrayList<>();
    Breadcrumbs crumbs = new Breadcrumbs(picked::add);
    crumbs.crumbs(List.of("CONTROLS", "Features", "Performance and load", "Dynamic activation range"));
    NullDraw draw = new NullDraw(640, 360, 1.0);
    RenderContext context = new RenderContext();
    crumbs.bounds(0, 0, 1000, 16);
    crumbs.render(draw, context.set(-1, -1, now[0]));
    assertEquals(0, crumbs.first());
    int last = draw.textWidth("Dynamic activation range", art.arcane.react.client.ui.UiFont.BODY, true);
    crumbs.bounds(0, 0, last + 40, 16);
    crumbs.render(draw, context.set(-1, -1, now[0]));
    assertEquals(3, crumbs.first());
    crumbs.bounds(0, 0, 10, 16);
    crumbs.render(draw, context.set(-1, -1, now[0]));
    assertEquals(3, crumbs.first());
    crumbs.bounds(0, 0, 1000, 16);
    crumbs.render(draw, context.set(-1, -1, now[0]));
    crumbs.mouse(mouse(UiMouseEvent.Action.PRESS, 2, 8));
    assertEquals(List.of(0), picked);
  }

  @Test
  void inspectorKeepsThePreviewThenReturnsToTheSelection() {
    Inspector<String> inspector = new Inspector<>(false);
    assertEquals(null, inspector.shown(0L));
    inspector.commit("iris");
    inspector.preview("minecraft");
    assertEquals("minecraft", inspector.shown(100L));
    inspector.leave(100L);
    assertEquals("minecraft", inspector.shown(100L + Tokens.INSPECTOR_RETURN_MS - 1));
    inspector.preview("react");
    assertEquals("react", inspector.shown(400L));
    inspector.leave(400L);
    assertEquals("iris", inspector.shown(400L + Tokens.INSPECTOR_RETURN_MS));
  }

  @Test
  void inlineConfirmTakesTheSlotAndCancelsOnEscapeOrAPressElsewhere() {
    int[] runs = {0};
    Button button = new Button("Apply", null, () -> runs[0]++);
    button.confirm(true);
    button.bounds(0, 0, 80, 20);
    button.mouse(mouse(UiMouseEvent.Action.PRESS, 10, 10));
    assertTrue(button.confirming());
    assertEquals(0, runs[0]);
    button.mouse(mouse(UiMouseEvent.Action.RELEASE, 10, 10));
    button.mouse(mouse(UiMouseEvent.Action.PRESS, 60, 10));
    assertFalse(button.confirming());
    assertEquals(0, runs[0]);
    button.activate();
    assertTrue(button.key(press(UiKeys.ESCAPE, 0)));
    assertFalse(button.confirming());
    button.activate();
    button.mouse(mouse(UiMouseEvent.Action.PRESS, 300, 300));
    assertFalse(button.confirming());
    button.activate();
    button.mouse(mouse(UiMouseEvent.Action.PRESS, 10, 10));
    assertEquals(1, runs[0]);
    assertFalse(button.confirming());
  }

  @Test
  void numberTweenCountsInFixedCellsAndJumpsUnderReducedMotion() {
    NumberTween tween = new NumberTween();
    tween.set("1,000.0 ms", now[0]);
    assertTrue(tween.set("2,000.0 ms", now[0]));
    now[0] += Tokens.TWEEN_MS / 2;
    String middle = new String(tween.chars(), 0, tween.frame(now[0]));
    assertTrue(middle.endsWith(" ms") && middle.contains(","), middle);
    double value = tween.current(now[0]);
    assertTrue(value > 1000.0 && value < 2000.0, String.valueOf(value));
    assertEquals(middle.length(), "2,000.0 ms".length());
    now[0] += Tokens.TWEEN_MS;
    assertEquals("2,000.0 ms", new String(tween.chars(), 0, tween.frame(now[0])));
    assertFalse(tween.set("--", now[0]));
    assertEquals("--", new String(tween.chars(), 0, tween.frame(now[0])));
    Motion.reduced(true);
    try {
      tween.set("5", now[0]);
      assertFalse(tween.set("9", now[0]));
      assertEquals("9", new String(tween.chars(), 0, tween.frame(now[0])));
    } finally {
      Motion.reduced(false);
    }
  }

  @Test
  void textFieldCommitsOnEnterOrBlurAndRevertsOnEscape() {
    List<String> commits = new ArrayList<>();
    TextField field = new TextField("300", (String value) -> {
    });
    field.onCommit(commits::add);
    field.bounds(0, 0, 80, 20);
    field.focused(true);
    field.character('0', 0);
    field.key(press(UiKeys.ENTER, 0));
    assertEquals(List.of("3000"), commits);
    field.character('1', 0);
    assertTrue(field.key(press(UiKeys.ESCAPE, 0)));
    assertEquals("3000", field.value());
    assertFalse(field.key(press(UiKeys.ESCAPE, 0)));
    field.character('5', 0);
    field.focused(false);
    assertEquals(List.of("3000", "30005"), commits);
  }

  @Test
  void depthChangeSlidesInFromTheSideItCameFrom() {
    Columns columns = new Columns();
    columns.bounds(0, 0, 280, 200, 296);
    assertEquals(Columns.Width.COMPACT, columns.width());
    assertEquals(0, columns.depthOffset(now[0]));
    columns.depth(1);
    assertEquals(Columns.DEPTH_TRAVEL, columns.depthOffset(now[0]));
    assertEquals(0.0F, columns.depthAlpha(now[0]));
    columns.depth(0);
    assertEquals(-Columns.DEPTH_TRAVEL, columns.depthOffset(now[0]));
    now[0] += Tokens.DEPTH_MS;
    assertEquals(0, columns.depthOffset(now[0]));
    assertEquals(1.0F, columns.depthAlpha(now[0]));
  }

  @Test
  void placedPanesDrawEdgesOnlyBetweenShownPanes() {
    Columns columns = new Columns();
    columns.bounds(20, 40, 600, 280, 616);
    Pane nav = new Pane(art.arcane.react.client.ui.PaneRole.NAV, false);
    Pane stage = new Pane(art.arcane.react.client.ui.PaneRole.STAGE, false);
    Inspector<String> inspector = new Inspector<>(false);
    columns.place(nav, Columns.Split.NAV_STAGE_INSPECTOR, 0);
    columns.place(stage, Columns.Split.NAV_STAGE_INSPECTOR, 1);
    columns.place(inspector, Columns.Split.NAV_STAGE_INSPECTOR, 2);
    assertFalse(nav.leftEdge());
    assertTrue(stage.leftEdge());
    assertTrue(inspector.leftEdge());
    columns.place(stage, Columns.Split.STAGE_INSPECTOR, 0);
    assertFalse(stage.leftEdge());
    assertEquals(columns.x(), stage.x());
  }
}
