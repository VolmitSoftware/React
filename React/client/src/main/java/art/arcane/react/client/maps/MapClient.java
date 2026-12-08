package art.arcane.react.client.maps;

import art.arcane.react.client.ClientPlatform;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.UiSurfaces;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Tracks open map views and feeds them {@code MapFrame}s. Views opened while no session offers maps wait and open
 * when one does; after a server switch every open view opens again on the new server. Used on the client thread.
 */
public final class MapClient {
  public static final int MAX_GRID = FrameLimits.MAX_MAP_GRID;
  public static final int MAX_HANDLES = FrameLimits.MAX_MAP_HANDLES;
  private static final MapClient DEFAULT = new MapClient(ReactClient::send, ReactClient::surfaces);

  private final Predicate<ClientFrame> sender;
  private final Supplier<UiSurfaces> surfaces;
  private final Map<Integer, MapView> views = new LinkedHashMap<>();
  private final List<Consumer<String>> warnings = new ArrayList<>();
  private List<MapEntry> listing = Collections.emptyList();
  private int listingRevision;
  private int sessionRevision;
  private boolean ready;
  private int nextHandle = 1;

  /** {@code sender} delivers a frame to the server, false when no channel is open. */
  public MapClient(Predicate<ClientFrame> sender, Supplier<UiSurfaces> surfaces) {
    this.sender = sender;
    this.surfaces = surfaces;
  }

  /** The client that the session's frames feed. */
  public static MapClient get() {
    return DEFAULT;
  }

  /** Registers frame listeners; called once from {@code ReactClient.init}. */
  public static void install() {
    ReactClient.listen(ServerFrame.MapListing.class, DEFAULT::accept);
    ReactClient.listen(ServerFrame.MapFrame.class, DEFAULT::accept);
    ReactClient.listen(ServerFrame.MapData.class, DEFAULT::accept);
    ReactClient.listen(ServerFrame.MapClosed.class, DEFAULT::accept);
    ReactClient.onSession((ClientSession session) -> DEFAULT.session(session.has(ClientCapabilities.MAPS)));
    DEFAULT.onWarning((String message) -> {
      ClientPlatform platform = ReactClient.platform();
      if (platform != null) {
        platform.warn(message);
      }
    });
  }

  /**
   * Asks the server for {@code gridW * gridH} map items of {@code rendererId}, into the main hand or every copy into the
   * inventory; false when no channel is open.
   */
  public boolean create(String rendererId, int gridW, int gridH, boolean inventory) {
    int w = Math.max(1, Math.min(MAX_GRID, gridW));
    int h = Math.max(1, Math.min(MAX_GRID, gridH));
    return ready && sender.test(new ClientFrame.MapCreate(rendererId, w, h, inventory));
  }

  public static MapView open(String rendererId, int gridW, int gridH) {
    return DEFAULT.openView(rendererId, gridW, gridH);
  }

  public MapView openView(String rendererId, int gridW, int gridH) {
    int handle = nextHandle;
    nextHandle = nextHandle == Integer.MAX_VALUE ? 1 : nextHandle + 1;
    MapView view = new MapView(this, handle, rendererId, clamp(gridW), clamp(gridH));
    views.put(handle, view);
    if (ready) {
      sendOpen(view);
    }
    return view;
  }

  /** Asks the server for its renderers; {@link #listingRevision()} moves when they arrive. */
  public void requestListing() {
    if (ready) {
      sender.test(new ClientFrame.MapList());
    }
  }

  public List<MapEntry> listing() {
    return listing;
  }

  public int listingRevision() {
    return listingRevision;
  }

  public int sessionRevision() {
    return sessionRevision;
  }

  public boolean ready() {
    return ready;
  }

  /** Views open now, across every consumer. */
  public int openCount() {
    return views.size();
  }

  /** Receives the reason whenever a frame cannot be applied. */
  public void onWarning(Consumer<String> listener) {
    warnings.add(listener);
  }

  public void accept(ServerFrame frame) {
    if (!ready) {
      return;
    }
    if (frame instanceof ServerFrame.MapListing) {
      listing = MapEntry.parse(((ServerFrame.MapListing) frame).json());
      listingRevision++;
    } else if (frame instanceof ServerFrame.MapFrame) {
      ServerFrame.MapFrame map = (ServerFrame.MapFrame) frame;
      MapView view = views.get(map.handle());
      if (view == null) {
        return;
      }
      try {
        view.apply(map, surfaces.get(), Motion.now());
      } catch (ClientProtocolException exception) {
        for (Consumer<String> warning : warnings) {
          warning.accept("Dropped a map frame: " + exception.getMessage());
        }
      }
    } else if (frame instanceof ServerFrame.MapData data) {
      MapView view = views.get(data.handle());
      if (view != null) {
        view.apply(data, surfaces, Motion.now());
      }
    } else if (frame instanceof ServerFrame.MapClosed) {
      ServerFrame.MapClosed closed = (ServerFrame.MapClosed) frame;
      MapView view = views.remove(closed.handle());
      if (view != null) {
        view.closedByServer(closed.reason());
      }
    }
  }

  /** The session changed; {@code mapsReady} is whether it now offers maps. */
  public void session(boolean mapsReady) {
    if (mapsReady == ready) {
      return;
    }
    ready = mapsReady;
    sessionRevision++;
    if (!mapsReady) {
      listing = Collections.emptyList();
      listingRevision++;
      views.values().forEach(MapView::reset);
      return;
    }
    for (MapView view : views.values()) {
      sendOpen(view);
    }
  }

  void closed(MapView view) {
    if (views.remove(view.handle()) == view && ready) {
      sender.test(new ClientFrame.MapClose(view.handle()));
    }
  }

  private void sendOpen(MapView view) {
    sender.test(new ClientFrame.MapOpen(view.handle(), view.rendererId(), view.gridW(), view.gridH()));
  }

  private static int clamp(int tiles) {
    return Math.max(1, Math.min(MAX_GRID, tiles));
  }
}
