package art.arcane.react.api.rendering;

import art.arcane.react.client.protocol.MapProjection;
import art.arcane.react.platform.MapRenderTarget;

/** Exposes chart data for native client views alongside the renderer's regular map output. */
public interface ProjectedMapRenderer extends ReactRenderer {
  MapProjection projection(MapRenderTarget target, int historyPoints);
}
