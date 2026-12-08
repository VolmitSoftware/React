package art.arcane.react.client.hud;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.protocol.MapProjection;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurfaces;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.List;
import java.util.function.Supplier;

/** Draws the same statistical projection in the gallery, the enlarged map view, and HUD pins. */
public final class MapProjectionChart {
  private final FloatRing history = new FloatRing(MapProjection.MAX_POINTS);
  private final TextFit fit = new TextFit();
  private final HudChart trend;
  private MapProjection projection;

  public MapProjectionChart(Supplier<UiSurfaces> surfaces) {
    trend = new HudChart(surfaces);
  }

  public MapProjection projection() {
    return projection;
  }

  public void show(MapProjection next) {
    if (next.equals(projection)) {
      return;
    }
    if (next instanceof MapProjection.Trend data) {
      if (!(projection instanceof MapProjection.Trend previous) || !previous.samples().equals(data.samples())) {
        updateHistory(data.samples());
      }
    } else {
      trend.close();
    }
    projection = next;
  }

  private void updateHistory(List<Float> samples) {
    history.clear();
    if (samples.isEmpty()) {
      return;
    }
    double low = Double.POSITIVE_INFINITY;
    double high = Double.NEGATIVE_INFINITY;
    for (float value : samples) {
      low = Math.min(low, value);
      high = Math.max(high, value);
    }
    double range = high - low;
    double span = Math.max(1e-9, Math.max(range * 1.3, Math.max(Math.abs(low), Math.abs(high)) * 0.25));
    double start = low - (span - range) / 2;
    for (float value : samples) {
      history.push((float) ((value - start) / span));
    }
  }

  public void draw(UiDraw draw, Theme theme, int x, int y, int w, int h, double pixelScale, float opacity) {
    draw(draw, theme, x, y, w, h, pixelScale, opacity, false);
  }

  public void drawInGallery(UiDraw draw, Theme theme, int x, int y, int w, int h) {
    draw(draw, theme, x, y, w, h, draw.guiScale(), 1.0F, h < 52);
  }

  public void preview(UiDraw draw, Theme theme, int x, int y, int size) {
    draw(draw, theme, x, y, size, size, draw.guiScale(), 1.0F, true);
  }

  private void draw(UiDraw draw, Theme theme, int x, int y, int w, int h, double pixelScale, float opacity,
      boolean compact) {
    if (projection == null || w < 8 || h < 8) {
      return;
    }
    int pad = w >= 120 && h >= 90 ? Tokens.PAD : 3;
    int innerW = w - 2 * pad;
    int top = y + pad;
    int bottom = y + h - pad;
    UiFont font = w >= 120 ? UiFont.BODY : UiFont.CAPTION;
    int line = draw.lineHeight(font);
    if (top + line > bottom) {
      return;
    }
    x += pad;
    String value = projection instanceof MapProjection.Trend data ? data.value() : "";
    if (compact) {
      if (!value.isEmpty()) {
        draw.text(fit.fit(draw, 1, value, innerW, font, true), x, top, theme.line(), font, true);
        top += line + pad;
      }
    } else {
      int valueW = Math.min(innerW, draw.textWidth(value, font, true));
      int titleW = valueW == 0 ? innerW : innerW - valueW - pad;
      draw.text(fit.fit(draw, 0, projection.title(), titleW, font, true), x, top, theme.text(), font, true);
      rightText(draw, 1, value, x + innerW, top, valueW, theme.line(), font, true);
      top += line + pad;
    }
    if (projection instanceof MapProjection.Trend data) {
      drawTrend(draw, theme, data, x, top, innerW, bottom, pixelScale, opacity);
    } else if (projection instanceof MapProjection.Bars data) {
      drawBars(draw, theme, data, x, top, innerW, bottom, compact);
    }
  }

