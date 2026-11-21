package art.arcane.react.client.ui;

import art.arcane.react.client.ReactClient;

/**
 * One reusable surface sized to a component in physical pixels. All slots together stay under
 * {@link UiSurfaces#MAX_BYTES}; a slot that would pass it stays empty and its component draws nothing.
 */
public final class SurfaceSlot {
  private static long usedBytes;
  private UiSurface surface;

  /** Makes the surface {@code pixelW x pixelH}; true when it was (re)created and must be rasterized. */
  public boolean ensure(int pixelW, int pixelH) {
    if (pixelW < 1 || pixelH < 1) {
      close();
      return false;
    }
    if (surface != null && surface.pixelWidth() == pixelW && surface.pixelHeight() == pixelH) {
      return false;
    }
    close();
    long bytes = 4L * pixelW * pixelH;
    synchronized (SurfaceSlot.class) {
      if (usedBytes + bytes > UiSurfaces.MAX_BYTES) {
        return false;
      }
      usedBytes += bytes;
    }
    surface = ReactClient.surfaces().create(pixelW, pixelH);
    return true;
  }

  /** The surface, or null when none could be made. */
  public UiSurface surface() {
    return surface;
  }

  public void close() {
    if (surface == null) {
      return;
    }
    synchronized (SurfaceSlot.class) {
      usedBytes -= 4L * surface.pixelWidth() * surface.pixelHeight();
    }
    surface.close();
    surface = null;
  }

  /** Bytes held by every open slot. */
  public static synchronized long usedBytes() {
    return usedBytes;
  }
}
