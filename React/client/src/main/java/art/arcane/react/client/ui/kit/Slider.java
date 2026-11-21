package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.function.DoubleConsumer;

/** A value in {@code min..max} snapped to {@code step}; {@code step} 0 is continuous. */
public final class Slider extends Component {
  public static final int THUMB_W = 4;
  public static final int THUMB_H = 10;
  /** Arrow keys move one step, or this fraction of the range when continuous; Page keys move ten times as far. */
  public static final double KEY_FRACTION = 0.01;
  private final double min;
  private final double max;
  private final double step;
  private final DoubleConsumer onChange;
  private final Fade hover = new Fade(Tokens.HOVER_MS);
  private double value;
  private boolean enabled = true;
  private boolean dragging;

  public Slider(double min, double max, double step, double value, DoubleConsumer onChange) {
    this.min = min;
    this.max = max;
    this.step = step;
    this.value = snap(value, min, max, step);
    this.onChange = onChange;
  }

  public double value() {
    return value;
  }

  public void value(double next) {
    value = Math.max(min, Math.min(max, next));
  }

  public void enabled(boolean next) {
    enabled = next;
    if (!next) {
      dragging = false;
    }
  }

  public boolean dragging() {
    return dragging;
  }

  /** {@code value} clamped to the range and rounded to the nearest step from {@code min}. */
  public static double snap(double value, double min, double max, double step) {
    double clamped = Math.max(min, Math.min(max, value));
    if (step <= 0.0) {
      return clamped;
    }
    double snapped = min + Math.round((clamped - min) / step) * step;
    return Math.max(min, Math.min(max, snapped));
  }

  /** The value under GUI column {@code px} for a track from {@code left} that is {@code width} wide. */
  public static double valueAt(double px, int left, int width, double min, double max, double step) {
    double travel = Math.max(1, width - THUMB_W);
    double t = (px - left - THUMB_W / 2.0) / travel;
    return snap(min + Math.max(0.0, Math.min(1.0, t)) * (max - min), min, max, step);
  }

  /** The fraction 0..1 of the range that {@code value} sits at. */
  public double fraction() {
    return max <= min ? 0.0 : (value - min) / (max - min);
  }

  @Override
  public boolean focusable() {
    return enabled;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    float lift = hover.update(context.nowMs(), enabled && (dragging || hovered(context) || showsFocus()));
    int travel = Math.max(0, w - THUMB_W);
    int thumbX = x + (int) Math.round(fraction() * travel);
    int railY = y + h / 2 - 1;
    int lineColour = enabled ? theme.line() : theme.dim();
    draw.fill(x, railY, x + w, railY + 2, theme.faint());
    draw.fill(x, railY, thumbX + THUMB_W / 2, railY + 2, enabled ? Motion.mix(theme.sub(), theme.line(), lift) : theme.dim());
    int thumbY = y + (h - THUMB_H) / 2;
    draw.fill(thumbX, thumbY, thumbX + THUMB_W, thumbY + THUMB_H, Motion.mix(lineColour, theme.text(), lift * 0.5F));
    if (showsFocus()) {
      Chrome.focusRing(draw, thumbX, thumbY, THUMB_W, THUMB_H, theme);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!enabled || event.button() != 0) {
      return false;
    }
    switch (event.action()) {
      case PRESS:
        if (!contains(event.x(), event.y())) {
          return false;
        }
        dragging = true;
        set(valueAt(event.x(), x, w, min, max, step));
        return true;
      case DRAG:
        if (!dragging) {
          return false;
        }
        set(valueAt(event.x(), x, w, min, max, step));
        return true;
      case RELEASE:
        boolean was = dragging;
        dragging = false;
        return was;
      default:
        return false;
    }
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (!enabled || !contains(mouseX, mouseY)) {
      return false;
    }
    nudge(amount > 0 ? 1 : -1);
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
        nudge(-1);
        return true;
      case UiKeys.RIGHT:
      case UiKeys.UP:
        nudge(1);
        return true;
      case UiKeys.PAGE_DOWN:
        nudge(-10);
        return true;
      case UiKeys.PAGE_UP:
        nudge(10);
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

  /** Moves by {@code steps} steps, or by {@link #KEY_FRACTION} of the range per step when continuous. */
  public void nudge(int steps) {
    double unit = step > 0.0 ? step : (max - min) * KEY_FRACTION;
    set(value + unit * steps);
  }

  private void set(double next) {
    double snapped = snap(next, min, max, step);
    if (snapped != value) {
      value = snapped;
      onChange.accept(snapped);
    }
  }
}
