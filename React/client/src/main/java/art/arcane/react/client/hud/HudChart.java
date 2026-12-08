package art.arcane.react.client.hud;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.ui.Raster;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiSurface;
import art.arcane.react.client.ui.UiSurfaces;

import java.util.function.Supplier;

/**
 * A line or area chart of the newest samples of a ring, rasterized into a surface. It re-rasterizes only when the
 * ring moves, the size or colour changes; otherwise it only blits.
 */
final class HudChart {
  private final Supplier<UiSurfaces> surfaces;
  private float[] xy = new float[0];
  private UiSurface surface;
  private FloatRing ring;
  private long revision = Long.MIN_VALUE;
  private int pixelW;
  private int pixelH;
  private int lineArgb;
  private boolean area;
  private float fixedMin;
  private float fixedMax;
  private float low;
  private float high;
  private int peakIndex = -1;
  private float peakValue = Float.NaN;
  private int points;

  HudChart() {
    this(ReactClient::surfaces);
  }

  HudChart(Supplier<UiSurfaces> surfaces) {
    this.surfaces = surfaces;
  }

  /** Draws the chart over {@code w} by {@code h} widget units; {@code min} or {@code max} NaN follow the data. */
  void draw(UiDraw draw, HudFrame frame, FloatRing data, int x, int y, int w, int h, int visiblePoints, float min,
      float max, int argb, boolean filled) {
    draw(draw, frame.pixelScale(), 1.0F, data, x, y, w, h, visiblePoints, min, max, argb, filled);
  }

  void draw(UiDraw draw, double pixelScale, float opacity, FloatRing data, int x, int y, int w, int h,
      int visiblePoints, float min, float max, int argb, boolean filled) {
    int pw = Math.max(1, (int) Math.round(w * pixelScale));
    int ph = Math.max(1, (int) Math.round(h * pixelScale));
    int window = Math.max(2, Math.min(visiblePoints, data.capacity()));
    boolean same = surface != null && pw == pixelW && ph == pixelH && data == ring && data.revision() == revision
        && argb == lineArgb && filled == area && sameBound(min, fixedMin) && sameBound(max, fixedMax)
        && window == points;
    if (!same) {
      raster(data, pw, ph, window, min, max, argb, filled);
    }
    if (ring.size() > 0) {
      draw.blit(surface, x, y, w, h, opacity);
    }
  }

  /** The widget-unit y of {@code value} inside a chart drawn at {@code y} with height {@code h}. */
  float y(float value, int y, int h) {
    if (!(high > low)) {
      return y + h;
    }
    return y + h - (value - low) / (high - low) * h;
  }

  /** The value at the chart's bottom edge after the last raster. */
  float low() {
    return low;
  }

  /** The value at the chart's top edge after the last raster. */
  float high() {
    return high;
  }

  /** Index into the visible window of the highest sample, or -1. */
  int peakIndex() {
    return peakIndex;
  }

  float peakValue() {
    return peakValue;
  }

  /** How many samples the last raster spread over the width. */
  int points() {
    return points;
  }

  void close() {
    if (surface != null) {
      surface.close();
      surface = null;
    }
  }

  private void raster(FloatRing data, int pw, int ph, int visiblePoints, float min, float max, int argb,
      boolean filled) {
    if (surface == null || pw != pixelW || ph != pixelH) {
      close();
      surface = surfaces.get().create(pw, ph);
      pixelW = pw;
      pixelH = ph;
    }
    ring = data;
    revision = data.revision();
    lineArgb = argb;
    area = filled;
    fixedMin = min;
    fixedMax = max;
    points = visiblePoints;
    if (xy.length < points * 2) {
      xy = new float[points * 2];
    }
    Raster.clear(surface, 0);
    int count = Math.min(points, data.size());
    int first = data.size() - count;
    float dataLow = Float.NaN;
    float dataHigh = Float.NaN;
    peakIndex = -1;
    peakValue = Float.NaN;
    for (int index = 0; index < count; index++) {
      float value = data.get(first + index);
      if (!(value >= dataLow)) {
        dataLow = value;
      }
      if (!(value <= dataHigh)) {
        dataHigh = value;
        peakIndex = index + (points - count);
        peakValue = value;
      }
    }
    low = Float.isNaN(min) ? Float.isNaN(dataLow) ? 0.0F : dataLow : min;
    high = Float.isNaN(max) ? Float.isNaN(dataHigh) ? 1.0F : dataHigh : Math.max(max, Float.isNaN(dataHigh) ? max
        : dataHigh);
    if (Float.isNaN(min) && Float.isNaN(max)) {
      float pad = Math.max((high - low) * 0.12F, Math.abs(high) * 0.02F + 1e-3F);
      low -= pad;
      high += pad;
    }
    if (count < 1) {
      surface.markDirty();
      return;
    }
    float stroke = (float) Math.max(1.5, Math.min(pw / 160.0, ph / 24.0));
    float step = (pw - stroke) / (float) (points - 1);
    for (int index = 0; index < count; index++) {
      float value = data.get(first + index);
      xy[index * 2] = stroke / 2.0F + (index + points - count) * step;
      xy[index * 2 + 1] = stroke / 2.0F + (high > low ? (high - value) / (high - low) : 1.0F) * (ph - stroke);
    }
    if (filled) {
      Raster.area(surface, xy, count, ph, Tokens.alpha(argb, 0.28F), Tokens.alpha(argb, 0.0F));
    }
    Raster.polyline(surface, xy, count, stroke, argb);
    surface.markDirty();
  }

  private static boolean sameBound(float a, float b) {
    return Float.isNaN(a) ? Float.isNaN(b) : a == b;
  }
}
