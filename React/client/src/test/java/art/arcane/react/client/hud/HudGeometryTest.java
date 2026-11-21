package art.arcane.react.client.hud;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HudGeometryTest {
  @Test
  void placesEachAnchorFromItsOwnCorner() {
    HudRect rect = new HudRect();
    HudGeometry.place(HudPlacement.at(HudAnchor.TOP_LEFT, 6, 6), 100, 40, 640, 360, rect);
    assertRect(rect, 6, 6, 100, 40);
    HudGeometry.place(HudPlacement.at(HudAnchor.TOP_RIGHT, -6, 6), 100, 40, 640, 360, rect);
    assertRect(rect, 534, 6, 100, 40);
    HudGeometry.place(HudPlacement.at(HudAnchor.CENTER, 0, 0), 100, 40, 640, 360, rect);
    assertRect(rect, 270, 160, 100, 40);
    HudGeometry.place(HudPlacement.at(HudAnchor.BOTTOM, 0, -4), 100, 40, 640, 360, rect);
    assertRect(rect, 270, 316, 100, 40);
  }

  @Test
  void scaleGrowsAroundTheAnchor() {
    HudRect rect = new HudRect();
    HudPlacement placement = new HudPlacement(HudAnchor.BOTTOM_RIGHT, -10, -10, 2.0, 1.0, true, 0.0);
    HudGeometry.place(placement, 50, 20, 640, 360, rect);
    assertRect(rect, 530, 310, 100, 40);
  }

  @Test
  void widgetsStayOnScreenWhenTheResolutionShrinks() {
    HudRect rect = new HudRect();
    HudPlacement placement = HudPlacement.at(HudAnchor.TOP_LEFT, 600, 330);
    HudGeometry.place(placement, 100, 40, 640, 360, rect);
    assertRect(rect, 540, 320, 100, 40);
    HudGeometry.place(placement, 100, 40, 427, 240, rect);
    assertRect(rect, 327, 200, 100, 40);
    HudGeometry.place(placement, 500, 300, 427, 240, rect);
    assertEquals(0, rect.x);
    assertEquals(0, rect.y);
  }

  @Test
  void reanchoringKeepsTheRectangleWhereItIs() {
    int[][] spots = {{4, 4}, {300, 10}, {590, 20}, {10, 170}, {280, 150}, {560, 160}, {8, 300}, {270, 310}, {530, 315}};
    HudAnchor[] expected = HudAnchor.values();
    for (int index = 0; index < spots.length; index++) {
      HudRect rect = new HudRect().set(spots[index][0], spots[index][1], 40, 30);
      HudPlacement placement = HudGeometry.anchorAt(HudPlacement.at(HudAnchor.TOP_LEFT, 0, 0), rect, 640, 360);
      assertEquals(expected[index], placement.anchor());
      HudRect back = HudGeometry.place(placement, 40, 30, 640, 360, new HudRect());
      assertRect(back, rect.x, rect.y, 40, 30);
    }
  }

  @Test
  void anchoredWidgetsFollowTheirEdgeAcrossResolutions() {
    HudRect rect = new HudRect().set(590, 300, 40, 30);
    HudPlacement placement = HudGeometry.anchorAt(HudPlacement.at(HudAnchor.TOP_LEFT, 0, 0), rect, 640, 360);
    HudGeometry.place(placement, 40, 30, 427, 240, rect);
    assertRect(rect, 377, 180, 40, 30);
  }

  @Test
  void placementClampsItsValues() {
    HudPlacement placement = new HudPlacement(HudAnchor.TOP, Double.NaN, 3, 9.0, 0.0, true, 5.0);
    assertEquals(0.0, placement.offsetX());
    assertEquals(HudPlacement.MAX_SCALE, placement.scale());
    assertEquals(HudPlacement.MIN_OPACITY, placement.opacity());
    assertEquals(HudPlacement.MIN_WIDTH, placement.width());
    assertEquals(0.0, placement.widened(-1).width());
    assertEquals(HudPlacement.MIN_SCALE, placement.scaled(0.01).scale());
  }

  private static void assertRect(HudRect rect, int x, int y, int w, int h) {
    assertEquals(x, rect.x, "x");
    assertEquals(y, rect.y, "y");
    assertEquals(w, rect.w, "w");
    assertEquals(h, rect.h, "h");
  }
}
