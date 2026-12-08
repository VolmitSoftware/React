package art.arcane.react.client.server.maps;

import art.arcane.react.api.rendering.MapRendererRegistry;
import art.arcane.react.api.rendering.ProjectedMapRenderer;
import art.arcane.react.client.protocol.MapProjection;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.platform.MapRenderTarget;

final class ProjectedMapView implements ServedMapView {
  private static final long UPDATE_INTERVAL_MS = 500L;

  private final int handle;
  private final ProjectedMapRenderer renderer;
  private final MapRenderTarget target;
  private final int historyPoints;
  private MapProjection last;
  private long nextUpdateMs = Long.MIN_VALUE;
  private volatile boolean closed;

  ProjectedMapView(int handle, ProjectedMapRenderer renderer, MapRenderTarget target, int historyPoints) {
    this.handle = handle;
    this.renderer = renderer;
    this.target = target;
    this.historyPoints = Math.min(MapProjection.MAX_POINTS, historyPoints);
  }

  @Override
  public ServerFrame update(MapRendererRegistry registry, long intervalMs, int tileBudget, long nowMs) {
    if (closed || nowMs < nextUpdateMs) {
      return null;
    }
    nextUpdateMs = nowMs + Math.max(intervalMs, UPDATE_INTERVAL_MS);
    if (registry.resolve(renderer.getId()) != renderer) {
      return new ServerFrame.MapClosed(handle, ClientMapService.CLOSED_UNKNOWN);
    }
    MapProjection projection = renderer.projection(target, historyPoints);
    if (projection.equals(last)) {
      return null;
    }
    last = projection;
    return new ServerFrame.MapData(handle, projection);
  }

  @Override
  public void close() {
    closed = true;
  }
}
