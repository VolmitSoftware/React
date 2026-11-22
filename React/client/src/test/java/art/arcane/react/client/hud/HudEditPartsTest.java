package art.arcane.react.client.hud;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** History merging, dock relocation, keep-out zones and snapping, presets, and an old settings file. */
class HudEditPartsTest {
  /** A settings file as the HUD resize release wrote it. */
  private static final String OLD_FILE = "{\"version\":2,\"style\":\"strip\",\"theme\":\"amber\",\"reducedMotion\":false,"
      + "\"replaceVanilla\":true,\"hudPeriodMs\":500,\"defaults\":{\"scale\":1.0,\"opacity\":0.9},\"active\":\"Mine\","
      + "\"layouts\":[{\"name\":\"Mine\",\"widgets\":[{\"key\":\"monitor-1\",\"type\":\"monitor\",\"source\":\"\","
      + "\"variant\":\"\",\"anchor\":\"top_left\",\"x\":6.0,\"y\":6.0,\"width\":220.0,\"height\":18.0,\"scale\":1.0,"
      + "\"opacity\":1.0,\"visible\":true},{\"key\":\"graph-1\",\"type\":\"graph\",\"source\":\"tick-time\","
      + "\"variant\":\"area\",\"anchor\":\"bottom_right\",\"x\":-6.0,\"y\":-6.0,\"width\":0.0,\"height\":0.0,"
      + "\"scale\":1.5,\"opacity\":0.6,\"visible\":false}]}]}";

  @Test
  void historyMergesConsecutiveChangesWithTheSameKey() {
    HudHistory history = new HudHistory();
    HudLayout a = HudPresets.minimal();
    HudLayout b = a.renamed("b");
    HudLayout c = a.renamed("c");
    history.record(a, "nudge:monitor-1");
    history.record(b, "nudge:monitor-1");
    assertEquals(1, history.undoDepth());
    history.record(c, "scale:monitor-1");
    assertEquals(2, history.undoDepth());
    assertEquals(c, history.undo(a.renamed("d")));
    assertEquals(1, history.redoDepth());
    history.record(c, "scale:monitor-1");
    assertEquals(0, history.redoDepth(), "a new change drops redo");
    assertEquals(2, history.undoDepth(), "undo splits a merge run");
    for (int step = 0; step < HudHistory.LIMIT + 10; step++) {
      history.record(a, null);
    }
    assertEquals(HudHistory.LIMIT, history.undoDepth());
    history.clear();
    assertNull(history.undo(a));
  }

  @Test
  void dockLeavesTheBottomWhenTheSelectionIsUnderIt() {
    HudRect dock = new HudRect().set(200, 280, 240, 20);
    assertFalse(HudDock.moveUp(dock, null));
    assertFalse(HudDock.moveUp(dock, new HudRect().set(0, 0, 100, 100)));
    assertTrue(HudDock.moveUp(dock, new HudRect().set(300, 250, 60, 40)));
  }

  @Test
  void keepOutZonesFollowTheScreenAndSurfacesAvoidTheCrosshair() {
    HudKeepOut keepOut = new HudKeepOut();
    keepOut.layout(640, 360);
    assertEquals(229, keepOut.bars.x);
    assertEquals(311, keepOut.bars.y);
    assertEquals(0, keepOut.boss.y);
    assertTrue(keepOut.chat.right() <= keepOut.bars.x);
    assertTrue(keepOut.crosshair.contains(320, 180));
    HudRect out = new HudRect();
    for (int y = 0; y < 360; y += 20) {
      keepOut.place(300, 60, new HudRect().set(170, y, 300, 20), null, 4, out);
      assertFalse(keepOut.onCrosshair(out), "spot for anchor at y " + y);
    }
    keepOut.layout(320, 180);
    keepOut.place(316, 60, new HudRect().set(100, 100, 120, 20), null, 4, out);
    assertFalse(keepOut.onCrosshair(out));
  }

  @Test
  void movesSnapToTheGameHudEdges() {
    HudKeepOut keepOut = new HudKeepOut();
    keepOut.layout(640, 360);
    HudSnap snap = new HudSnap();
    List<HudRect> zones = keepOut.rects();
    HudRect moving = new HudRect().set(300, 268, 80, 40);
    snap.snap(moving, zones, zones.size(), 640, 360);
    assertEquals(311, moving.bottom(), "the bottom edge lands on the status bars");
    assertEquals(311, snap.guideY);
  }

  @Test
  void presetsNeverShowAValueTwice() {
    for (HudLayout preset : HudPresets.all()) {
      Set<String> sources = new HashSet<>();
      for (HudWidgetSpec spec : preset.widgets()) {
        if (!spec.source().isEmpty()) {
          assertTrue(sources.add(spec.source()), preset.name() + " repeats " + spec.source());
          assertFalse(HudStatus.TPS.equals(spec.source()), preset.name() + " repeats TPS beside the monitor");
        }
      }
    }
  }

  @Test
  void aSettingsFileFromTheResizeReleaseLoadsAndRoundTrips() throws HudConfigException {
    HudConfig config = HudConfigCodec.read(OLD_FILE);
    HudWidgetSpec monitor = config.activeLayout().widget("monitor-1");
    assertEquals(220.0, monitor.placement().width());
    assertEquals(18.0, monitor.placement().height());
    HudWidgetSpec graph = config.activeLayout().widget("graph-1");
    assertEquals(HudWidgetSpec.AREA, graph.variant());
    assertEquals(1.5, graph.placement().scale());
    assertFalse(graph.placement().visible());
    assertEquals(config, HudConfigCodec.read(HudConfigCodec.write(config)));
  }
}
