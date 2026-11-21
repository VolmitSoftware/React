package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

/**
 * A clipped, scrolling viewport. Draw content between {@link #begin(UiDraw)} and {@link #end(UiDraw)} at offsets from
 * the viewport's top-left; {@link #render} draws the scrollbar. The wheel and keys move a target that the view eases
 * toward with a {@value #EASE_MS} ms time constant; dragging the thumb moves it directly.
 */
public final class ScrollArea extends Component {
  public static final int BAR_W = 2;
  public static final int WHEEL_STEP = 3 * Tokens.ROW;
  public static final double EASE_MS = 50.0;
  private static final int MIN_THUMB = 8;
  private final Fade hover = new Fade(Tokens.HOVER_MS);
  private int contentHeight;
  private double offset;
  private double target;
  private long steppedAtMs = Long.MIN_VALUE;
  private boolean dragging;
  private double grab;

  public void contentHeight(int height) {
    contentHeight = Math.max(0, height);
    target = clamp(target);
    offset = clamp(offset);
  }

  public int contentHeight() {
    return contentHeight;
  }

  public int maxOffset() {
    return Math.max(0, contentHeight - h);
  }

  public int offset() {
    return (int) Math.round(offset);
  }

  /** Where the view is heading. */
  public int target() {
    return (int) Math.round(target);
  }

  /** Jumps straight to {@code value}. */
  public void scrollTo(int value) {
    target = clamp(value);
    offset = target;
  }

  /** Eases by {@code delta} units. */
  public void scrollBy(double delta) {
    target = clamp(target + delta);
  }

  /** Eases the least distance that shows the content rows {@code top..bottom}. */
  public void reveal(int top, int bottom) {
    if (top < target) {
      target = clamp(top);
    } else if (bottom > target + h) {
      target = clamp(Math.min(top, bottom - h));
    }
  }

  /** Width left for content beside the scrollbar. */
  public int contentWidth() {
    return maxOffset() > 0 ? w - BAR_W - 2 : w;
  }

  /** Advances the easing to {@code nowMs}. */
  public void step(long nowMs) {
    if (steppedAtMs == Long.MIN_VALUE || Motion.reduced() || dragging) {
      offset = target;
    } else {
      double dt = Math.max(0L, nowMs - steppedAtMs);
      offset += (target - offset) * (1.0 - Math.exp(-dt / EASE_MS));
      if (Math.abs(target - offset) < 0.25) {
        offset = target;
      }
    }
    steppedAtMs = nowMs;
  }

  public void begin(UiDraw draw) {
    step(Motion.now());
    draw.pushScissor(x, y, x + w, y + h);
    draw.pushPose();
    draw.translate(x, (float) (y - offset));
  }

  public void end(UiDraw draw) {
    draw.popPose();
    draw.popScissor();
  }

  /** True when content row {@code top..bottom} intersects the view, so callers can skip hidden rows. */
  public boolean visible(int top, int bottom) {
    return bottom > offset && top < offset + h;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    int max = maxOffset();
    if (max <= 0) {
      return;
    }
    Theme theme = context.theme();
    int rail = x + w - BAR_W;
    boolean over = context.mouseX() >= rail - 2 && hovered(context);
    float lift = hover.update(context.nowMs(), dragging || over);
    draw.fill(rail, y, rail + BAR_W, y + h, theme.faint());
    int thumbH = thumbHeight();
    int thumbY = y + (int) Math.round((h - thumbH) * (offset / max));
    draw.fill(rail, thumbY, rail + BAR_W, thumbY + thumbH, Motion.mix(theme.dim(), theme.sub(), Math.max(lift, 0.35F)));
  }

  private int thumbHeight() {
    return Math.min(h, Math.max(MIN_THUMB, h * h / Math.max(1, contentHeight)));
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    int max = maxOffset();
    if (event.button() != 0) {
      return false;
    }
    if (event.action() == UiMouseEvent.Action.PRESS) {
      if (max <= 0 || !contains(event.x(), event.y()) || event.x() < x + w - BAR_W - 2) {
        return false;
      }
      int thumbH = thumbHeight();
      double thumbY = y + (h - thumbH) * (offset / max);
      if (event.y() < thumbY || event.y() >= thumbY + thumbH) {
        target = clamp(target + (event.y() < thumbY ? -h : h));
        offset = target;
        thumbY = y + (h - thumbH) * (offset / max);
      }
      grab = event.y() - thumbY;
      dragging = true;
      return true;
    }
    if (event.action() == UiMouseEvent.Action.DRAG && dragging) {
      int travel = h - thumbHeight();
      if (travel > 0) {
        target = clamp((event.y() - grab - y) / travel * max);
        offset = target;
      }
      return true;
    }
    if (event.action() == UiMouseEvent.Action.RELEASE && dragging) {
      dragging = false;
      return true;
    }
    return false;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (maxOffset() <= 0 || !contains(mouseX, mouseY)) {
      return false;
    }
    double before = target;
    scrollBy(-amount * WHEEL_STEP);
    return target != before;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (maxOffset() <= 0 || !down(event)) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.PAGE_UP:
        scrollBy(-h);
        return true;
      case UiKeys.PAGE_DOWN:
        scrollBy(h);
        return true;
      case UiKeys.HOME:
        target = 0;
        return true;
      case UiKeys.END:
        target = maxOffset();
        return true;
      default:
        return false;
    }
  }

  private double clamp(double value) {
    return Math.max(0, Math.min(maxOffset(), value));
  }
}
