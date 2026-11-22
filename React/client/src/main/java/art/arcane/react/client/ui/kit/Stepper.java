package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FieldState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.function.LongConsumer;

/** An integer with minus and plus controls at its ends. */
public final class Stepper extends Component {
  private static final int GLYPH = 8;
  private final long min;
  private final long max;
  private final long step;
  private final LongConsumer onChange;
  private final Fade minusHover = new Fade(Tokens.HOVER_MS);
  private final Fade plusHover = new Fade(Tokens.HOVER_MS);
  private long value;
  private String display;
  private boolean enabled = true;

  public Stepper(long min, long max, long step, long value, LongConsumer onChange) {
    this.min = min;
    this.max = max;
    this.step = step;
    this.value = Math.max(min, Math.min(max, value));
    this.display = Long.toString(this.value);
    this.onChange = onChange;
  }

  public long value() {
    return value;
  }

  public void value(long next) {
    long clamped = Math.max(min, Math.min(max, next));
    if (clamped != value || display == null) {
      value = clamped;
      display = Long.toString(clamped);
    }
  }

  public void enabled(boolean next) {
    enabled = next;
  }

  @Override
  public boolean focusable() {
    return enabled;
  }

  private int button() {
    return h;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    int size = button();
    boolean overMinus = enabled && value > min && context.mouseX() >= x && context.mouseX() < x + size && hovered(context);
    boolean overPlus = enabled && value < max && context.mouseX() >= x + w - size && hovered(context);
    float minus = minusHover.update(context.nowMs(), overMinus);
    float plus = plusHover.update(context.nowMs(), overPlus);
    if (enabled) {
      context.skin().field(draw, x, y, w, h, theme, Math.max(minus, plus), FieldState.REST);
    } else {
      context.skin().row(draw, x, y, w, h, theme, 0.0F, 0.0F, RowState.DISABLED);
    }
    side(draw, theme, x, size, Glyph.MINUS, minus, enabled && value > min);
    side(draw, theme, x + w - size, size, Glyph.PLUS, plus, enabled && value < max);
    draw.hairlineV(x + size, y, y + h, theme.faint());
    draw.hairlineV(x + w - size, y, y + h, theme.faint());
    int width = draw.textWidth(display, UiFont.BODY, true);
    int ink = enabled ? theme.text() : theme.sub();
    draw.text(display, x + (w - width) / 2, Chrome.middle(draw, y, h, UiFont.BODY), ink, UiFont.BODY, true);
    if (showsFocus()) {
      context.skin().focus(draw, x, y, w, h, theme);
    }
  }

  private void side(UiDraw draw, Theme theme, int left, int size, Glyph glyph, float hover, boolean active) {
    if (hover > 0.0F) {
      draw.fill(left, y, left + size, y + h, Chrome.fade(theme.faint(), hover));
    }
    int ink = active ? Motion.mix(theme.sub(), theme.line(), hover) : theme.dim();
    draw.glyph(glyph, left + (size - GLYPH) / 2, y + (h - GLYPH) / 2, GLYPH, ink);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!enabled || !pressedInside(event)) {
      return false;
    }
    if (event.x() < x + button()) {
      change(-1);
    } else if (event.x() >= x + w - button()) {
      change(1);
    }
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (!enabled || !contains(mouseX, mouseY)) {
      return false;
    }
    change(amount > 0 ? 1 : -1);
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!enabled || !down(event)) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.LEFT:
      case UiKeys.DOWN:
        change(event.shift() ? -10 : -1);
        return true;
      case UiKeys.RIGHT:
      case UiKeys.UP:
        change(event.shift() ? 10 : 1);
        return true;
      case UiKeys.HOME:
        set(min);
        return true;
      case UiKeys.END:
        set(max);
        return true;
      default:
        return false;
    }
  }

  /** Moves {@code steps} steps, clamped, and reports a change. */
  public void change(long steps) {
    long target = value + steps * step;
    if (steps > 0 && target < value) {
      target = max;
    } else if (steps < 0 && target > value) {
      target = min;
    }
    set(target);
  }

  private void set(long target) {
    long before = value;
    value(target);
    if (value != before) {
      onChange.accept(value);
    }
  }
}
