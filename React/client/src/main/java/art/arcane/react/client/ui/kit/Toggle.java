package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.function.Consumer;

/** A label with a switch at the right end; the knob slides over {@link Tokens#TAB_MS}. */
public final class Toggle extends Component {
  public static final int TRACK_W = 16;
  public static final int TRACK_H = 8;
  private final String label;
  private final Consumer<Boolean> onChange;
  private final Fade hover = new Fade(Tokens.HOVER_MS);
  private final Fade knob = new Fade(Tokens.TAB_MS);
  private final TextFit fit = new TextFit();
  private boolean value;
  private boolean enabled = true;

  public Toggle(String label, boolean value, Consumer<Boolean> onChange) {
    this.label = label;
    this.value = value;
    this.onChange = onChange;
    knob.set(value);
  }

  public boolean value() {
    return value;
  }

  public void value(boolean next) {
    value = next;
  }

  public void enabled(boolean next) {
    enabled = next;
  }

  @Override
  public boolean focusable() {
    return enabled;
  }

  @Override
  public boolean activate() {
    if (!enabled) {
      return false;
    }
    value = !value;
    onChange.accept(value);
    return true;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    float lift = hover.update(context.nowMs(), enabled && (hovered(context) || showsFocus()));
    float on = knob.update(context.nowMs(), value);
    int trackX = x + w - TRACK_W;
    int trackY = y + (h - TRACK_H) / 2;
    int ink = enabled ? Motion.mix(theme.sub(), theme.text(), lift) : Chrome.fade(theme.sub(), 0.5F);
    String shown = fit.fit(draw, 0, label, Math.max(0, trackX - x - Tokens.PAD), UiFont.BODY, false);
    draw.text(shown, x, Chrome.middle(draw, y, h, UiFont.BODY), ink, UiFont.BODY);
    int lineColour = enabled ? theme.line() : theme.dim();
    if (on > 0.0F) {
      draw.fill(trackX, trackY, trackX + TRACK_W, trackY + TRACK_H, Chrome.fade(lineColour, on));
    }
    Chrome.outline(draw, trackX, trackY, TRACK_W, TRACK_H, Motion.mix(theme.dim(), lineColour, Math.max(on, lift)));
    int knobSize = TRACK_H - 2;
    int knobX = trackX + 1 + Math.round((TRACK_W - knobSize - 2) * on);
    int knobColour = Motion.mix(enabled ? theme.sub() : theme.dim(), Tokens.INK, on);
    draw.fill(knobX, trackY + 1, knobX + knobSize, trackY + 1 + knobSize, knobColour);
    if (showsFocus()) {
      Chrome.focusRing(draw, trackX, trackY, TRACK_W, TRACK_H, theme);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (enabled && pressedInside(event)) {
      return activate();
    }
    return false;
  }
}
