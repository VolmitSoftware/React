package art.arcane.react.client.hud;

import java.util.List;

/**
 * Snaps a moving rectangle's edges and centre to the screen's edges and centre and to other widgets' edges and
 * centres within {@link #DISTANCE}. Reports the guide it snapped to on each axis, or {@link #NONE}.
 */
public final class HudSnap {
  public static final int DISTANCE = 4;
  public static final int NONE = Integer.MIN_VALUE;

  public int guideX = NONE;
  public int guideY = NONE;

  /** Moves {@code moving} in place. {@code others} excludes the moving widget. */
  public void snap(HudRect moving, List<HudRect> others, int otherCount, int screenW, int screenH) {
    int bestX = DISTANCE + 1;
    int deltaX = 0;
    guideX = NONE;
    int bestY = DISTANCE + 1;
    int deltaY = 0;
    guideY = NONE;
    for (int index = -1; index < otherCount; index++) {
      int left;
      int width;
      int top;
      int height;
      if (index < 0) {
        left = 0;
        width = screenW;
        top = 0;
        height = screenH;
      } else {
        HudRect other = others.get(index);
        left = other.x;
        width = other.w;
        top = other.y;
        height = other.h;
      }
      for (int target = 0; target < 3; target++) {
        int tx = left + width * target / 2;
        int ty = top + height * target / 2;
        for (int edge = 0; edge < 3; edge++) {
          int mx = moving.x + moving.w * edge / 2;
          int my = moving.y + moving.h * edge / 2;
          int dx = tx - mx;
          if (Math.abs(dx) < bestX) {
            bestX = Math.abs(dx);
            deltaX = dx;
            guideX = tx;
          }
          int dy = ty - my;
          if (Math.abs(dy) < bestY) {
            bestY = Math.abs(dy);
            deltaY = dy;
            guideY = ty;
          }
        }
      }
    }
    moving.x += deltaX;
    moving.y += deltaY;
  }
}
