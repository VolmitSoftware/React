package art.arcane.react.client.hud;

import art.arcane.react.client.ui.kit.Component;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The dock and the inspector strip never cover the selected widget or its handles: every preset widget at each of the
 * nine anchors, on common window sizes at GUI scales 1 to 4.
 */
class HudEditClearanceTest {
  private static final int[][] WINDOWS = {{1920, 1080}, {1280, 720}, {2560, 1440}, {3840, 2160}, {1366, 768},
      {854, 480}, {1024, 768}};
  private static final int[] INSETS = {6, 40};

  private HudRenderer renderer;
  private long clock = 1_000_000L;

  @BeforeEach
  void open() throws IOException {
    Path directory = Files.createTempDirectory("hud-clearance");
    renderer = new HudRenderer(FixtureHudData.sequence(), new HudStore(directory, (String message) -> {
    }));
    renderer.install();
  }

  @AfterEach
  void close() {
    renderer.close();
  }

  @Test
  void dockAndStripStayOffTheSelectedWidgetAndItsHandles() {
    List<String> failures = new ArrayList<>();
    int cases = 0;
    for (int[] window : WINDOWS) {
      for (int scale = 1; scale <= 4; scale++) {
        int width = (window[0] + scale - 1) / scale;
        int height = (window[1] + scale - 1) / scale;
        for (String preset : HudPresets.NAMES) {
          HudLayout base = HudPresets.named(preset);
          for (HudWidgetSpec spec : base.widgets()) {
            for (HudAnchor anchor : HudAnchor.values()) {
              for (int inset : INSETS) {
                double x = anchor.fx() == 0.0 ? inset : anchor.fx() == 1.0 ? -inset : 0.0;
                double y = anchor.fy() == 0.0 ? inset : anchor.fy() == 1.0 ? -inset : 0.0;
                HudLayout moved = base.replaced(spec.placed(spec.placement().moved(anchor, x, y)));
                String failure = check(moved, spec.key(), width, height, scale);
                cases++;
                if (failure != null) {
                  failures.add(window[0] + "x" + window[1] + " gui " + scale + " " + preset + " " + spec.key() + " "
                      + anchor + " " + inset + ": " + failure);
                }
              }
            }
          }
        }
      }
    }
    assertTrue(cases > 3000, "matrix ran " + cases);
    assertEquals(List.of(), failures.subList(0, Math.min(20, failures.size())), failures.size() + " failures");
  }

  @Test
  void theDockShrinksToGlyphsOnlyWhenTheFullBarCannotFit() {
    HudKeepOut keepOut = new HudKeepOut();
    keepOut.layout(640, 360);
    HudRect out = new HudRect();
    assertEquals(HudDock.FULL, HudDock.place(keepOut, 400, null, null, List.of(), out));
    assertEquals(120, out.x);
    assertEquals(360 - 49 - 4 - HudDock.H, out.y);
    keepOut.layout(320, 180);
    assertEquals(HudDock.GLYPHS, HudDock.place(keepOut, 400, null, null, List.of(), out));
    assertTrue(out.right() <= 316 && out.x >= 4);
  }

  @Test
  void theDockLeavesTheBottomCentreForTheSelectionThenTheTopCentre() {
    HudKeepOut keepOut = new HudKeepOut();
    keepOut.layout(640, 360);
    HudRect out = new HudRect();
    HudRect underDock = new HudRect().set(300, 270, 60, 40);
    assertEquals(HudDock.FULL, HudDock.place(keepOut, 400, underDock, null, List.of(), out));
    assertEquals(keepOut.boss.bottom() + 4, out.y);
    HudRect tall = new HudRect().set(260, 0, 120, 360);
    assertEquals(HudDock.GLYPHS, HudDock.place(keepOut, 400, tall, null, List.of(), out),
        "a centre column leaves only the corners");
    assertFalse(HudKeepOut.overlaps(out, tall));
  }

  @Test
  void theDockStacksWhenOneRowCannotClearTheSelectionAndTheStrip() {
    HudKeepOut keepOut = new HudKeepOut();
    keepOut.layout(214, 120);
    HudRect out = new HudRect();
    HudRect guard = new HudRect().set(12, 12, 59, 43);
    HudRect strip = new HudRect().set(4, 96, 206, 20);
    assertEquals(HudDock.STACKED, HudDock.place(keepOut, 400, guard, strip, List.of(), out));
    assertFalse(HudKeepOut.overlaps(out, guard));
    assertFalse(HudKeepOut.overlaps(out, strip));
    assertEquals(HudDock.height(HudDock.STACKED), out.h);
  }

  @Test
  void theDockPrefersASmallerFormOverCoveringOtherWidgets() {
    HudKeepOut keepOut = new HudKeepOut();
    keepOut.layout(427, 240);
    HudRect out = new HudRect();
    List<HudRect> others = List.of(new HudRect().set(4, 4, 93, 62), new HudRect().set(174, 27, 80, 18),
        new HudRect().set(332, 4, 91, 57));
    HudRect guard = new HudRect().set(330, 190, 97, 50);
    HudRect strip = new HudRect().set(45, 167, 380, 20);
    int form = HudDock.place(keepOut, 340, guard, strip, others, out);
    assertTrue(form != HudDock.FULL, "the labelled bar only fits over a widget");
    for (HudRect other : others) {
      assertFalse(HudKeepOut.overlaps(out, other));
    }
    assertFalse(HudKeepOut.overlaps(out, keepOut.bars));
  }

  @Test
  void theStripNeverSitsOnItsAnchor() {
    HudKeepOut keepOut = new HudKeepOut();
    keepOut.layout(320, 180);
    HudRect out = new HudRect();
    HudRect wide = new HudRect().set(0, 40, 320, 100);
    keepOut.place(200, HudStrip.H, wide, null, 2, out);
    assertFalse(HudKeepOut.overlaps(out, wide));
  }

  /** Renders HUD edit with {@code key} selected and returns what covers its guard, or null when nothing does. */
  private String check(HudLayout layout, String key, int width, int height, int scale) {
    renderer.applyLayout(layout);
    StubDraw draw = new StubDraw(width, height, scale);
    HudEditScreen edit = new HudEditScreen(renderer);
    try {
      edit.init(width, height);
      edit.select(key);
      clock += 120_000L;
      edit.render(draw, -1, -1, clock);
      edit.render(draw, -1, -1, clock + 60_000L);
      edit.render(draw, -1, -1, clock + 60_000L);
      int index = renderer.config().activeLayout().indexOf(key);
      HudRect widget = renderer.shown(index, new HudRect());
      if (widget.w > width - 40 || widget.h > height - 60) {
        return null;
      }
      HudRect guard = HudEditScreen.guard(widget, new HudRect());
      HudRect bounds = new HudRect();
      for (Component component : edit.chrome()) {
        bounds.set(component.x(), component.y(), component.w(), component.h());
        if (HudKeepOut.overlaps(bounds, guard)) {
          return component.getClass().getSimpleName() + " at " + bounds.x + "," + bounds.y + " " + bounds.w + "x"
              + bounds.h + " covers " + guard.x + "," + guard.y + " " + guard.w + "x" + guard.h;
        }
        if (bounds.x < 0 || bounds.y < 0 || bounds.right() > width || bounds.bottom() > height) {
          return component.getClass().getSimpleName() + " off screen at " + bounds.x + "," + bounds.y;
        }
      }
      return null;
    } finally {
      edit.closed();
    }
  }
}
