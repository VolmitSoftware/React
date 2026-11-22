package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Tokens;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColumnsTest {
  @Test
  void widthClassesHoldWithinTheHysteresis() {
    assertEquals(Columns.Width.WIDE, Columns.classify(Columns.Width.WIDE, 556));
    assertEquals(Columns.Width.REGULAR, Columns.classify(Columns.Width.REGULAR, 564));
    assertEquals(Columns.Width.WIDE, Columns.classify(Columns.Width.REGULAR, 568));
    assertEquals(Columns.Width.REGULAR, Columns.classify(Columns.Width.WIDE, 550));
    assertEquals(Columns.Width.REGULAR, Columns.classify(Columns.Width.REGULAR, 376));
    assertEquals(Columns.Width.COMPACT, Columns.classify(Columns.Width.COMPACT, 384));
    assertEquals(Columns.Width.COMPACT, Columns.classify(Columns.Width.REGULAR, 370));
  }

  @Test
  void wideSplitsFillTheContentWithGutters() {
    Columns columns = new Columns();
    columns.bounds(20, 40, 600, 280, 616);
    Columns.Split split = Columns.Split.NAV_STAGE_INSPECTOR;
    int end = columns.paneX(split, 2) + columns.paneW(split, 2);
    assertEquals(620, end);
    assertEquals(columns.span(3), columns.paneW(split, 0));
    assertEquals(columns.paneX(split, 0) + columns.paneW(split, 0) + Tokens.GUTTER, columns.paneX(split, 1));
    assertFalse(columns.footStrip(split));
  }

  @Test
  void regularFoldsTheInspectorAndCompactShowsOnePane() {
    Columns columns = new Columns();
    columns.bounds(0, 0, 420, 200, 436);
    Columns.Split split = Columns.Split.NAV_STAGE_INSPECTOR;
    assertTrue(columns.visible(split, 1));
    assertFalse(columns.visible(split, 2));
    assertTrue(columns.footStrip(split));
    columns.bounds(0, 0, 280, 140, 296);
    columns.depth(1);
    assertFalse(columns.visible(split, 0));
    assertEquals(280, columns.paneW(split, 1));
  }
}
