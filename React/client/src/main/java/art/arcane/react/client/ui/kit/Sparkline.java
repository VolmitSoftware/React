package art.arcane.react.client.ui.kit;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.ui.Raster;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.SurfaceSlot;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiSurface;

/**
 * A small line over a ring of samples. It re-rasterizes only when the ring's revision, the theme or the size changes,
 * and glides between samples by shifting the blit. Over a threshold, the dashed limit shows and the peak is marked.
 */
public final class Sparkline extends Component {
  private final SurfaceSlot slot = new SurfaceSlot();
  private final Glide glide = new Glide();
  private FloatRing data;
  private float min = Float.NaN;
  private float max = Float.NaN;
  private float threshold = Float.NaN;
  private int rank;
  private float[] points = new float[0];
  private Theme rasterTheme;
  private float stepPx;

  public void data(FloatRing ring) {
    if (ring != data) {
      data = ring;
      glide.reset();
      rasterTheme = null;
    }
  }

  /** A fixed value range; NaN bounds scale to the data. */
  public void range(float low, float high) {
    min = low;
    max = high;
    rasterTheme = null;
  }

  /** The series rank whose colour the line takes. */
  public void rank(int seriesRank) {
    rank = seriesRank;
    rasterTheme = null;
  }

  /** A limit drawn dashed; samples above it mark the peak in {@link Tokens#BAD}. NaN removes it. */
  public void threshold(float limit) {
    threshold = limit;
    rasterTheme = null;
  }

  @Override
  public void close() {
    slot.close();
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    if (data == null || data.isEmpty() || w <= 0 || h <= 0) {
      draw.hairlineH(x, x + w, y + h - 1, theme.faint());
      return;
    }
    double scale = draw.guiScale();
    int capacity = Math.max(2, data.capacity());
    float step = (float) (w * scale / (capacity - 1));
    int pixelW = (int) Math.ceil(w * scale + step);
    int pixelH = (int) Math.round(h * scale);
    boolean fresh = slot.ensure(pixelW, pixelH);
    UiSurface surface = slot.surface();
    if (surface == null) {
      return;
    }
    boolean arrived = glide.arrive(data.revision(), context.nowMs());
    if (fresh || arrived || theme != rasterTheme || step != stepPx) {
      stepPx = step;
      rasterTheme = theme;
      raster(surface, theme, scale);
    }
    float shift = stepPx * glide.progress(context.nowMs());
    draw.pushScissor(x, y, x + w, y + h);
    draw.pushPose();
    draw.translate((float) (x - shift / scale), y);
    draw.scale((float) (1.0 / scale));
    draw.blit(surface, 0, 0, surface.pixelWidth(), surface.pixelHeight(), 1.0F);
    draw.popPose();
    draw.popScissor();
  }

  private void raster(UiSurface surface, Theme theme, double scale) {
    Raster.clear(surface, 0);
    int n = data.size();
    if (points.length < n * 2) {
      points = new float[data.capacity() * 2];
    }
    float low = Float.isNaN(min) ? data.min() : min;
    float high = Float.isNaN(max) ? data.max() : max;
    if (!Float.isNaN(threshold) && Float.isNaN(max)) {
      high = Math.max(high, threshold);
    }
    if (!(high > low)) {
      high = low + 1.0F;
    }
    float width = (float) Math.max(1.25, 0.75 * scale);
    float pad = width + 1.0F;
    int pixelW = surface.pixelWidth();
    int pixelH = surface.pixelHeight();
    float span = pixelH - 2.0F * pad;
    int peak = -1;
    for (int index = 0; index < n; index++) {
      float value = data.get(index);
      points[index * 2] = pixelW - 1.0F - (n - 1 - index) * stepPx;
      points[index * 2 + 1] = pad + (1.0F - clamp((value - low) / (high - low))) * span;
      if (!Float.isNaN(threshold) && value > threshold && (peak < 0 || value > data.get(peak))) {
        peak = index;
      }
    }
    if (!Float.isNaN(threshold)) {
      int limitY = Math.round(pad + (1.0F - clamp((threshold - low) / (high - low))) * span);
      int dash = (int) Math.max(2, Math.round(2 * scale));
      Raster.dashH(surface, 0, pixelW, limitY, dash, dash + dash / 2, theme.dim());
    }
    int colour = Tokens.series(theme, rank);
    Raster.glow(surface, points, n, width * 3.0F, Tokens.alpha(colour, 0.22F * (colour >>> 24) / 255.0F));
    Raster.polyline(surface, points, n, width, colour);
    if (peak >= 0) {
      Raster.disc(surface, points[peak * 2], points[peak * 2 + 1], (float) Math.max(2.0, 1.25 * scale), Tokens.BAD);
    }
    surface.markDirty();
  }

  private static float clamp(float value) {
    return value <= 0.0F ? 0.0F : Math.min(1.0F, value);
  }
}
