package art.arcane.react.client.server.maps;

import art.arcane.react.api.rendering.MapHubModel;
import art.arcane.react.api.rendering.MapRendererRegistry;
import art.arcane.react.api.rendering.MegamapGrid;
import art.arcane.react.api.rendering.ReactRenderer;
import art.arcane.react.api.rendering.SamplerRenderer;
import art.arcane.react.api.sampler.Sampler;
import art.arcane.react.client.protocol.FrameLimits;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The {@code MapListing} JSON: every registered renderer in map hub order, as
 * {@code [{id,name,category,categoryOrder,gridW,gridH,maxGridW,maxGridH,interactive}]}. {@code gridW}/{@code gridH}
 * is the suggested view; adaptive renderers lay out walls up to {@code maxGridW} by {@code maxGridH}.
 */
final class MapListings {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final MapHubModel MODEL = new MapHubModel((ReactRenderer renderer) -> {
    Sampler sampler = SamplerRenderer.samplerOf(renderer);
    return sampler == null ? null : sampler.getName();
  });
  private static final int SUGGESTED_SPAN = 2;

  private MapListings() {
  }

  static byte[] json(MapRendererRegistry registry) {
    List<Map<String, Object>> entries = new ArrayList<>();
    if (registry != null) {
      for (ReactRenderer renderer : MODEL.sortedRenderers(registry.renderers().values())) {
        entries.add(entry(renderer));
      }
    }
    try {
      return JSON.writeValueAsBytes(entries);
    } catch (JsonProcessingException exception) {
      return "[]".getBytes(StandardCharsets.UTF_8);
    }
  }

  static Map<String, Object> entry(ReactRenderer renderer) {
    MegamapGrid.MegamapCapability capability = renderer.megamapCapability();
    boolean adaptive = capability.adaptive();
    int maxW = adaptive ? Math.min(FrameLimits.MAX_MAP_GRID, capability.maxGridWidth()) : 1;
    int maxH = adaptive ? Math.min(FrameLimits.MAX_MAP_GRID, capability.maxGridHeight()) : 1;
    MapHubModel.Group group = MODEL.groupOf(renderer);
    Map<String, Object> entry = new LinkedHashMap<>();
    entry.put("id", renderer.getId());
    entry.put("name", MODEL.rendererDisplayName(renderer));
    entry.put("category", group.label());
    entry.put("categoryOrder", group.order());
    entry.put("gridW", suggested(capability.minGridWidth(), maxW));
    entry.put("gridH", suggested(capability.minGridHeight(), maxH));
    entry.put("maxGridW", maxW);
    entry.put("maxGridH", maxH);
    entry.put("interactive", false);
    return entry;
  }

  private static int suggested(int min, int max) {
    return Math.max(Math.min(min, max), Math.min(SUGGESTED_SPAN, max));
  }
}
