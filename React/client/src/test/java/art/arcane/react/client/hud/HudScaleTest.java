package art.arcane.react.client.hud;

import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A layout designed at GUI scale 2 on a 1920x1080 window keeps its proportions at every GUI scale and on 854x480 and
 * 2560x1440 windows: every widget stays on screen, nothing overlaps, and each widget covers the same share of the
 * window.
 */
class HudScaleTest {
  /** Window pixels and the GUI scales Minecraft allows there (its scaled screen stays at least 320 by 240). */
  private static final int[][] WINDOWS = {{1920, 1080, 1, 2, 3, 4}, {854, 480, 1, 2}, {2560, 1440, 1, 2, 3, 4}};

  @TempDir
  Path directory;
  private HudRenderer renderer;

  @BeforeEach
  void setUp() {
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
  void factorFitsTheReferenceScreen() {
    assertEquals(1.0, HudGeometry.factor(640, 360));
    assertEquals(1.5, HudGeometry.factor(960, 540));
    assertEquals(0.75, HudGeometry.factor(480, 270));
    assertEquals(0.8, HudGeometry.factor(512, 384), 1e-9);
  }

  @Test
  void layoutSavedAtGuiScaleTwoLooksTheSameEverywhere() {
    for (Style style : Style.values()) {
      Tokens.look(new ClientLook(Theme.MONO, style));
      HudLayout designed = design();
      renderer.applyLayout(designed);
      double[][] reference = shares(1920, 1080, 2);
      for (int[] window : WINDOWS) {
        for (int index = 2; index < window.length; index++) {
          double[][] shares = shares(window[0], window[1], window[index]);
          String where = style + " " + window[0] + "x" + window[1] + " gui " + window[index];
          for (int widget = 0; widget < shares.length; widget++) {
            for (int side = 0; side < 4; side++) {
              assertEquals(reference[widget][side], shares[widget][side], 0.006,
                  where + " " + designed.widgets().get(widget).key() + " side " + side);
            }
          }
          assertNoOverlap(window[0], window[1], window[index], where);
        }
      }
    }
  }

  @Test
  void aSquarerWindowKeepsWidgetsOnScreenAndApart() {
    renderer.applyLayout(design());
    for (int gui = 1; gui <= 3; gui++) {
      assertNoOverlap(1024, 768, gui, "1024x768 gui " + gui);
    }
  }

  @Test
  void boxesKeepTheirWidgetUnitsSoContentsLayOutTheSame() {
    renderer.applyLayout(design());
    int index = renderer.config().activeLayout().indexOf("monitor-1");
    renderer.layout(new StubDraw(960, 540, 2), 0L, false);
    int wide = renderer.rect(index).w;
    renderer.layout(new StubDraw(480, 270, 4), 0L, false);
    int narrow = renderer.rect(index).w;
    assertEquals(wide / 2.0, narrow, 1.0);
  }

  /**
   * The Operator preset as a player would leave it after editing at GUI scale 2 on 1920x1080: the monitor resized
   * tall and the graph stretched wide, both through the editor's own anchoring.
   */
  private HudLayout design() {
    HudLayout layout = HudPresets.operator();
    double factor = HudGeometry.factor(960, 540);
    HudWidgetSpec monitor = layout.widget("monitor-1");
    layout = layout.replaced(monitor.placed(HudGeometry.anchorAt(monitor.placement(),
        new HudRect().set(9, 9, 120, 330), factor, 960, 540, true)));
    HudWidgetSpec graph = layout.widget("graph-1");
    return layout.replaced(graph.placed(HudGeometry.anchorAt(graph.placement(),
        new HudRect().set(560, 450, 390, 81), factor, 960, 540, true)));
  }

  /** Each visible widget's left, top, right and bottom as shares of the window. */
  private double[][] shares(int windowW, int windowH, int gui) {
    int screenW = (windowW + gui - 1) / gui;
    int screenH = (windowH + gui - 1) / gui;
    renderer.layout(new StubDraw(screenW, screenH, gui), 0L, false);
    double[][] out = new double[renderer.count()][];
    for (int index = 0; index < renderer.count(); index++) {
      HudRect rect = renderer.rect(index);
      out[index] = new double[] {rect.x / (double) screenW, rect.y / (double) screenH,
          rect.right() / (double) screenW, rect.bottom() / (double) screenH};
    }
    return out;
  }

  private void assertNoOverlap(int windowW, int windowH, int gui, String where) {
    int screenW = (windowW + gui - 1) / gui;
    int screenH = (windowH + gui - 1) / gui;
    renderer.layout(new StubDraw(screenW, screenH, gui), 0L, false);
    for (int index = 0; index < renderer.count(); index++) {
      HudRect rect = renderer.rect(index);
      if (rect.w == 0) {
        continue;
      }
      assertTrue(rect.x >= 0 && rect.y >= 0 && rect.right() <= screenW && rect.bottom() <= screenH, where);
      for (int other = index + 1; other < renderer.count(); other++) {
        HudRect next = renderer.rect(other);
        if (next.w == 0) {
          continue;
        }
        boolean overlaps = rect.x < next.right() && next.x < rect.right() && rect.y < next.bottom()
            && next.y < rect.bottom();
        assertFalse(overlaps, where + " " + renderer.spec(index).key() + " over " + renderer.spec(other).key());
      }
    }
  }
}