  private void drawTrend(UiDraw draw, Theme theme, MapProjection.Trend data, int x, int y, int w, int bottom,
      double pixelScale, float opacity) {
    if (history.isEmpty() || bottom - y < 5) {
      return;
    }
    int line = draw.lineHeight(UiFont.CAPTION);
    boolean range = bottom - y >= 32 + line && w >= 70;
    if (range) {
      bottom -= line + 4;
      draw.text(fit.fit(draw, 2, data.low(), w / 2 - 2, UiFont.CAPTION, false), x, bottom + 4,
          theme.sub(), UiFont.CAPTION);
      rightText(draw, 3, data.high(), x + w, bottom + 4, w / 2 - 2, theme.sub(), UiFont.CAPTION, false);
    }
    int h = bottom - y;
    draw.fill(x, y, x + w, bottom, Tokens.alpha(Tokens.INK, opacity * 0.55F));
    for (int row = 0; row <= 2; row++) {
      draw.hairlineH(x, x + w, y + (h - 1) * row / 2, theme.dim());
    }
    double scale = Math.min(pixelScale, Math.min(1024.0 / w, 512.0 / h));
    trend.draw(draw, scale, opacity, history, x, y, w, h, history.size(), 0F, 1F, 0xFF000000 | theme.lineRgb(), true);
  }

  private void drawBars(UiDraw draw, Theme theme, MapProjection.Bars data, int x, int y, int w, int bottom,
      boolean compact) {
    int line = draw.lineHeight(UiFont.CAPTION);
    if ((!compact || data.rows().isEmpty()) && !data.status().isEmpty() && bottom - y >= line) {
      draw.text(fit.fit(draw, 2, data.status(), w, UiFont.CAPTION, false), x, y, theme.sub(),
          UiFont.CAPTION);
      y += line + 4;
    }
    int rowHeight = line + (compact ? 4 : 7);
    int columns = Math.max(1, Math.min(3, w / (compact ? 100 : 145)));
    int capacityPerColumn = Math.max(0, (bottom - y) / rowHeight);
    int capacity = capacityPerColumn * columns;
    if (capacity == 0) {
      return;
    }
    boolean overflow = data.rows().size() > capacity;
    int shown = Math.min(data.rows().size(), capacity - (overflow && capacity > 1 ? 1 : 0));
    int rows = overflow ? capacityPerColumn : Math.max(1, (shown + columns - 1) / columns);
    int columnW = (w - 6 * (columns - 1)) / columns;
    for (int index = 0; index < shown; index++) {
      MapProjection.Bar bar = data.rows().get(index);
      int left = x + (index / rows) * (columnW + 6);
      int top = y + (index % rows) * rowHeight;
      int valueW = Math.min(columnW * 2 / 3, draw.textWidth(bar.value(), UiFont.CAPTION));
      draw.text(fit.fit(draw, 4 + 2 * index, bar.label(), columnW - valueW - 4, UiFont.CAPTION, false),
          left, top, theme.text(), UiFont.CAPTION);
      rightText(draw, 5 + 2 * index, bar.value(), left + columnW, top, valueW, theme.sub(),
          UiFont.CAPTION, false);
      int barY = top + line + 1;
      draw.fill(left, barY, left + columnW, barY + 2, theme.faint());
      int extent = Math.round(columnW * bar.fraction());
      if (extent > 0) {
        draw.fill(left, barY, left + extent, barY + 2, theme.line());
      }
    }
    if (shown < capacity && overflow) {
      int left = x + (shown / rows) * (columnW + 6);
      draw.text("+" + (data.rows().size() - shown), left, y + (shown % rows) * rowHeight,
          theme.sub(), UiFont.CAPTION);
    }
  }

  private void rightText(UiDraw draw, int slot, String value, int right, int y, int w, int color, UiFont font,
      boolean strong) {
    String text = fit.fit(draw, slot, value, w, font, strong);
    draw.text(text, right - draw.textWidth(text, font, strong), y, color, font, strong);
  }

  public void close() {
    trend.close();
    projection = null;
    history.clear();
  }
}
