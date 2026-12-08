package art.arcane.react.client.maps;

import art.arcane.react.client.hud.MapProjectionChart;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.ui.UiSurface;
import art.arcane.react.client.ui.UiSurfaces;

import java.util.function.Supplier;

/**
 * A live view of one server map renderer, streamed as {@code MapFrame}s into a surface {@code gridW * 128} by
 * {@code gridH * 128} pixels. Used on the client thread.
 */
public final class MapView {
  private final MapClient owner;
  private final int handle;
  private final String rendererId;
  private final int gridW;
  private final int gridH;
  private UiSurface surface;
  private MapProjectionChart chart;
  private boolean closed;
  private String closedReason = "";
  private int frames;
  private long frameAtMs = Long.MIN_VALUE;

  public MapView(int handle, String rendererId, int gridW, int gridH) {
    this(null, handle, rendererId, gridW, gridH);
  }

  MapView(MapClient owner, int handle, String rendererId, int gridW, int gridH) {
    this.owner = owner;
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

  public int pixelWidth() {
    return gridW * FrameLimits.MAP_TILE_PIXELS;
  }

  public int pixelHeight() {
    return gridH * FrameLimits.MAP_TILE_PIXELS;
  }

  /** The rendered pixels, or null until the first frame arrives. */
  public UiSurface surface() {
    return surface;
  }

  public MapProjectionChart chart() {
    return chart;
  }

  public boolean closed() {
    return closed;
  }

  /** Why the server closed the view, or empty while open or when the player closed it. */
  public String closedReason() {
    return closedReason;
  }

  /** Frames received so far; changes whenever the surface does. */
  public int frames() {
    return frames;
  }

  public long frameAtMs() {
    return frameAtMs;
  }

  public void close() {
    if (!closed) {
      release();
      if (owner != null) {
        owner.closed(this);
      }
    }
  }

  void apply(ServerFrame.MapFrame frame, UiSurfaces surfaces, long nowMs) throws ClientProtocolException {
    if (closed) {
      return;
    }
    UiSurface target = surface;
    if (target == null) {
      target = surfaces.create(pixelWidth(), pixelHeight());
    }
    try {
      MapPalette.apply(frame, target.pixels(), target.pixelWidth(), target.pixelHeight());
    } catch (ClientProtocolException failure) {
      if (surface == null) {
        target.close();
      }
      throw failure;
    }
    if (chart != null) {
      chart.close();
      chart = null;
    }
    surface = target;
    target.markDirty();
    frames++;
    frameAtMs = nowMs;
  }

  void apply(ServerFrame.MapData frame, Supplier<UiSurfaces> surfaces, long nowMs) {
    if (closed) {
      return;
    }
    if (surface != null) {
      surface.close();
      surface = null;
    }
    if (chart == null) {
      chart = new MapProjectionChart(surfaces);
    }
    chart.show(frame.projection());
    frames++;
    frameAtMs = nowMs;
  }

  void reset() {
    frames = 0;
    frameAtMs = Long.MIN_VALUE;
    if (chart != null) {
      chart.close();
      chart = null;
    }
    if (surface != null) {
      surface.close();
      surface = null;
    }
  }

  void closedByServer(String reason) {
    closedReason = reason;
    release();
  }

  private void release() {
    closed = true;
    reset();
  }
}
