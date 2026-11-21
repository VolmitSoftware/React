package art.arcane.react.client.hud;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Raster;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;

import java.util.Set;

/** One sampler as a 240 degree arc with the value in the middle. */
public final class GaugeWidget extends BaseWidget {
  private static final int NATURAL_W = 64;
  private static final float SWEEP = (float) (Math.PI * 4.0 / 3.0);
  private static final int STEPS = 200;

  private final Set<String> samplers;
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
  public void measure(UiDraw draw, HudFrame frame, Size out) {
    int width = width(frame, NATURAL_W);
    int diameter = width - 2 * Tokens.PAD;
    out.set(width, Tokens.PAD * 2 + Math.round(diameter * 0.8F) + UiFont.CAPTION.size());
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    String id = spec.source();
    frame.look().style().skin().frame(draw, 0, 0, size.width, size.height, theme, FrameRole.HUD);
    int pad = Tokens.PAD;
    int diameter = size.width - 2 * pad;
    HudFeed.Sample sample = data.sample(id);
    int status = frame.fade(HudStatus.of(id, sample));
    float fraction = fraction(id, sample, data.history(id), data);
    int step = fraction == fraction ? Math.round(fraction * STEPS) : -1;
    arc(frame, diameter, step, theme.faint(), or(status, theme.line()));
    draw.blit(surface, pad, pad, diameter, diameter, 1.0F);
    int centre = size.width / 2;
    String label = id.isEmpty() ? Tokens.MISSING : data.label(id);
    int valueW = valueWidth(draw, sample, UiFont.TITLE, true, UiFont.CAPTION, label);
    int valueY = pad + diameter / 2 - UiFont.TITLE.size() / 2 - 1;
    value(draw, theme, sample, centre - valueW / 2, valueY, UiFont.TITLE, true, or(status, theme.text()),
        UiFont.CAPTION, label);
    draw.text(label, centre - draw.textWidth(label, UiFont.CAPTION, true) / 2, size.height - pad - UiFont.CAPTION.size(),
        theme.sub(), UiFont.CAPTION, true);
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
    float width = Math.max(2.0F, pixels / 16.0F);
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
