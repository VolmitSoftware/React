package art.arcane.react.client.ui;

/**
 * Draws {@link Glyph}s. Each glyph is vector geometry on a 16 unit grid, rasterized once per physical size with
 * {@link Raster}, thresholded to a crisp mask and merged into rectangles that are then filled in physical pixels. Above
 * {@link #SOFT_FROM} pixels a second, faint level smooths curves and diagonals.
 */
public final class GlyphPainter {
  /** Largest cached physical size; bigger requests draw at this size scaled up. */
  public static final int MAX_PIXELS = 128;
  static final int SOFT_FROM = 20;
  private static final float SOFT_ALPHA = 0.42F;
  private static final Glyph[] GLYPHS = Glyph.values();
  private static final int[][][] CACHE = new int[GLYPHS.length][MAX_PIXELS + 1][];

  private GlyphPainter() {
  }

  /** Draws {@code glyph} in a {@code size} GUI unit square at {@code x}, {@code y}. */
  public static void paint(UiDraw draw, Glyph glyph, int x, int y, int size, int argb) {
    if (size <= 0 || (argb >>> 24) == 0) {
      return;
    }
    double scale = draw.guiScale();
    int pixels = (int) Math.round(size * scale);
    if (pixels < 4) {
      return;
    }
    int cached = Math.min(MAX_PIXELS, pixels);
    int[] rects = rects(glyph, cached);
    int soft = Chrome.fade(argb, SOFT_ALPHA);
    draw.pushPose();
    draw.translate(x, y);
    draw.scale((float) (pixels / (double) cached / scale));
    for (int index = 0; index < rects.length; index += 5) {
      int left = rects[index];
      int top = rects[index + 1];
      draw.fill(left, top, left + rects[index + 2], top + rects[index + 3], rects[index + 4] == 0 ? argb : soft);
    }
    draw.popPose();
  }

  /** The glyph's rectangles at {@code pixels}: x, y, w, h, level (0 solid, 1 soft) per entry. */
  public static int[] rects(Glyph glyph, int pixels) {
    int[][] sizes = CACHE[glyph.ordinal()];
    int[] rects = sizes[pixels];
    if (rects == null) {
      rects = build(glyph, pixels);
      sizes[pixels] = rects;
    }
    return rects;
  }

  /** The thresholded mask: 0 empty, 1 solid, 2 soft; row-major {@code pixels * pixels}. */
  public static byte[] mask(Glyph glyph, int pixels) {
    ArraySurface surface = new ArraySurface(pixels, pixels);
    new Shapes(surface, pixels).draw(glyph);
    int[] argb = surface.pixels();
    byte[] mask = new byte[argb.length];
    boolean smooth = pixels >= SOFT_FROM;
    for (int index = 0; index < argb.length; index++) {
      int alpha = argb[index] >>> 24;
      if (alpha >= 128) {
        mask[index] = 1;
      } else if (smooth && alpha >= 48) {
        mask[index] = 2;
      }
    }
    return mask;
  }

  private static synchronized int[] build(Glyph glyph, int pixels) {
    byte[] mask = mask(glyph, pixels);
    int[] out = new int[64];
    int count = 0;
    boolean[] used = new boolean[mask.length];
    for (int row = 0; row < pixels; row++) {
      int column = 0;
      while (column < pixels) {
        int index = row * pixels + column;
        byte level = mask[index];
        if (level == 0 || used[index]) {
          column++;
          continue;
        }
        int end = column;
        while (end < pixels && mask[row * pixels + end] == level && !used[row * pixels + end]) {
          end++;
        }
        int bottom = row + 1;
        while (bottom < pixels && spanMatches(mask, used, pixels, bottom, column, end, level)) {
          bottom++;
        }
        for (int fillRow = row; fillRow < bottom; fillRow++) {
          for (int fillColumn = column; fillColumn < end; fillColumn++) {
            used[fillRow * pixels + fillColumn] = true;
          }
        }
        if (count + 5 > out.length) {
          int[] grown = new int[out.length * 2];
          System.arraycopy(out, 0, grown, 0, count);
          out = grown;
        }
        out[count++] = column;
        out[count++] = row;
        out[count++] = end - column;
        out[count++] = bottom - row;
        out[count++] = level == 1 ? 0 : 1;
        column = end;
      }
    }
    int[] result = new int[count];
    System.arraycopy(out, 0, result, 0, count);
    return result;
  }

