package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;

/** A placed piece of UI. Input methods return true when they consumed the event. */
public abstract class Component {
  protected int x;
  protected int y;
  protected int w;
  protected int h;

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

  public abstract void render(UiDraw draw, RenderContext context);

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
}
