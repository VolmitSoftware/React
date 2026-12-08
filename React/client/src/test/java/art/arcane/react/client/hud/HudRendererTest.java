package art.arcane.react.client.hud;

import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.maps.MapPick;
import art.arcane.react.client.maps.MapPin;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.MapProjection;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.ui.ArraySurface;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HudRendererTest {
  @TempDir
  Path directory;
  private HudRenderer renderer;
  private HudStore store;
  private final StubDraw draw = new StubDraw(640, 360);

  @BeforeEach
  void setUp() {
    Tokens.look(ClientLook.DEFAULT);
    store = new HudStore(directory, (String message) -> {
    });
    renderer = new HudRenderer(FixtureHudData.sequence(), store);
    renderer.install();
  }

  @AfterEach
  void tearDown() {
    renderer.close();
    MapPin.handler(null);
    Tokens.look(ClientLook.DEFAULT);
  }

  @Test
  void aMapPinPaintsAProjectedTrendAndReusesItsChartSurface() {
    List<ClientFrame> sent = new ArrayList<>();
    List<ArraySurface> surfaces = new ArrayList<>();
    MapClient maps = new MapClient(sent::add, () -> (int w, int h) -> {
      ArraySurface surface = new ArraySurface(w, h);
      surfaces.add(surface);
      return surface;
    });
    maps.session(true);
    HudPlacement placement = HudPlacement.at(HudAnchor.TOP_LEFT, 0, 0).faded(0.8);
    HudFrame frame = new HudFrame().set(0L, (HudData) null, placement, 2.0, false);
    MapWidget pin = new MapWidget(new HudWidgetSpec("pin", HudWidgetType.MAP, "tick-time", "1x1", placement), maps);
    StubDraw stub = new StubDraw(120, 90);
    Size size = new Size();
    size.set(120, 90);
    pin.render(stub, frame, size);
    ClientFrame.MapOpen open = (ClientFrame.MapOpen) sent.get(0);
    MapProjection.Trend trend = new MapProjection.Trend("Tick time", "18 ms", "L 8 ms", "H 24 ms",
        List.of(9F, 11F, 8F, 17F, 14F, 24F, 21F, 18F));
    maps.accept(new ServerFrame.MapData(open.handle(), trend));
    Shots.png(draw -> pin.render(draw, frame, size), 120, 90, 2.0,
        Shots.directory().resolve("maps/projection-hud-pin.png"));
    pin.render(stub, frame, size);
    assertEquals(1, surfaces.size());
    assertTrue(surfaces.get(0).uploads() > 0);
    pin.close();
    assertEquals(new ClientFrame.MapClose(open.handle()), sent.get(1));
  }

  @Test
  void mapsPinAddsASavedMapWidget() {
    assertTrue(MapPin.available());
    int before = renderer.config().activeLayout().widgets().size();
    assertTrue(MapPin.pin(new MapPick("tick-stability", 2, 3)));
    HudLayout layout = renderer.config().activeLayout();
    assertEquals(before + 1, layout.widgets().size());
    HudWidgetSpec map = layout.widgets().get(layout.widgets().size() - 1);
    assertEquals(HudWidgetType.MAP, map.type());
    assertEquals("tick-stability", map.source());
    assertEquals("2x3", map.variant());
    assertEquals(HudAnchor.BOTTOM_LEFT, map.placement().anchor());
    assertTrue(store.load().activeLayout().widgets().contains(map));
  }

  @Test
  void subscriptionIsTheUnionOfVisibleWidgets() {
    assertEquals(Set.of(MonitorWidget.MONITOR_SET, "ticks-per-second", "tick-time", "memory-used-after-gc",
        "memory-used", "memory-free"), renderer.subscription());
    HudLayout layout = renderer.config().activeLayout().added(new HudWidgetSpec("gauge-1", HudWidgetType.GAUGE,
        "chunks", "", HudPlacement.at(HudAnchor.CENTER, 0, 0)));
    renderer.applyLayout(layout);
    assertTrue(renderer.subscription().contains("chunks"));
    HudWidgetSpec gauge = layout.widget("gauge-1");
    renderer.applyLayout(layout.replaced(gauge.placed(gauge.placement().shown(false))));
    assertFalse(renderer.subscription().contains("chunks"));
  }

  @Test
  void themeCyclePersists() {
    Tokens.cycleTheme();
    assertEquals(Theme.CYAN, renderer.config().look().theme());
    assertEquals(Theme.CYAN, store.load().look().theme());
    Tokens.style(Style.SLAB);
    assertEquals(Style.SLAB, store.load().look().style());
  }

  @Test
  void dragSnapsReanchorsAndUndoes() {
    HudEditScreen screen = new HudEditScreen(renderer);
    screen.init(640, 360);
    screen.render(draw, 0, 0, 0L);
    press(screen, 20, 20);
    drag(screen, 16, 20);
    release(screen, 16, 20);
    HudPlacement placement = screen.layout().widget("monitor-1").placement();
    assertEquals(HudAnchor.TOP_LEFT, placement.anchor());
    assertEquals(0.0, placement.offsetX());
    assertEquals(6.0, placement.offsetY());
    assertEquals(placement, store.load().activeLayout().widget("monitor-1").placement());

    screen.render(draw, 0, 0, 0L);
    press(screen, 20, 20);
    drag(screen, 600, 340);
    release(screen, 600, 340);
    screen.render(draw, 0, 0, 0L);
    placement = screen.layout().widget("monitor-1").placement();
    assertEquals(HudAnchor.BOTTOM_RIGHT, placement.anchor());
    HudRect rect = renderer.rect(screen.layout().indexOf("monitor-1"));
    assertEquals(640, rect.right());
    assertEquals(360, rect.bottom());
    assertEquals(2, screen.undoDepth());

    screen.undo();
    screen.undo();
    assertEquals(HudPlacement.at(HudAnchor.TOP_LEFT, 6, 6), screen.layout().widget("monitor-1").placement());
    assertEquals(0, screen.undoDepth());
  }

  @Test
  void nudgeAddRemoveAndResize() {
    HudEditScreen screen = new HudEditScreen(renderer);
    screen.init(640, 360);
    screen.render(draw, 0, 0, 0L);
    screen.select("monitor-1");
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.RIGHT, 0, 0));
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.DOWN, 0, UiKeys.MOD_SHIFT));
    HudPlacement placement = screen.layout().widget("monitor-1").placement();
    assertEquals(7.0, placement.offsetX());
    assertEquals(10.0, placement.offsetY());
    assertEquals(1, screen.undoDepth(), "consecutive nudges undo as one step");

    screen.add(HudWidgetType.GAUGE);
    assertEquals("gauge-1", screen.selected());
    assertNotNull(screen.layout().widget("gauge-1"));
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.DELETE, 0, 0));
    assertNull(screen.layout().widget("gauge-1"));
    assertNull(screen.selected());

    screen.render(draw, 0, 0, 0L);
    HudRect rect = new HudRect().set(renderer.rect(screen.layout().indexOf("monitor-1")));
    press(screen, rect.right() - 2, rect.bottom() - 2);
    screen.mouse(new UiMouseEvent(UiMouseEvent.Action.DRAG, rect.right() + 38, rect.bottom() - 2, UiKeys.MOUSE_LEFT,
        UiKeys.MOD_ALT));
    release(screen, rect.right() + 38, rect.bottom() - 2);
    placement = screen.layout().widget("monitor-1").placement();
    assertEquals(rect.w + 40.0, placement.width());
    assertEquals(rect.h, placement.height());
    assertEquals(HudAnchor.TOP_LEFT, placement.anchor());
    assertEquals(7.0, placement.offsetX());

    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.Z, 0, UiKeys.MOD_CONTROL));
    assertEquals(0.0, screen.layout().widget("monitor-1").placement().width());
    assertEquals(0.0, screen.layout().widget("monitor-1").placement().height());
  }

  @Test
  void layoutsDuplicateDeletePresetAndReset() {
    HudLayouts layouts = new HudLayouts(renderer);
    layouts.duplicate();
    assertEquals("Operator 2", renderer.config().active());
    assertEquals(4, renderer.config().layouts().size());
    layouts.delete();
    assertEquals(3, renderer.config().layouts().size());
    layouts.preset(HudPresets.DIAGNOSTICS);
    assertEquals(HudPresets.DIAGNOSTICS, renderer.config().active());
    HudLayout moved = HudPresets.diagnostics().removed("gauge-1");
    renderer.applyLayout(moved);
    layouts.reset();
    assertEquals(HudPresets.diagnostics(), renderer.config().activeLayout());
    layouts.use(HudPresets.MINIMAL);
    assertEquals(HudPresets.MINIMAL, renderer.config().active());
  }

  @Test
  void undoRedoAndHide() {
    HudEditScreen screen = new HudEditScreen(renderer);
    screen.init(640, 360);
    screen.render(draw, 0, 0, 0L);
    screen.select("owners-1");
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, 72, 0, 0));
    assertFalse(screen.layout().widget("owners-1").placement().visible());
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, 68, 0, 0));
    assertEquals("owners-2", screen.selected());
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.Z, 0, UiKeys.MOD_CONTROL));
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.Z, 0, UiKeys.MOD_CONTROL));
    assertTrue(screen.layout().widget("owners-1").placement().visible());
    assertNull(screen.layout().widget("owners-2"));
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, 89, 0, UiKeys.MOD_CONTROL));
    assertFalse(screen.layout().widget("owners-1").placement().visible());
    assertEquals(store.load().activeLayout(), screen.layout());
  }

  @Test
  void hiddenWhenOfflineOrToggled() {
    FixtureHudData data = FixtureHudData.sequence();
    HudRenderer offline = new HudRenderer(data, store);
    offline.install();
    data.live(false);
    StubDraw counting = new StubDraw(640, 360);
    offline.render(counting, 0L);
    assertEquals(0L, counting.calls);
    data.live(true);
    offline.render(counting, 0L);
    assertTrue(counting.calls > 0L);
    offline.toggle();
    long before = counting.calls;
    offline.render(counting, 0L);
    assertEquals(before, counting.calls);
    offline.close();
  }

  @Test
  void steadyRenderAllocatesNothing() {
    for (Style style : Style.values()) {
      Tokens.style(style);
      renderer.applyLayout(HudPresets.diagnostics());
      for (int frame = 0; frame < 5_000; frame++) {
        renderer.render(draw, 1_000L);
      }
      com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
      long thread = Thread.currentThread().getId();
      long before = threads.getThreadAllocatedBytes(thread);
      for (int frame = 0; frame < 1_000; frame++) {
        renderer.render(draw, 1_000L);
      }
      long allocated = threads.getThreadAllocatedBytes(thread) - before;
      assertTrue(allocated < 2_048L, style + " allocated " + allocated + " bytes over 1000 frames");
    }
  }

  private static void press(HudEditScreen screen, double x, double y) {
    screen.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, UiKeys.MOUSE_LEFT, 0));
  }

  private static void drag(HudEditScreen screen, double x, double y) {
    screen.mouse(new UiMouseEvent(UiMouseEvent.Action.DRAG, x, y, UiKeys.MOUSE_LEFT, 0));
  }

  private static void release(HudEditScreen screen, double x, double y) {
    screen.mouse(new UiMouseEvent(UiMouseEvent.Action.RELEASE, x, y, UiKeys.MOUSE_LEFT, 0));
  }

  @Test
  void theMonitorCommandShowsAndHidesTheMonitorWidget() {
    renderer.monitor(false);
    for (HudWidgetSpec spec : renderer.config().activeLayout().widgets()) {
      if (spec.type() == HudWidgetType.MONITOR) {
        assertFalse(spec.placement().visible());
      }
    }
    assertFalse(renderer.subscription().contains(MonitorWidget.MONITOR_SET));

    renderer.monitor(true);
    assertTrue(renderer.config().replaceVanilla());
    assertTrue(renderer.visible());
    assertTrue(renderer.subscription().contains(MonitorWidget.MONITOR_SET));
  }

  @Test
  void showingTheMonitorAddsOneWhenTheLayoutHasNone() {
    HudLayout layout = renderer.config().activeLayout();
    for (HudWidgetSpec spec : layout.widgets()) {
      if (spec.type() == HudWidgetType.MONITOR) {
        layout = layout.removed(spec.key());
      }
    }
    renderer.applyLayout(layout);

    renderer.monitor(true);

    long monitors = renderer.config().activeLayout().widgets().stream()
        .filter((HudWidgetSpec spec) -> spec.type() == HudWidgetType.MONITOR).count();
    assertEquals(1L, monitors);
  }
}
