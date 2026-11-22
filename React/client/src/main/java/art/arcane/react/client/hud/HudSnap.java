package art.arcane.react.client.hud;

import java.util.List;

/**
 * Snaps a moving rectangle's edges and centre to the screen's edges and centre and to other widgets' edges and
 * centres within {@link #DISTANCE}. Reports the guide it snapped to on each axis, or {@link #NONE}.
 */
public final class HudSnap {
  public static final int DISTANCE = 4;
  public static final int NONE = Integer.MIN_VALUE;
  public static final int LEFT = 1;
  public static final int TOP = 2;
  public static final int RIGHT = 4;
  public static final int BOTTOM = 8;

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

  /**
   * Snaps only the edges a resize moves, named by {@code edges} ({@link #LEFT}, {@link #TOP}, {@link #RIGHT},
   * {@link #BOTTOM}), to screen and widget edges and centres; the opposite edges stay put.
   */
  public void snapEdges(HudRect moving, int edges, List<HudRect> others, int otherCount, int screenW, int screenH) {
    guideX = NONE;
    guideY = NONE;
    int movingX = (edges & LEFT) != 0 ? moving.x : (edges & RIGHT) != 0 ? moving.right() : NONE;
    int movingY = (edges & TOP) != 0 ? moving.y : (edges & BOTTOM) != 0 ? moving.bottom() : NONE;
    int bestX = DISTANCE + 1;
    int bestY = DISTANCE + 1;
    int targetX = NONE;
    int targetY = NONE;
    for (int index = -1; index < otherCount; index++) {
      HudRect other = index < 0 ? null : others.get(index);
      int left = other == null ? 0 : other.x;
      int width = other == null ? screenW : other.w;
      int top = other == null ? 0 : other.y;
      int height = other == null ? screenH : other.h;
      for (int target = 0; target < 3; target++) {
        int tx = left + width * target / 2;
        int ty = top + height * target / 2;
        if (movingX != NONE && Math.abs(tx - movingX) < bestX) {
          bestX = Math.abs(tx - movingX);
          targetX = tx;
        }
        if (movingY != NONE && Math.abs(ty - movingY) < bestY) {
          bestY = Math.abs(ty - movingY);
          targetY = ty;
        }
      }
    }
    if (targetX != NONE) {
      guideX = targetX;
      if ((edges & LEFT) != 0) {
        moving.w += moving.x - targetX;
        moving.x = targetX;
      } else {
        moving.w = targetX - moving.x;
      }
    }
    if (targetY != NONE) {
      guideY = targetY;
      if ((edges & TOP) != 0) {
        moving.h += moving.y - targetY;
        moving.y = targetY;
      } else {
        moving.h = targetY - moving.y;
      }
    }
  }
}
