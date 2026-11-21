package art.arcane.react.client.maps;

import art.arcane.react.client.ui.UiSurface;

/** A live view of one server map renderer, streamed as {@code MapFrame}s into a surface. */
public final class MapView {
  private final int handle;
  private final String rendererId;
  private final int gridW;
  private final int gridH;
  private volatile UiSurface surface;
  private volatile boolean closed;

  public MapView(int handle, String rendererId, int gridW, int gridH) {
    this.handle = handle;
    this.rendererId = rendererId;
    this.gridW = gridW;
    this.gridH = gridH;
  }

  /** Opens {@code rendererId} {@code gridW} by {@code gridH} tiles of 128 pixels. */
  public static MapView open(String rendererId, int gridW, int gridH) {
    return MapClient.open(rendererId, gridW, gridH);
  }

  public int handle() {
    return handle;
  }

  public String rendererId() {
    return rendererId;
  }

  public int gridW() {
    return gridW;
  }

  public int gridH() {
    return gridH;
  }

  /** The rendered pixels, or null until the first frame arrives. */
  public UiSurface surface() {
    return surface;
  }

  public boolean closed() {
    return closed;
  }

  public void close() {
    if (!closed) {
      closed = true;
      MapClient.close(this);
    }
  }
}
