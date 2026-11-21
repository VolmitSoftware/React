package art.arcane.react.client.ui;

/** Software drawing into a {@link UiSurface}, in surface pixels. Callers {@link UiSurface#markDirty()} afterwards. */
public final class Raster {
  private Raster() {
  }

  public static void clear(UiSurface surface, int argb) {
    java.util.Arrays.fill(surface.pixels(), argb);
  }

  /** Fills the rectangle, replacing pixels. */
  public static void rect(UiSurface surface, int x, int y, int w, int h, int argb) {
    int left = Math.max(0, x);
    int top = Math.max(0, y);
    int right = Math.min(surface.pixelWidth(), x + w);
    int bottom = Math.min(surface.pixelHeight(), y + h);
    int[] pixels = surface.pixels();
    for (int row = top; row < bottom; row++) {
      int offset = row * surface.pixelWidth();
      java.util.Arrays.fill(pixels, offset + left, offset + Math.max(left, right), argb);
    }
  }

  /** An anti-aliased line {@code width} pixels wide. */
  public static void line(UiSurface surface, float x0, float y0, float x1, float y1, float width, int argb) {
  }

  /** {@code n} points from {@code xy} as x, y pairs. */
  public static void polyline(UiSurface surface, float[] xy, int n, float width, int argb) {
  }

  /** The region between the polyline and {@code baseY}, faded from {@code argbTop} to {@code argbBottom}. */
  public static void area(UiSurface surface, float[] xy, int n, float baseY, int argbTop, int argbBottom) {
  }

  /** Angles in radians, clockwise from 12 o'clock. */
  public static void arc(UiSurface surface, float cx, float cy, float r, float a0, float a1, float width, int argb) {
  }

  public static void wedge(UiSurface surface, float cx, float cy, float rInner, float rOuter, float a0, float a1, int argb) {
  }

  /** A soft under-stroke of the polyline. */
  public static void glow(UiSurface surface, float[] xy, int n, float width, int argb) {
  }
}
