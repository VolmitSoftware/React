package art.arcane.react.client.hud;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.Raster;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.Set;

/** One sampler as a 240 degree arc with the value in the middle, or a bar in a wide or short box. */
public final class GaugeWidget extends BaseWidget {
  private static final int NATURAL_W = 64;
  private static final float SWEEP = (float) (Math.PI * 4.0 / 3.0);
  private static final int STEPS = 200;
  /** The arc's height over its diameter, with the gap at the bottom. */
  private static final float ARC_H = 0.8F;

  private final Set<String> samplers;
  private final TextFit labelFit = new TextFit();
  private UiSurface surface;
  private int pixelSize;
  private int drawnStep = -1;
  private int drawnTrack;
  private int drawnArc;

  public GaugeWidget(HudWidgetSpec spec) {
    super(spec);
    samplers = spec.source().isEmpty() ? Set.of() : Set.of(spec.source());
  }

  @Override
  protected int naturalWidth(UiDraw draw, HudFrame frame) {
    return NATURAL_W;
  }

  @Override
  protected int naturalHeight(UiDraw draw, HudFrame frame, int width) {
    return Tokens.PAD * 2 + Math.round((width - 2 * Tokens.PAD) * ARC_H) + UiFont.CAPTION.size();
  }

  @Override
  public void minimum(Size out) {
    out.set(32, 20);
  }

  /** True when the box is wide enough, or too short, for the arc to read; the gauge then draws a bar. */
  static boolean bar(int w, int h) {
    return w >= h * 1.6F || h < 40;
  }

  /** True when the box is much taller than wide; the gauge then fills a vertical bar. */
  static boolean column(int w, int h) {
    return !bar(w, h) && h >= w * 2.2F;
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    String id = spec.source();
    int w = size.width;
    int h = size.height;
    HudFeed.Sample sample = data.sample(id);
    int status = frame.fade(HudStatus.of(id, sample));
    frame(draw, frame, w, h, status);
    float fraction = fraction(id, sample, data.history(id), data);
    String label = id.isEmpty() ? Tokens.MISSING : data.label(id);
    if (bar(w, h)) {
      bar(draw, frame, id, label, status, fraction, w, h);
      return;
    }
    if (column(w, h)) {
      column(draw, frame, id, label, status, fraction, w, h);
      return;
    }
    int pad = GraphWidget.pad(w, h);
    int caption = UiFont.CAPTION.size();
    int diameter = Math.max(8, Math.min(w - 2 * pad, Math.round((h - 2 * pad - caption - 2) / ARC_H)));
    int left = (w - diameter) / 2;
    int top = Math.max(pad, (h - Math.round(diameter * ARC_H) - caption - 2) / 2);
    int step = fraction == fraction ? Math.round(fraction * STEPS) : -1;
    arc(frame, diameter, step, theme.faint(), or(status, theme.line()));
    draw.blit(surface, left, top, diameter, diameter, 1.0F);
    UiFont font = diameter >= 96 ? UiFont.HERO : diameter >= 40 ? UiFont.TITLE : UiFont.BODY;
    int valueW = valueWidth(draw, frame, id, font);
    int valueY = top + diameter / 2 - font.size() / 2 - 1;
    value(draw, frame, id, w / 2 - valueW / 2, valueY, font, or(status, theme.text()));
    int labelY = Math.min(h - pad - caption, top + Math.round(diameter * ARC_H) + 2);
    label = labelFit.fit(draw, 0, label, w - 2 * pad, UiFont.CAPTION, true);
    draw.text(label, w / 2 - draw.textWidth(label, UiFont.CAPTION, true) / 2, labelY, frame.label(), UiFont.CAPTION,
        true);
  }

