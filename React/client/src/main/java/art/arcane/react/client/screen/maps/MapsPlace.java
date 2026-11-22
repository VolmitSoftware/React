package art.arcane.react.client.screen.maps;

import art.arcane.react.client.maps.MapPick;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.screen.LegacyPlace;
import art.arcane.react.client.screen.LegacyTabs;
import art.arcane.react.client.screen.MapPickRequest;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.Glyph;

import java.util.List;
import java.util.function.Supplier;

/**
 * MAPS. Until the place is built it hosts the Maps tab: {@code renderer=<id>} opens one large, and {@code pick=1}
 * runs the tab's picker for the waiting {@link MapPickRequest}.
 */
public final class MapsPlace extends LegacyPlace {
  private MapPickRequest picking;

  public MapsPlace() {
    this(List.of(MapsTab::new));
  }

  public MapsPlace(List<Supplier<ConsoleTab>> tabs) {
    super("maps", Glyph.MAP, tabs);
  }

  public static void install() {
  }

  @Override
  protected String tabFor(String segment) {
    return "maps";
  }

  @Override
  protected String segmentFor(String tabId) {
    return null;
  }

  @Override
  public void navigate(Route next) {
    String renderer = next.param("renderer");
    super.navigate(renderer == null ? next : next.with(LegacyTabs.ARGUMENT, renderer));
    if ("1".equals(next.param("pick")) && tabs().selected() instanceof MapsTab maps) {
      MapPickRequest request = MapPickRequest.take();
      if (request != null) {
        picking = request;
        maps.picking(request.current(), request.gridW(), request.gridH(), (MapPick pick) -> {
          picking = null;
          request.onPick().accept(pick);
        });
      }
    }
  }

  @Override
  public boolean back() {
    MapPickRequest request = picking;
    if (request == null) {
      return false;
    }
    picking = null;
    request.onCancel().run();
    return true;
  }
}
