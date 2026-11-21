package art.arcane.react.client.hud;

/** A reusable width and height in GUI units. */
public final class Size {
  public int width;
  public int height;

  public Size set(int newWidth, int newHeight) {
    width = newWidth;
    height = newHeight;
    return this;
  }
}
