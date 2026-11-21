package art.arcane.react.client.screen.operate;

import java.util.Arrays;

/** Clickable rectangles recorded while drawing, each with an action code and argument. The last added wins. */
final class Hits {
  static final int NONE = -1;

  private int count;
  private int[] rects = new int[64 * 6];

  void clear() {
    count = 0;
  }

  void add(int x, int y, int w, int h, int code, int arg) {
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
  int find(double px, double py) {
    for (int index = count - 1; index >= 0; index--) {
      int base = index * 6;
      if (px >= rects[base] && py >= rects[base + 1] && px < rects[base + 2] && py < rects[base + 3]) {
        return index;
      }
    }
    return NONE;
  }

  int code(int hit) {
    return rects[hit * 6 + 4];
  }

  int arg(int hit) {
    return rects[hit * 6 + 5];
  }

  int size() {
    return count;
  }

  /** The first hit with {@code code} and {@code arg}, or {@link #NONE}. */
  int indexOf(int code, int arg) {
    for (int index = 0; index < count; index++) {
      if (rects[index * 6 + 4] == code && rects[index * 6 + 5] == arg) {
        return index;
      }
    }
    return NONE;
  }

  /** The centre of hit {@code hit}, as x then y. */
  double centerX(int hit) {
    return (rects[hit * 6] + rects[hit * 6 + 2]) / 2.0;
  }

  double centerY(int hit) {
    return (rects[hit * 6 + 1] + rects[hit * 6 + 3]) / 2.0;
  }
}