  /** Value on top, label at the bottom, and a bar between them that fills upward with quarter notches. */
  private void column(UiDraw draw, HudFrame frame, String id, String label, int status, float fraction, int w,
      int h) {
    Theme theme = frame.theme();
    int pad = GraphWidget.pad(w, h);
    UiFont font = w >= 60 ? UiFont.TITLE : UiFont.BODY;
    int valueW = valueWidth(draw, frame, id, font);
    value(draw, frame, id, (w - valueW) / 2, pad, font, or(status, theme.text()));
    int labelY = h - pad - UiFont.CAPTION.size();
    label = labelFit.fit(draw, 1, label, w - 2 * pad, UiFont.CAPTION, true);
    draw.text(label, (w - draw.textWidth(label, UiFont.CAPTION, true)) / 2, labelY, frame.label(), UiFont.CAPTION,
        true);
    int top = pad + font.size() + 6;
    int bottom = labelY - 5;
    int thickness = Math.max(4, Math.min(16, (w - 2 * pad) / 3));
    int left = (w - thickness) / 2;
    draw.fill(left, top, left + thickness, bottom, theme.faint());
    if (fraction == fraction) {
      draw.fill(left, bottom - Math.round((bottom - top) * fraction), left + thickness, bottom,
          or(status, theme.line()));
    }
    for (int notch = 0; notch <= 4; notch++) {
      int y = bottom - notch * (bottom - top - 1) / 4 - 1;
      draw.hairlineH(left + thickness + 2, left + thickness + 6, y, theme.dim());
      draw.hairlineH(left - 6, left - 2, y, theme.dim());
    }
  }

  /** Label and value on a row over a bar with quarter notches; the bar thickens with spare height. */
  private void bar(UiDraw draw, HudFrame frame, String id, String label, int status, float fraction, int w, int h) {
    Theme theme = frame.theme();
    int pad = GraphWidget.pad(w, h);
    UiFont font = h >= 44 ? UiFont.TITLE : UiFont.BODY;
    int textH = font.size();
    int thickness = Math.max(2, Math.min(8, (h - 2 * pad - textH - 4) / 2));
    int block = textH + 4 + thickness;
    int top = (h - block) / 2;
    int valueW = valueWidth(draw, frame, id, font);
    draw.text(labelFit.fit(draw, 2, label, w - 2 * pad - valueW - 6, UiFont.CAPTION, true), pad,
        top + textH - UiFont.CAPTION.size(), frame.label(), UiFont.CAPTION, true);
    value(draw, frame, id, w - pad - valueW, top, font, or(status, theme.text()));
    int barY = top + textH + 4;
    int inner = w - 2 * pad;
    draw.fill(pad, barY, pad + inner, barY + thickness, theme.faint());
    if (fraction == fraction) {
      draw.fill(pad, barY, pad + Math.round(inner * fraction), barY + thickness, or(status, theme.line()));
    }
    if (barY + thickness + 3 <= h - 2) {
      for (int notch = 0; notch <= 4; notch++) {
        int x = pad + notch * (inner - 1) / 4;
        draw.hairlineV(x, barY + thickness, barY + thickness + 3, theme.dim());
      }
    }
  }

  @Override
  public Set<String> samplers() {
    return samplers;
  }

  @Override
  public void close() {
    if (surface != null) {
      surface.close();
      surface = null;
    }
  }

  /** How far round the arc the value sits: fixed ranges where the sampler has one, else against its history peak. */
  static float fraction(String id, HudFeed.Sample sample, FloatRing history, HudData data) {
    float fixed = HudStatus.fraction(id, sample, data);
    if (fixed == fixed || !sample.available) {
      return fixed;
    }
    float peak = history.max();
    if (!(peak > 0.0F)) {
      return sample.value > 0.0F ? 1.0F : 0.0F;
    }
    return Math.max(0.0F, Math.min(1.0F, sample.value / (peak * 1.1F)));
  }

  private void arc(HudFrame frame, int diameter, int step, int track, int color) {
    int pixels = Math.max(8, (int) Math.round(diameter * frame.pixelScale()));
    if (surface != null && pixels == pixelSize && step == drawnStep && track == drawnTrack && color == drawnArc) {
      return;
    }
    if (surface == null || pixels != pixelSize) {
      close();
      surface = ReactClient.surfaces().create(pixels, pixels);
      pixelSize = pixels;
    }
    drawnStep = step;
    drawnTrack = track;
    drawnArc = color;
    float width = (float) Math.max(2.0, Math.min(pixels / 16.0, frame.pixelScale() * 5.0));
    float radius = pixels / 2.0F - width;
    float centre = pixels / 2.0F;
    Raster.clear(surface, 0);
    Raster.arc(surface, centre, centre, radius, -SWEEP / 2.0F, SWEEP / 2.0F, width, track);
    if (step > 0) {
      Raster.arc(surface, centre, centre, radius, -SWEEP / 2.0F, -SWEEP / 2.0F + SWEEP * step / STEPS, width, color);
    }
    surface.markDirty();
  }
}
