package art.arcane.react.client.hud;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HudSnapTest {
  private final HudSnap snap = new HudSnap();

  @Test
  void snapsToScreenEdgesWithinFourUnits() {
    HudRect moving = new HudRect().set(3, 200, 50, 20);
    snap.snap(moving, List.of(), 0, 640, 360);
    assertEquals(0, moving.x);
    assertEquals(0, snap.guideX);
    assertEquals(HudSnap.NONE, snap.guideY);
    assertEquals(200, moving.y);
  }

  @Test
  void leavesFarRectanglesAlone() {
    HudRect moving = new HudRect().set(5, 100, 50, 20);
    snap.snap(moving, List.of(), 0, 640, 360);
    assertEquals(5, moving.x);
    assertEquals(HudSnap.NONE, snap.guideX);
  }

  @Test
  void snapsCentreToScreenCentre() {
    HudRect moving = new HudRect().set(297, 40, 50, 20);
    snap.snap(moving, List.of(), 0, 640, 360);
    assertEquals(295, moving.x);
    assertEquals(320, snap.guideX);
  }

  @Test
  void snapsToAnotherWidgetsEdgeOnBothAxes() {
    HudRect other = new HudRect().set(100, 100, 80, 40);
    HudRect moving = new HudRect().set(182, 138, 30, 30);
    snap.snap(moving, List.of(other), 1, 640, 360);
    assertEquals(180, moving.x);
    assertEquals(140, moving.y);
    assertEquals(180, snap.guideX);
    assertEquals(140, snap.guideY);
  }

  @Test
  void picksTheNearestTarget() {
    HudRect a = new HudRect().set(100, 0, 10, 10);
    HudRect b = new HudRect().set(0, 0, 103, 10);
    HudRect moving = new HudRect().set(102, 200, 20, 20);
    snap.snap(moving, List.of(a, b), 2, 640, 360);
    assertEquals(103, moving.x);
  }
}
