package art.arcane.react.client.ui;

import java.util.Arrays;

/**
 * Software drawing into a {@link UiSurface}, in surface pixels, blending source-over with straight alpha. Shapes are
 * anti-aliased by pixel-centre coverage. Callers {@link UiSurface#markDirty()} afterwards. Not thread-safe beyond the
 * render thread: strokes share one coverage buffer.
 */
public final class Raster {
  private static final float TAU = (float) (Math.PI * 2.0);
  private static float[] coverage = new float[0];

  private Raster() {
  }

  public static void clear(UiSurface surface, int argb) {
    Arrays.fill(surface.pixels(), argb);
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
      Arrays.fill(pixels, offset + left, offset + Math.max(left, right), argb);
    }
  }

  /** Blends the rectangle over what is there. */
  public static void fill(UiSurface surface, int x, int y, int w, int h, int argb) {
    int left = Math.max(0, x);
    int top = Math.max(0, y);
    int right = Math.min(surface.pixelWidth(), x + w);
    int bottom = Math.min(surface.pixelHeight(), y + h);
    int[] pixels = surface.pixels();
    int stride = surface.pixelWidth();
    for (int row = top; row < bottom; row++) {
      for (int column = left; column < right; column++) {
        blend(pixels, row * stride + column, argb, 1.0F);
      }
    }
  }

  /** A dashed horizontal line one pixel tall. */
  public static void dashH(UiSurface surface, int x0, int x1, int y, int dash, int gap, int argb) {
    int period = Math.max(1, dash + gap);
    for (int x = x0; x < x1; x += period) {
      fill(surface, x, y, Math.min(dash, x1 - x), 1, argb);
    }
  }

  /** An anti-aliased line {@code width} pixels wide with round ends. */
  public static synchronized void line(UiSurface surface, float x0, float y0, float x1, float y1, float width, int argb) {
    Bounds box = Bounds.INSTANCE.reset();
    stroke(surface, x0, y0, x1, y1, width, false, box);
    composite(surface, box, argb);
  }

  /** {@code n} points from {@code xy} as x, y pairs, joined without overlap darkening. */
  public static synchronized void polyline(UiSurface surface, float[] xy, int n, float width, int argb) {
    path(surface, xy, n, width, false, argb);
  }

  /** A soft under-stroke of the polyline, fading to nothing {@code width / 2} from the centre line. */
  public static synchronized void glow(UiSurface surface, float[] xy, int n, float width, int argb) {
    path(surface, xy, n, width, true, argb);
  }

  /**
   * The region between the polyline and {@code baseY}, faded from {@code argbTop} at the highest point to
   * {@code argbBottom} at {@code baseY}. Points must run left to right.
   */
  public static void area(UiSurface surface, float[] xy, int n, float baseY, int argbTop, int argbBottom) {
    if (n < 2) {
      return;
    }
    int stride = surface.pixelWidth();
    int height = surface.pixelHeight();
    int[] pixels = surface.pixels();
    float peak = baseY;
    for (int index = 0; index < n; index++) {
      peak = Math.min(peak, xy[index * 2 + 1]);
    }
    float span = Math.max(1.0F, baseY - peak);
    int start = Math.max(0, (int) Math.floor(xy[0]));
    int end = Math.min(stride, (int) Math.ceil(xy[(n - 1) * 2]));
    int segment = 0;
    for (int column = start; column < end; column++) {
      float cx = column + 0.5F;
      while (segment < n - 2 && xy[(segment + 1) * 2] < cx) {
        segment++;
      }
      float ax = xy[segment * 2];
      float ay = xy[segment * 2 + 1];
      float bx = xy[segment * 2 + 2];
      float by = xy[segment * 2 + 3];
      float t = bx == ax ? 0.0F : Math.max(0.0F, Math.min(1.0F, (cx - ax) / (bx - ax)));
      float top = ay + (by - ay) * t;
      int first = Math.max(0, (int) Math.floor(top));
      int last = Math.min(height, (int) Math.ceil(baseY));
      for (int row = first; row < last; row++) {
        float cover = Math.min(1.0F, row + 1.0F - top) * Math.min(1.0F, baseY - row);
        if (cover <= 0.0F) {
          continue;
        }
        float fade = Math.max(0.0F, Math.min(1.0F, (row + 0.5F - peak) / span));
        blend(pixels, row * stride + column, Motion.mix(argbTop, argbBottom, fade), cover);
      }
    }
  }

  /** A stroked arc. Angles in radians, clockwise from 12 o'clock; butt ends. */
  public static void arc(UiSurface surface, float cx, float cy, float r, float a0, float a1, float width, int argb) {
    float half = width / 2.0F;
    ring(surface, cx, cy, r - half, r + half, a0, a1, argb);
  }

  /** A filled ring sector between the radii; {@code rInner} 0 makes a pie slice. */
  public static void wedge(UiSurface surface, float cx, float cy, float rInner, float rOuter, float a0, float a1, int argb) {
    ring(surface, cx, cy, rInner, rOuter, a0, a1, argb);
  }

  public static void disc(UiSurface surface, float cx, float cy, float r, int argb) {
    ring(surface, cx, cy, 0.0F, r, 0.0F, TAU, argb);
  }

  /** A filled convex polygon of {@code n} points, either winding. */
  public static void convex(UiSurface surface, float[] xy, int n, int argb) {
    if (n < 3) {
      return;
    }
    float area = 0.0F;
    float minX = Float.MAX_VALUE;
    float minY = Float.MAX_VALUE;
    float maxX = -Float.MAX_VALUE;
    float maxY = -Float.MAX_VALUE;
    for (int index = 0; index < n; index++) {
      int next = (index + 1) % n;
      area += xy[index * 2] * xy[next * 2 + 1] - xy[next * 2] * xy[index * 2 + 1];
      minX = Math.min(minX, xy[index * 2]);
      maxX = Math.max(maxX, xy[index * 2]);
      minY = Math.min(minY, xy[index * 2 + 1]);
      maxY = Math.max(maxY, xy[index * 2 + 1]);
    }
    float sign = area >= 0.0F ? 1.0F : -1.0F;
    int stride = surface.pixelWidth();
    int[] pixels = surface.pixels();
    int left = Math.max(0, (int) Math.floor(minX) - 1);
    int right = Math.min(stride, (int) Math.ceil(maxX) + 1);
    int top = Math.max(0, (int) Math.floor(minY) - 1);
    int bottom = Math.min(surface.pixelHeight(), (int) Math.ceil(maxY) + 1);
    for (int row = top; row < bottom; row++) {
      float py = row + 0.5F;
      for (int column = left; column < right; column++) {
        float px = column + 0.5F;
        float outside = -Float.MAX_VALUE;
        for (int index = 0; index < n; index++) {
          int next = (index + 1) % n;
          float ex = xy[next * 2] - xy[index * 2];
          float ey = xy[next * 2 + 1] - xy[index * 2 + 1];
          float length = (float) Math.sqrt(ex * ex + ey * ey);
          if (length == 0.0F) {
            continue;
          }
          float distance = sign * ((px - xy[index * 2]) * ey - (py - xy[index * 2 + 1]) * ex) / length;
          outside = Math.max(outside, distance);
        }
        float cover = clamp(0.5F - outside);
        if (cover > 0.0F) {
          blend(pixels, row * stride + column, argb, cover);
        }
      }
    }
  }

  /** Source-over of {@code argb} at {@code cover} 0..1 onto one straight-alpha pixel. */
  public static void blend(int[] pixels, int index, int argb, float cover) {
    float sa = ((argb >>> 24) / 255.0F) * cover;
    if (sa <= 0.0F) {
      return;
    }
    int dst = pixels[index];
    float da = (dst >>> 24) / 255.0F;
    float keep = da * (1.0F - sa);
    float oa = sa + keep;
    if (oa <= 0.0F) {
      return;
    }
    int r = Math.round((((argb >>> 16) & 0xFF) * sa + ((dst >>> 16) & 0xFF) * keep) / oa);
    int g = Math.round((((argb >>> 8) & 0xFF) * sa + ((dst >>> 8) & 0xFF) * keep) / oa);
    int b = Math.round(((argb & 0xFF) * sa + (dst & 0xFF) * keep) / oa);
    pixels[index] = (Math.round(oa * 255.0F) << 24) | (r << 16) | (g << 8) | b;
  }

  private static void ring(UiSurface surface, float cx, float cy, float inner, float outer, float a0, float a1, int argb) {
    if (outer <= 0.0F) {
      return;
    }
    float span = a1 - a0;
    boolean full = span >= TAU - 1.0e-4F;
    float start = ((a0 % TAU) + TAU) % TAU;
    int stride = surface.pixelWidth();
    int[] pixels = surface.pixels();
    int left = Math.max(0, (int) Math.floor(cx - outer - 1.0F));
    int right = Math.min(stride, (int) Math.ceil(cx + outer + 1.0F));
    int top = Math.max(0, (int) Math.floor(cy - outer - 1.0F));
    int bottom = Math.min(surface.pixelHeight(), (int) Math.ceil(cy + outer + 1.0F));
    for (int row = top; row < bottom; row++) {
      float dy = row + 0.5F - cy;
      for (int column = left; column < right; column++) {
        float dx = column + 0.5F - cx;
        float distance = (float) Math.sqrt(dx * dx + dy * dy);
        float radial = clamp(outer - distance + 0.5F);
        if (inner > 0.0F) {
          radial *= clamp(distance - inner + 0.5F);
        }
        if (radial <= 0.0F) {
          continue;
        }
        if (!full && span > 0.0F) {
          float angle = (float) Math.atan2(dx, -dy);
          float relative = (((angle - start) % TAU) + TAU) % TAU;
          float edge;
          if (relative <= span) {
            edge = Math.min(relative, span - relative) * Math.max(distance, 0.5F) + 0.5F;
          } else {
            edge = 0.5F - Math.min(relative - span, TAU - relative) * Math.max(distance, 0.5F);
          }
          radial *= clamp(edge);
        } else if (!full) {
          continue;
        }
        if (radial > 0.0F) {
          blend(pixels, row * stride + column, argb, radial);
        }
      }
    }
  }

  private static void path(UiSurface surface, float[] xy, int n, float width, boolean soft, int argb) {
    if (n < 1) {
      return;
    }
    Bounds box = Bounds.INSTANCE.reset();
    if (n == 1) {
      stroke(surface, xy[0], xy[1], xy[0], xy[1], width, soft, box);
    }
    for (int index = 0; index + 1 < n; index++) {
      stroke(surface, xy[index * 2], xy[index * 2 + 1], xy[index * 2 + 2], xy[index * 2 + 3], width, soft, box);
    }
    composite(surface, box, argb);
  }

  /** Writes the stroke's coverage into the shared buffer, keeping the larger value per pixel. */
  private static void stroke(UiSurface surface, float x0, float y0, float x1, float y1, float width, boolean soft, Bounds box) {
    int stride = surface.pixelWidth();
    int height = surface.pixelHeight();
    if (coverage.length < stride * height) {
      coverage = new float[stride * height];
    }
    float half = Math.max(0.5F, width / 2.0F);
    float thin = Math.min(1.0F, width);
    float reach = half + 1.0F;
    int left = Math.max(0, (int) Math.floor(Math.min(x0, x1) - reach));
    int right = Math.min(stride, (int) Math.ceil(Math.max(x0, x1) + reach));
    int top = Math.max(0, (int) Math.floor(Math.min(y0, y1) - reach));
    int bottom = Math.min(height, (int) Math.ceil(Math.max(y0, y1) + reach));
    if (left >= right || top >= bottom) {
      return;
    }
    box.include(left, top, right, bottom);
    float ex = x1 - x0;
    float ey = y1 - y0;
    float lengthSquared = ex * ex + ey * ey;
    for (int row = top; row < bottom; row++) {
      float py = row + 0.5F;
      for (int column = left; column < right; column++) {
        float px = column + 0.5F;
        float t = lengthSquared == 0.0F ? 0.0F : Math.max(0.0F, Math.min(1.0F, ((px - x0) * ex + (py - y0) * ey) / lengthSquared));
        float qx = px - (x0 + ex * t);
        float qy = py - (y0 + ey * t);
        float distance = (float) Math.sqrt(qx * qx + qy * qy);
        float cover;
        if (soft) {
          float falloff = clamp(1.0F - distance / half);
          cover = falloff * falloff;
        } else {
          cover = clamp(half + 0.5F - distance) * thin;
        }
        int index = row * stride + column;
        if (cover > coverage[index]) {
          coverage[index] = cover;
        }
      }
    }
  }

  private static void composite(UiSurface surface, Bounds box, int argb) {
    if (box.right <= box.left) {
      return;
    }
    int stride = surface.pixelWidth();
    int[] pixels = surface.pixels();
    for (int row = box.top; row < box.bottom; row++) {
      for (int column = box.left; column < box.right; column++) {
        int index = row * stride + column;
        float cover = coverage[index];
        if (cover > 0.0F) {
          blend(pixels, index, argb, cover);
          coverage[index] = 0.0F;
        }
      }
    }
  }

  private static float clamp(float value) {
    return value <= 0.0F ? 0.0F : Math.min(value, 1.0F);
  }

  private static final class Bounds {
    static final Bounds INSTANCE = new Bounds();
    int left;
    int top;
    int right;
    int bottom;

    Bounds reset() {
      left = Integer.MAX_VALUE;
      top = Integer.MAX_VALUE;
      right = Integer.MIN_VALUE;
      bottom = Integer.MIN_VALUE;
      return this;
    }

    void include(int l, int t, int r, int b) {
      left = Math.min(left, l);
      top = Math.min(top, t);
      right = Math.max(right, r);
      bottom = Math.max(bottom, b);
    }
  }
}
