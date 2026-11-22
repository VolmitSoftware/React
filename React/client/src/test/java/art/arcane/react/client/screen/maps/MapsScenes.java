package art.arcane.react.client.screen.maps;

import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.testing.Scene;
import art.arcane.react.client.testing.SceneSet;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiSurfaces;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Component;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** MAPS laid out as the console lays it out: the gallery and the large view, wide and compact. */
public final class MapsScenes implements SceneSet {
  @Override
  public List<Scene> scenes() {
    return List.of(new Scene("maps-gallery", 640, 360, () -> place(640, 360, "maps/tick-stability")),
        new Scene("maps-large", 640, 360, () -> place(640, 360, "maps/chunks-world/entity-heat")),
        new Scene("maps-gallery-compact", 320, 180, () -> place(320, 180, "maps/tick-stability")),
        new Scene("maps-pick", 640, 360, () -> place(640, 360, "maps/tick-stability/tick-time?pick=1")));
  }

  private static List<Component> place(int width, int height, String route) {
    MapClient client = new MapClient((art.arcane.react.client.protocol.ClientFrame frame) -> true,
        () -> UiSurfaces.ARRAY);
    client.session(true);
    client.accept(new ServerFrame.MapListing(MapsPlaceTest.LISTING.getBytes(StandardCharsets.UTF_8)));
    MapsPlace place = new MapsPlace(client, () -> UiSurfaces.ARRAY);
    int frameW = Math.min(width - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_W);
    int frameH = Math.min(height - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_H);
    int contextY = Tokens.FRAME_INSET + Tokens.TOPBAR;
    int contentY = contextY + Tokens.CONTEXT;
    int contentH = frameH - Tokens.TOPBAR - Tokens.CONTEXT - Tokens.STATUS;
    Columns columns = new Columns();
    columns.bounds(Tokens.FRAME_INSET + Tokens.PAD, contentY + Tokens.GRID, frameW - 2 * Tokens.PAD,
        contentH - 2 * Tokens.GRID, frameW);
    place.layout(columns, Tokens.FRAME_INSET + frameW / 2 - Tokens.PAD, contextY, frameW / 2, Tokens.CONTEXT);
    place.navigate(Route.parse(route));
    return place.components();
  }
}
