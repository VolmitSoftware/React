package art.arcane.react.client.hud;

/** A reusable rectangle in GUI units. */
public final class HudRect {
  public int x;
  public int y;
  public int w;
  public int h;

  public HudRect set(int newX, int newY, int newW, int newH) {
    x = newX;
    y = newY;
    w = newW;
    h = newH;
    return this;
  }

  public HudRect set(HudRect other) {
    return set(other.x, other.y, other.w, other.h);
  }

  public int right() {
    return x + w;
  }

  public int bottom() {
    return y + h;
  }

  public boolean contains(double px, double py) {
    return px >= x && py >= y && px < x + w && py < y + h;
  }
}
