package art.arcane.react.client.screen.operate;

import java.util.Arrays;

/** Clickable rectangles recorded while drawing, each with an action code and argument. The last added wins. */
public final class Hits {
  public static final int NONE = -1;

  private int count;
  private int[] rects = new int[64 * 6];

  public void clear() {
    count = 0;
  }

  public void add(int x, int y, int w, int h, int code, int arg) {
    if (w <= 0 || h <= 0) {
      return;
    }
    int base = count * 6;
    if (base + 6 > rects.length) {
      rects = Arrays.copyOf(rects, rects.length * 2);
    }
    rects[base] = x;
    rects[base + 1] = y;
    rects[base + 2] = x + w;
    rects[base + 3] = y + h;
    rects[base + 4] = code;
    rects[base + 5] = arg;
    count++;
  }

  /** The topmost hit under the point, or {@link #NONE}. */
  public int find(double px, double py) {
    for (int index = count - 1; index >= 0; index--) {
      int base = index * 6;
      if (px >= rects[base] && py >= rects[base + 1] && px < rects[base + 2] && py < rects[base + 3]) {
        return index;
      }
    }
    return NONE;
  }

  public int code(int hit) {
    return rects[hit * 6 + 4];
  }

  public int arg(int hit) {
    return rects[hit * 6 + 5];
  }

  public int size() {
    return count;
  }

  /** The first hit with {@code code} and {@code arg}, or {@link #NONE}. */
  public int indexOf(int code, int arg) {
    for (int index = 0; index < count; index++) {
      if (rects[index * 6 + 4] == code && rects[index * 6 + 5] == arg) {
        return index;
      }
    }
    return NONE;
  }

  /** Hit {@code hit} as left, top, right and bottom. */
  public int[] bounds(int hit) {
    int base = hit * 6;
    return new int[]{rects[base], rects[base + 1], rects[base + 2], rects[base + 3]};
  }

  /** The centre of hit {@code hit}, as x then y. */
  public double centerX(int hit) {
    return (rects[hit * 6] + rects[hit * 6 + 2]) / 2.0;
  }

  public double centerY(int hit) {
    return (rects[hit * 6 + 1] + rects[hit * 6 + 3]) / 2.0;
  }
}
