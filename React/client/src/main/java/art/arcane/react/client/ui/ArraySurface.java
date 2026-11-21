package art.arcane.react.client.ui;

/** A surface that is only an array; what tests and offscreen shots draw into. */
public final class ArraySurface implements UiSurface {
  private final int width;
  private final int height;
  private final int[] pixels;
  private int uploads;

  public ArraySurface(int width, int height) {
    if (width < 1 || height < 1) {
      throw new IllegalArgumentException("surface " + width + "x" + height);
    }
    this.width = width;
    this.height = height;
    this.pixels = new int[width * height];
  }

  @Override
  public int[] pixels() {
    return pixels;
  }

  @Override
  public int pixelWidth() {
    return width;
  }

  @Override
  public int pixelHeight() {
    return height;
  }

  @Override
  public void markDirty() {
    uploads++;
  }

  /** How many times {@link #markDirty()} was called. */
  public int uploads() {
    return uploads;
  }

  @Override
  public void close() {
  }
}