  private static boolean spanMatches(byte[] mask, boolean[] used, int pixels, int row, int start, int end, byte level) {
    if (start > 0 && mask[row * pixels + start - 1] == level && !used[row * pixels + start - 1]) {
      return false;
    }
    if (end < pixels && mask[row * pixels + end] == level && !used[row * pixels + end]) {
      return false;
    }
    for (int column = start; column < end; column++) {
      int index = row * pixels + column;
      if (mask[index] != level || used[index]) {
        return false;
      }
    }
    return true;
  }

  /** Glyph geometry on a 16 unit grid, snapped so straight strokes land on whole pixels. */
  private static final class Shapes {
    private static final int INK = 0xFFFFFFFF;
    private static final float PI = (float) Math.PI;
    private final UiSurface surface;
    private final float unit;
    private final float stroke;
    private final float[] points = new float[32];

    Shapes(UiSurface surface, int pixels) {
      this.surface = surface;
      this.unit = pixels / 16.0F;
      this.stroke = Math.max(1.0F, Math.round(1.5F * unit));
    }

    private float snap(float value) {
      float scaled = value * unit;
      return ((int) stroke) % 2 == 1 ? (float) Math.floor(scaled) + 0.5F : Math.round(scaled);
    }

    private void line(float x0, float y0, float x1, float y1) {
      Raster.line(surface, snap(x0), snap(y0), snap(x1), snap(y1), stroke, INK);
    }

    private void path(float... xy) {
      int n = xy.length / 2;
      for (int index = 0; index < n; index++) {
        points[index * 2] = snap(xy[index * 2]);
        points[index * 2 + 1] = snap(xy[index * 2 + 1]);
      }
      Raster.polyline(surface, points, n, stroke, INK);
    }

    private void solid(float... xy) {
      int n = xy.length / 2;
      for (int index = 0; index < xy.length; index++) {
        points[index] = xy[index] * unit;
      }
      Raster.convex(surface, points, n, INK);
    }

    private void rect(float x, float y, float w, float h) {
      int left = Math.round(x * unit);
      int top = Math.round(y * unit);
      int right = Math.max(left + 1, Math.round((x + w) * unit));
      int bottom = Math.max(top + 1, Math.round((y + h) * unit));
      Raster.fill(surface, left, top, right - left, bottom - top, INK);
    }

    private void box(float x, float y, float w, float h) {
      path(x, y, x + w, y, x + w, y + h, x, y + h, x, y);
    }

    private void circle(float cx, float cy, float r) {
      Raster.arc(surface, cx * unit, cy * unit, r * unit, 0.0F, 2.0F * PI, stroke, INK);
    }

    private void arc(float cx, float cy, float r, float a0, float a1) {
      Raster.arc(surface, cx * unit, cy * unit, r * unit, a0, a1, stroke, INK);
    }

    private void disc(float cx, float cy, float r) {
      Raster.disc(surface, cx * unit, cy * unit, Math.max(0.75F, r * unit), INK);
    }

