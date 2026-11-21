package art.arcane.react.client.server.maps;

import art.arcane.react.api.rendering.MapHubModel;
import art.arcane.react.api.rendering.MapRendererRegistry;
import art.arcane.react.api.rendering.MapRuntime;
import art.arcane.react.api.rendering.ReactRenderer;
import art.arcane.react.api.rendering.SamplerRenderer;
import art.arcane.react.api.sampler.Sampler;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.localization.ReactLanguage;
import art.arcane.react.localization.catalog.GuiMessages;
import art.arcane.volmlib.util.localization.MessageArgument;

import java.util.UUID;

/**
 * The client Maps tab's {@code MapCreate}: the same map items the hub's select and add clicks give. Runs on the
 * player's owner thread.
 */
public final class MapCreation {
  private static final MapHubModel MODEL = new MapHubModel((ReactRenderer renderer) -> {
    Sampler sampler = SamplerRenderer.samplerOf(renderer);
    return sampler == null ? null : sampler.getName();
  });

  private MapCreation() {
  }

  /** How many map items a create of {@code gridW} by {@code gridH} gives, capped at {@code maxTiles}. */
  public static int copies(int gridW, int gridH, int maxTiles) {
    return Math.max(1, Math.min(Math.max(1, maxTiles), Math.max(1, gridW) * Math.max(1, gridH)));
  }

  /**
   * Gives {@code player} the renderer's map items; {@code handle} is the platform player messages go to. False when
   * the runtime or the renderer is missing.
   */
  public static boolean create(UUID playerId, Object handle, ClientFrame.MapCreate create) {
    MapRuntime<?> runtime = MapRuntime.current();
    if (runtime == null || !runtime.isActive()) {
      ReactLanguage.send(handle, GuiMessages.MAP_CONTROLLER_UNAVAILABLE);
      return false;
    }
    ReactRenderer renderer = runtime.registry().resolve(create.rendererId());
    if (renderer == null || MapRendererRegistry.isUnknown(renderer.getId())) {
      ReactLanguage.send(handle, GuiMessages.MAP_NONE_AVAILABLE);
      return false;
    }
    int copies = copies(create.gridW(), create.gridH(), runtime.config().getMegamapMaxTiles());
    int start = 0;
    if (!create.inventory()) {
      runtime.giveMap(playerId, renderer);
      start = 1;
    }
    for (int index = start; index < copies; index++) {
      runtime.giveMapToInventory(playerId, renderer);
    }
    String name = MODEL.rendererDisplayName(renderer);
    String scope = MODEL.rendererScopeTag(MapHubModel.normalizeRendererId(renderer));
    ReactLanguage.send(handle, create.inventory() ? GuiMessages.MAP_ADDED : GuiMessages.MAP_SELECTED,
        MessageArgument.untrusted("renderer", copies > 1 ? name + " ×" + copies : name),
        MessageArgument.untrusted("scope", scope));
    return true;
  }
}
