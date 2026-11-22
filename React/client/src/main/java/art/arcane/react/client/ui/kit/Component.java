package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;

/**
 * A placed piece of UI. Input methods return true when they consumed the event. Focus is set by {@link FocusChain};
 * the ring shows only when focus arrived by keyboard.
 */
public abstract class Component {
  protected int x;
  protected int y;
  protected int w;
  protected int h;
  protected boolean focused;
  protected boolean focusVisible;
  private String id = "";

  /** A name that survives relayout, so focus can return to the same control after its owner rebuilds it. */
  public void id(String value) {
    id = value == null ? "" : value;
  }

  public String id() {
    return id;
  }

  public void bounds(int x, int y, int w, int h) {
    this.x = x;
    this.y = y;
    this.w = w;
    this.h = h;
  }

  public int x() {
    return x;
  }

  public int y() {
    return y;
  }

  public int w() {
    return w;
  }

  public int h() {
    return h;
  }

  public boolean contains(double px, double py) {
    return px >= x && py >= y && px < x + w && py < y + h;
  }

  /** True when the component takes keyboard focus. */
  public boolean focusable() {
    return false;
  }

  public boolean focused() {
    return focused;
  }

  /** Gives or takes focus; {@code visible} shows the focus ring. */
  public void focus(boolean value, boolean visible) {
    focused = value;
    focusVisible = value && visible;
  }

  /** True when the focus ring should be drawn. */
  public boolean showsFocus() {
    return focused && focusVisible;
  }

  /** Enter or Space on the focused component; true when it did something. */
  public boolean activate() {
    return false;
  }

  public abstract void render(UiDraw draw, RenderContext context);

  /** Releases surfaces the component holds; it re-creates them if rendered again. */
  public void close() {
  }

  public boolean mouse(UiMouseEvent event) {
    return false;
  }

  public boolean scroll(double mouseX, double mouseY, double amount) {
    return false;
  }

  public boolean key(UiKeyEvent event) {
    return false;
  }

  public boolean character(int codePoint, int modifiers) {
    return false;
  }

  /** True for a press of the left button inside the component. */
  protected boolean pressedInside(UiMouseEvent event) {
    return event.action() == UiMouseEvent.Action.PRESS && event.button() == 0 && contains(event.x(), event.y());
  }

  /** True for a key press or repeat. */
  protected static boolean down(UiKeyEvent event) {
    return event.action() != UiKeyEvent.Action.RELEASE;
  }

  protected boolean hovered(RenderContext context) {
    return contains(context.mouseX(), context.mouseY());
  }
}
