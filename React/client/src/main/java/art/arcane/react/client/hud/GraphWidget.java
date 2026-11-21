package art.arcane.react.client.hud;

import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.Set;

/** One sampler's recent history as a line or a filled area, with its current value. */
public final class GraphWidget extends BaseWidget {
  private static final int NATURAL_W = 130;
  private static final int CHART_H = 34;

  private final HudChart chart = new HudChart();
  private final Set<String> samplers;

  public GraphWidget(HudWidgetSpec spec) {
    super(spec);
    samplers = spec.source().isEmpty() ? Set.of() : Set.of(spec.source());
  }

  @Override
  public void measure(UiDraw draw, HudFrame frame, Size out) {
    out.set(width(frame, NATURAL_W), Tokens.PAD * 2 + 11 + CHART_H);
  }

  @Override
  public void render(UiDraw draw, HudFrame frame, Size size) {
    Theme theme = frame.theme();
    HudData data = frame.data();
    String id = spec.source();
    frame.look().style().skin().frame(draw, 0, 0, size.width, size.height, theme, FrameRole.HUD);
    int pad = Tokens.PAD;
    int inner = size.width - 2 * pad;
    draw.text(id.isEmpty() ? Tokens.MISSING : data.label(id), pad, pad, theme.sub(), UiFont.CAPTION, true);
    HudFeed.Sample sample = data.sample(id);
    int color = or(frame.fade(HudStatus.of(id, sample)), theme.text());
    int width = valueWidth(draw, sample, UiFont.BODY, true);
    value(draw, theme, sample, size.width - pad - width, pad - 2, UiFont.BODY, true, color);
    int top = pad + 11;
    boolean tick = HudStatus.MSPT.equals(id);
    boolean tps = HudStatus.TPS.equals(id);
    float min = tick || tps ? 0.0F : Float.NaN;
    float max = tick ? Tokens.MSPT_BUDGET * 1.25F : tps ? Tokens.TPS_MAX : Float.NaN;
    chart.draw(draw, frame, data.history(id), pad, top, inner, CHART_H, HudFeed.HISTORY, min, max, theme.line(),
        HudWidgetSpec.AREA.equals(spec.variant()));
    if (tick) {
      dashed(draw, pad, pad + inner, Math.round(chart.y(Tokens.MSPT_BUDGET, top, CHART_H)), 3, 4, theme.dim());
    }
    draw.hairlineH(pad, pad + inner, top + CHART_H, theme.dim());
  }

  @Override
  public Set<String> samplers() {
    return samplers;
  }

  @Override
  public void close() {
    chart.close();
  }
}