    void draw(Glyph glyph) {
      switch (glyph) {
        case TPS:
          arc(8, 9, 6, -0.75F * PI, 0.75F * PI);
          line(8, 9, 11.5F, 5.5F);
          disc(8, 9, 1.5F);
          break;
        case MSPT:
          circle(8, 9.5F, 5.25F);
          line(8, 1.5F, 8, 4.25F);
          line(5.5F, 1.5F, 10.5F, 1.5F);
          line(8, 9.5F, 8, 6.5F);
          break;
        case MEMORY:
          box(3.5F, 3.5F, 9, 9);
          rect(6.25F, 6.25F, 3.5F, 3.5F);
          line(1, 6, 3.5F, 6);
          line(1, 10, 3.5F, 10);
          line(12.5F, 6, 15, 6);
          line(12.5F, 10, 15, 10);
          break;
        case CHUNK:
          box(2, 2, 12, 12);
          line(8, 2, 8, 14);
          line(2, 8, 14, 8);
          break;
        case ENTITY:
          box(3.5F, 2.5F, 9, 7);
          rect(5.5F, 4.75F, 2, 2);
          rect(8.5F, 4.75F, 2, 2);
          line(5, 9.5F, 5, 14);
          line(11, 9.5F, 11, 14);
          line(5, 12, 11, 12);
          break;
        case PLAYER:
          circle(8, 5, 2.75F);
          arc(8, 15, 5.5F, 1.5F * PI, 2.5F * PI);
          break;
        case WORLD:
          circle(8, 8, 6);
          line(2, 8, 14, 8);
          line(8, 2, 8, 14);
          line(3.5F, 4.75F, 12.5F, 4.75F);
          line(3.5F, 11.25F, 12.5F, 11.25F);
          break;
        case OWNER:
          path(2.5F, 5.5F, 13.5F, 5.5F, 13.5F, 14, 2.5F, 14, 2.5F, 5.5F);
          path(2.5F, 5.5F, 4.5F, 2.5F, 11.5F, 2.5F, 13.5F, 5.5F);
          line(8, 5.5F, 8, 9);
          break;
        case PROFILER:
          rect(2, 2.5F, 12, 2.5F);
          rect(2, 6.75F, 7, 2.5F);
          rect(10.25F, 6.75F, 3.75F, 2.5F);
          rect(2, 11, 4, 2.5F);
          break;
        case SNAPSHOT:
          path(2, 6, 2, 2, 6, 2);
          path(10, 2, 14, 2, 14, 6);
          path(14, 10, 14, 14, 10, 14);
          path(6, 14, 2, 14, 2, 10);
          disc(8, 8, 2);
          break;
        case MAP:
          path(2, 4, 6, 2.5F, 10, 4, 14, 2.5F, 14, 12, 10, 13.5F, 6, 12, 2, 13.5F, 2, 4);
          line(6, 2.5F, 6, 12);
          line(10, 4, 10, 13.5F);
          break;
        case HEATMAP:
          rect(2, 2, 3.5F, 3.5F);
          rect(10.5F, 2, 3.5F, 3.5F);
          rect(6.25F, 6.25F, 3.5F, 3.5F);
          rect(2, 10.5F, 3.5F, 3.5F);
          rect(6.25F, 10.5F, 3.5F, 3.5F);
          box(6.25F, 2, 3.5F, 3.5F);
          box(2, 6.25F, 3.5F, 3.5F);
          box(10.5F, 6.25F, 3.5F, 3.5F);
          box(10.5F, 10.5F, 3.5F, 3.5F);
          break;
        case FEATURE:
          box(1.5F, 4.5F, 13, 7);
          disc(10.5F, 8, 2.25F);
          break;
        case TWEAK:
          line(2, 4, 14, 4);
          line(2, 8, 14, 8);
          line(2, 12, 14, 12);
          rect(9, 2, 2.5F, 4);
          rect(4, 6, 2.5F, 4);
          rect(7.5F, 10, 2.5F, 4);
          break;
        case ACTION:
          path(3, 4, 7, 8, 3, 12);
          line(9, 12, 13.5F, 12);
          break;
        case CONFIG:
          gear();
          break;
        case PLAY:
          solid(4, 2.5F, 13.5F, 8, 4, 13.5F);
          break;
        case STOP:
          rect(3.5F, 3.5F, 9, 9);
          break;
        case RESET:
          arc(8, 8.5F, 5.5F, 0.35F * PI, 2.0F * PI);
          solid(7, 0.25F, 11, 3, 7, 5.75F);
          break;
        case CAMERA:
          box(1.5F, 4.5F, 13, 9);
          rect(5, 2.25F, 6, 2.25F);
          circle(8, 9, 2.75F);
          break;
        case DELETE:
          line(2, 4, 14, 4);
          path(6, 4, 6, 2, 10, 2, 10, 4);
          path(3.5F, 4, 4.5F, 14, 11.5F, 14, 12.5F, 4);
          line(6.75F, 6.5F, 6.75F, 11.5F);
          line(9.25F, 6.5F, 9.25F, 11.5F);
          break;
        case EXPORT:
          path(2, 9, 2, 14, 14, 14, 14, 9);
          line(8, 2, 8, 10.5F);
          path(4.5F, 5.5F, 8, 2, 11.5F, 5.5F);
          break;
        case FILTER:
          path(2, 3, 14, 3, 9.5F, 8.5F, 9.5F, 13.5F, 6.5F, 12, 6.5F, 8.5F, 2, 3);
          break;
        case SEARCH:
          circle(6.75F, 6.75F, 4.5F);
          line(10.25F, 10.25F, 14, 14);
          break;
        case EXPAND:
          path(6, 3.5F, 10.5F, 8, 6, 12.5F);
          break;
        case COLLAPSE:
          path(3.5F, 6, 8, 10.5F, 12.5F, 6);
          break;
        case PIN:
          solid(5, 2, 11, 2, 10, 7.5F, 6, 7.5F);
          line(3.5F, 7.5F, 12.5F, 7.5F);
          line(8, 7.5F, 8, 14.5F);
          break;
        case MOVE:
          line(8, 1.5F, 8, 14.5F);
          line(1.5F, 8, 14.5F, 8);
          path(6, 3.5F, 8, 1.5F, 10, 3.5F);
          path(6, 12.5F, 8, 14.5F, 10, 12.5F);
          path(3.5F, 6, 1.5F, 8, 3.5F, 10);
          path(12.5F, 6, 14.5F, 8, 12.5F, 10);
          break;
        case RESIZE:
          line(3, 13, 13, 3);
          path(8, 3, 13, 3, 13, 8);
          path(3, 8, 3, 13, 8, 13);
          break;
        case EYE:
          eye();
          break;
        case EYE_OFF:
          eye();
          line(2.5F, 13.5F, 13.5F, 2.5F);
          break;
        case THEME:
          circle(8, 8, 6);
          Raster.wedge(surface, 8 * unit, 8 * unit, 0.0F, 6 * unit, 0.0F, PI, INK);
          break;
        case STYLE:
          box(2, 2, 12, 12);
          line(2, 6, 14, 6);
          line(6, 6, 6, 14);
          break;
        case WARN:
          path(8, 2, 14.5F, 13.5F, 1.5F, 13.5F, 8, 2);
          rect(7.25F, 6, 1.5F, 4);
          rect(7.25F, 11, 1.5F, 1.5F);
          break;
        case BAD:
          circle(8, 8, 6);
          line(5.5F, 5.5F, 10.5F, 10.5F);
          line(10.5F, 5.5F, 5.5F, 10.5F);
          break;
        case GOOD:
          circle(8, 8, 6);
          path(5, 8.25F, 7.25F, 10.5F, 11, 6);
          break;
        case CLOSE:
          line(3.5F, 3.5F, 12.5F, 12.5F);
          line(12.5F, 3.5F, 3.5F, 12.5F);
          break;
        case BACK:
          line(3, 8, 13, 8);
          path(7, 4, 3, 8, 7, 12);
          break;
        case CHECK:
          path(2.5F, 8.5F, 6, 12, 13.5F, 4.5F);
          break;
        case PLUS:
          line(8, 2.5F, 8, 13.5F);
          line(2.5F, 8, 13.5F, 8);
          break;
        case MINUS:
          line(2.5F, 8, 13.5F, 8);
          break;
        case LOCK:
          rect(3, 7, 10, 7.5F);
          arc(8, 7, 3.25F, 1.5F * PI, 2.5F * PI);
          break;
        case UNDO:
          line(4, 4.5F, 9, 4.5F);
          arc(9, 8.25F, 3.75F, 0, PI);
          line(9, 12, 5, 12);
          path(6.5F, 2, 4, 4.5F, 6.5F, 7);
          break;
        case REDO:
          line(12, 4.5F, 7, 4.5F);
          arc(7, 8.25F, 3.75F, PI, 2 * PI);
          line(7, 12, 11, 12);
          path(9.5F, 2, 12, 4.5F, 9.5F, 7);
          break;
        default:
          box(2, 2, 12, 12);
          break;
      }
    }

    private void eye() {
      arc(8, 11.3F, 7.3F, -1.1F, 1.1F);
      arc(8, 4.7F, 7.3F, PI - 1.1F, PI + 1.1F);
      disc(8, 8, 2);
    }

    private void gear() {
      circle(8, 8, 4.25F);
      for (int tooth = 0; tooth < 8; tooth++) {
        float angle = tooth * PI / 4.0F;
        float sin = (float) Math.sin(angle);
        float cos = (float) -Math.cos(angle);
        float px = -cos;
        float py = sin;
        float half = 1.1F;
        solid(8 + sin * 4.5F + px * half, 8 + cos * 4.5F + py * half,
            8 + sin * 7.25F + px * half, 8 + cos * 7.25F + py * half,
            8 + sin * 7.25F - px * half, 8 + cos * 7.25F - py * half,
            8 + sin * 4.5F - px * half, 8 + cos * 4.5F - py * half);
      }
    }
  }
}
