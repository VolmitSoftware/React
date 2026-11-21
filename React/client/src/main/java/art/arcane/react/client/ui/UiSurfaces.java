package art.arcane.react.client.ui;

/** Creates surfaces: dynamic textures on the client, plain arrays in tests. */
@FunctionalInterface
public interface UiSurfaces {
  UiSurfaces ARRAY = ArraySurface::new;
  /** Total surface memory the client may hold. */
  long MAX_BYTES = 16L * 1024L * 1024L;

  UiSurface create(int pixelWidth, int pixelHeight);
}
