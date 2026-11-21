package art.arcane.react.client.ui;

/** An ARGB pixel buffer drawn with {@link UiDraw#blit}. Rasterize into {@link #pixels()}, then {@link #markDirty()}. */
public interface UiSurface {
  /** Row-major ARGB, {@code pixelWidth() * pixelHeight()} entries. */
  int[] pixels();

  int pixelWidth();

  int pixelHeight();

  /** Uploads the pixels before the next draw. */
  void markDirty();

  void close();
}
