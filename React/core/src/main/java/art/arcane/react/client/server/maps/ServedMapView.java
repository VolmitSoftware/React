package art.arcane.react.client.server.maps;

import art.arcane.react.api.rendering.MapRendererRegistry;
import art.arcane.react.client.protocol.ServerFrame;

interface ServedMapView {
  ServerFrame update(MapRendererRegistry registry, long intervalMs, int tileBudget, long nowMs);

  void close();
}
