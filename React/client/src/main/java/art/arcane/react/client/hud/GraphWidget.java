package art.arcane.react.client.hud;

import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.Locale;
import java.util.Set;

/**
 * One sampler's recent history as a line or a filled area, with its current value. The chart fills the box: a short
 * box puts label, chart and value on one row, a narrow one stacks the value under the label, and a large one shows
 * more history with its value range on the axis. Tick time scales 0 to the budget.
 */
public final class GraphWidget extends BaseWidget {
  private static final int NATURAL_W = 130;
  private static final int CHART_H = 34;
  private static final int HEADER = 11;
  private static final int MIN_POINTS = 30;
  private static final float POINTS_PER_UNIT = 1.6F;
  private static final int AXIS_W = 120;
  private static final int AXIS_H = 40;

  private final HudChart chart = new HudChart();
  private final Set<String> samplers;
  private float axisLow = Float.NaN;
  private float axisHigh = Float.NaN;
  private String lowText = "";
  private String highText = "";

  public GraphWidget(HudWidgetSpec spec) {
    super(spec);
    samplers = spec.source().isEmpty() ? Set.of() : Set.of(spec.source());
  }

  @Override
  protected int naturalWidth(UiDraw draw, HudFrame frame) {
    return NATURAL_W;
  }

  @Override
  protected int naturalHeight(UiDraw draw, HudFrame frame, int width) {
    return Tokens.PAD * 2 + HEADER + CHART_H;
  }

  @Override
  public void minimum(Size out) {
    out.set(48, 16);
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
    int pad = pad(w, h);
    int inner = w - 2 * pad;
    String label = id.isEmpty() ? Tokens.MISSING : data.label(id);
    int color = or(status, theme.text());
    int valueW = valueWidth(draw, frame, id, UiFont.BODY);
    int labelW = draw.textWidth(label, UiFont.CAPTION, true);
    if (h - 2 * pad < HEADER + 12) {
      int y = (h - UiFont.BODY.size()) / 2;
      draw.text(label, pad, y + 1, frame.label(), UiFont.CAPTION, true);
      value(draw, frame, id, w - pad - valueW, y - 1, UiFont.BODY, color);
      int left = pad + labelW + 6;
      int right = w - pad - valueW - 6;
      if (right - left >= 16) {
        plot(draw, frame, id, left, Math.max(2, pad - 2), right - left, h - 2 * Math.max(2, pad - 2), theme);
      }
      return;
    }
    int top;
    if (labelW + valueW + 6 > inner) {
      draw.text(label, pad, pad, frame.label(), UiFont.CAPTION, true);
      value(draw, frame, id, pad, pad + 9, UiFont.BODY, color);
      top = pad + 9 + UiFont.BODY.size() + 4;
    } else {
      draw.text(label, pad, pad, frame.label(), UiFont.CAPTION, true);
      value(draw, frame, id, w - pad - valueW, pad - 2, UiFont.BODY, color);
      if (labelW + valueW + GLYPH + 12 <= inner) {
        statusMark(draw, status, w - pad - valueW - GLYPH - 3, pad - 1);
      }
      top = pad + HEADER;
    }
    int chartH = h - pad - top;
    if (chartH < 6) {
      return;
    }
    plot(draw, frame, id, pad, top, inner, chartH, theme);
    draw.hairlineH(pad, pad + inner, top + chartH, theme.dim());
    if (inner >= AXIS_W && chartH >= AXIS_H && chart.high() > chart.low()) {
      axis(sample, chart.low(), chart.high());
      draw.text(highText, pad + 2, top + 1, theme.sub(), UiFont.CAPTION);
      draw.text(lowText, pad + 2, top + chartH - UiFont.CAPTION.size() - 2, theme.sub(), UiFont.CAPTION);
    }
  }

  @Override
  public Set<String> samplers() {
    return samplers;
  }

  @Override
  public void close() {
    chart.close();
  }

  static int pad(int w, int h) {
    return Math.max(3, Math.min(Tokens.PAD, Math.min(w, h) / 6));
  }

  /** History shown: more samples as the chart widens, every sample from about 190 units. */
  static int points(int width) {
    return Math.max(MIN_POINTS, Math.min(HudFeed.HISTORY, Math.round(width * POINTS_PER_UNIT)));
  }

  private void plot(UiDraw draw, HudFrame frame, String id, int x, int y, int w, int h, Theme theme) {
    boolean tick = HudStatus.MSPT.equals(id);
    boolean tps = HudStatus.TPS.equals(id);
    float min = tick || tps ? 0.0F : Float.NaN;
    float max = tick ? Tokens.MSPT_BUDGET : tps ? Tokens.TPS_MAX : Float.NaN;
    chart.draw(draw, frame, frame.data().history(id), x, y, w, h, points(w), min, max, theme.line(),
        HudWidgetSpec.AREA.equals(spec.variant()));
    if (tick) {
      dashed(draw, x, x + w, Math.round(chart.y(Tokens.MSPT_BUDGET, y, h)), 3, 4, theme.dim());
    }
  }

  /**
   * Formats the range ends when they move, which is at most once per sample, in the units the sample displays in
   * (memory samples carry bytes but show gigabytes).
   */
  private void axis(HudFeed.Sample sample, float low, float high) {
    if (low == axisLow && high == axisHigh) {
      return;
    }
    axisLow = low;
    axisHigh = high;
    double unit = displayUnit(sample);
    double span = (high - low) / unit;
    String format = span < 1.0 ? "%.2f" : span < 10.0 ? "%.1f" : "%,.0f";
    lowText = String.format(Locale.ROOT, format, low / unit);
    highText = String.format(Locale.ROOT, format, high / unit);
  }

  /** Raw value per displayed unit, read off the sample's own display; 1 when the display is not a plain number. */
  static double displayUnit(HudFeed.Sample sample) {
    if (!sample.available || sample.display == null || sample.value == 0.0F) {
      return 1.0;
    }
    try {
      double shown = Double.parseDouble(sample.display.replace(",", ""));
      double unit = shown == 0.0 ? 1.0 : sample.value / shown;
      return unit > 0.0 && Math.abs(Math.log10(unit)) >= 1.0 ? unit : 1.0;
    } catch (NumberFormatException exception) {
      return 1.0;
    }
  }
}
