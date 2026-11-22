package art.arcane.react.client.screen.health;

import art.arcane.react.client.ui.Raster;
import art.arcane.react.client.ui.SurfaceSlot;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiSurface;

/**
 * One series drawn across the shared time axis into its own surface. The focal trace takes {@code theme.line} with
 * the area fill and the budget hairline; the others take {@code theme.sub}. Re-rasters only when the points, the
 * scale, the window, the theme or the size change.
 */
final class Trace {
  private static final float FILL_ALPHA = 0.24F;
  private final SurfaceSlot slot = new SurfaceSlot();
  private float[] run = new float[0];
  private long revision = Long.MIN_VALUE;
  private Theme theme;
  private long spanMs;
  private float low;
  private float high;
  private float budget;

  /**
   * Draws {@code series} into the rectangle, scaled {@code low} to {@code high}; {@code budget} draws a dashed hairline
   * when it is a number. Rows of the same window share their time axis, so traces line up.
   */
  void render(UiDraw draw, int x, int y, int w, int h, Series series, long span, Theme look, float bottom, float top,
      boolean focal, float budgetLine) {
    if (w <= 0 || h <= 0) {
      return;
    }
    double scale = draw.guiScale();
    int pixelW = (int) Math.round(w * scale);
    int pixelH = (int) Math.round(h * scale);
    boolean fresh = slot.ensure(pixelW, pixelH);
    UiSurface surface = slot.surface();
    if (surface == null) {
      return;
    }
    if (fresh || series.revision() != revision || look != theme || span != spanMs || bottom != low || top != high
        || Float.compare(budgetLine, budget) != 0) {
      revision = series.revision();
      theme = look;
      spanMs = span;
      low = bottom;
      high = top;
      budget = budgetLine;
      raster(surface, series, focal, scale);
    }
    draw.pushPose();
    draw.translate(x, y);
    draw.scale((float) (1.0 / scale));
    draw.blit(surface, 0, 0, surface.pixelWidth(), surface.pixelHeight(), 1.0F);
    draw.popPose();
  }

  void close() {
    slot.close();
    revision = Long.MIN_VALUE;
  }

  private void raster(UiSurface surface, Series series, boolean focal, double scale) {
    Raster.clear(surface, 0);
    int pixelW = surface.pixelWidth();
    int pixelH = surface.pixelHeight();
    float width = (float) Math.max(1.0, (focal ? 1.0 : 0.75) * scale);
    float pad = width;
    float span = Math.max(1.0F, pixelH - 2.0F * pad);
    float range = high > low ? high - low : 1.0F;
    if (!Float.isNaN(budget)) {
      int dash = (int) Math.max(2, Math.round(2 * scale));
      int budgetY = Math.round(pad + (1.0F - clamp((budget - low) / range)) * span);
      Raster.dashH(surface, 0, pixelW, budgetY, dash, dash * 2, theme.dim());
    }
    int size = series.size();
    if (run.length < Math.max(2, size) * 2) {
      run = new float[Math.max(2, size) * 2];
    }
    int colour = focal ? theme.line() : theme.sub();
    int count = 0;
    for (int index = 0; index <= size; index++) {
      float value = index < size ? series.get(index) : Float.NaN;
      double position = index < size ? series.position(index, spanMs) : -1.0;
      if (index < size && !Float.isNaN(value) && position >= -0.01) {
        run[count * 2] = (float) (position * (pixelW - 1));
        run[count * 2 + 1] = pad + (1.0F - clamp((value - low) / range)) * span;
        count++;
        continue;
      }
      if (count > 0) {
        if (count == 1) {
          run[2] = run[0] + width;
          run[3] = run[1];
          count = 2;
        }
        if (focal) {
          Raster.area(surface, run, count, pixelH, Tokens.alpha(theme.lineRgb(), FILL_ALPHA),
              Tokens.alpha(theme.lineRgb(), 0.0F));
        }
        Raster.polyline(surface, run, count, width, colour);
        count = 0;
      }
    }
    surface.markDirty();
  }

  private static float clamp(float t) {
    return Math.max(0.0F, Math.min(1.0F, t));
  }
}
