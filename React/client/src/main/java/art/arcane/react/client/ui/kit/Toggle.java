package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.function.Consumer;

/**
 * A label with a switch at the right end; the whole row is the hit area. While {@link ControlState#PENDING} the
 * switch takes no input and keeps the value it had until the server answers.
 */
public final class Toggle extends Component {
  public static final int TRACK_W = 24;
  public static final int TRACK_H = 12;
  private final String label;
  private final Consumer<Boolean> onChange;
  private final Fade hover = new Fade(Tokens.HOVER_MS);
  private final Fade knob = new Fade(Tokens.KNOB_MS);
  private final TextFit fit = new TextFit();
  private boolean value;
  private ControlState state = ControlState.NORMAL;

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

  public ControlState state() {
    return state;
  }

  public void state(ControlState next) {
    state = next;
  }

  public void enabled(boolean next) {
    state = next ? ControlState.NORMAL : ControlState.DISABLED;
  }

  @Override
  public boolean focusable() {
    return state == ControlState.NORMAL;
  }

  @Override
  public boolean activate() {
    if (state != ControlState.NORMAL) {
      return false;
    }
    value = !value;
    onChange.accept(value);
    return true;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    boolean normal = state == ControlState.NORMAL;
    float lift = hover.update(context.nowMs(), normal && hovered(context));
    float on = knob.update(context.nowMs(), value);
    int trackX = x + w - TRACK_W;
    int trackY = y + (h - TRACK_H) / 2;
    context.skin().row(draw, x, y, w, h, theme, lift, 0.0F, RowState.NORMAL);
    int ink = !normal || !value ? theme.sub() : theme.text();
    String shown = fit.fit(draw, 0, label, Math.max(0, trackX - x - 2 * Tokens.PAD), UiFont.BODY, false);
    draw.text(shown, x + Tokens.GRID, Chrome.middle(draw, y, h, UiFont.BODY), ink, UiFont.BODY);
    context.skin().toggle(draw, trackX, trackY, TRACK_W, TRACK_H, theme, on, lift, state);
    if (showsFocus()) {
      context.skin().focus(draw, x, y, w, h, theme);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (pressedInside(event)) {
      activate();
      return true;
    }
    return false;
  }
}
