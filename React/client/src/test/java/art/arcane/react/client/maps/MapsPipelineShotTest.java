package art.arcane.react.client.maps;

import art.arcane.react.api.rendering.MapRuntime;
import art.arcane.react.api.rendering.MapSettings;
import art.arcane.react.api.rendering.ProjectedMapRenderer;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.FrameCodec;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.MapPickRequest;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.screen.maps.MapsPlace;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.TextFit;
import art.arcane.react.client.server.maps.ClientMapService;
import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiSurface;
import art.arcane.react.client.ui.UiSurfaces;
import art.arcane.react.platform.MapHost;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Every renderer of the headless catalog, drawn by the real server renderers into virtual targets, streamed through
 * the wire codec into client views and shown in the Maps tab, written as PNGs under {@code shots/maps}.
 */
class MapsPipelineShotTest {
  private static final UUID PLAYER = HeadlessCatalog.VIEWER;

  private final List<Runnable> scheduled = new ArrayList<>();
  private final AtomicLong clock = new AtomicLong(1_000_000L);
  private MapRuntime<Object> runtime;
  private ClientMapService service;
  private MapClient client;
  private long bytesSent;
  private boolean projections;

  @BeforeEach
  void setUp() {
    runtime = new MapRuntime<Object>(inertHost(), new MapSettings(), HeadlessCatalog.registry());
    runtime.start();
    service = new ClientMapService(() -> runtime, scheduled::add, clock::get, () -> FrameLimits.MAP_BYTES_PER_SECOND);
    client = new MapClient(this::toServer, () -> UiSurfaces.ARRAY);
    client.session(true);
    client.requestListing();
  }

  @AfterEach
  void tearDown() {
    service.stop();
    runtime.stop();
    HeadlessCatalog.unbind();
    Tokens.look(ClientLook.DEFAULT);
    Motion.clock(System::currentTimeMillis);
  }

  @Test
  void everyRendererStreamsLiveIntoAClientView() {
    List<MapEntry> listing = client.listing();
    Assertions.assertEquals(HeadlessCatalog.registry().renderers().size() - 1, listing.size(), "all but unknown");
    List<String> blank = new ArrayList<>();
    for (MapEntry entry : listing) {
      MapView view = client.openView(entry.id(), entry.gridW(), entry.gridH());
      for (int attempt = 0; attempt < 8 && view.frames() == 0; attempt++) {
        tick(1_000L);
      }
      UiSurface surface = view.surface();
      Assertions.assertNotNull(surface, entry.id() + " sent no frame");
      Assertions.assertEquals(entry.gridW() * FrameLimits.MAP_TILE_PIXELS, surface.pixelWidth());
      if (uniform(surface.pixels())) {
        blank.add(entry.id());
      }
      Shots.png((UiDraw draw) -> draw.blit(surface, 0, 0, surface.pixelWidth(), surface.pixelHeight(), 1.0F),
          surface.pixelWidth(), surface.pixelHeight(), 2.0, shot("renderers/" + entry.id() + ".png"));
      view.close();
    }
    Assertions.assertTrue(blank.isEmpty(), "blank: " + blank);
    Assertions.assertEquals(0, client.openCount());
  }

  @Test
  void projectedRenderersReachTheClientAsDataAndRenderInTheMapsPlace() {
    projections = true;
    for (MapEntry entry : client.listing()) {
      if (!(runtime.registry().resolve(entry.id()) instanceof ProjectedMapRenderer)) {
        continue;
      }
      MapView view = client.openView(entry.id(), entry.gridW(), entry.gridH());
      tick(1_000L);
      Assertions.assertNotNull(view.chart(), entry.id());
      Assertions.assertNull(view.surface(), entry.id());
      view.close();
    }
    MapView heatmap = client.openView("entity-pressure-heatmap", 1, 1);
    tick(1_000L);
    Assertions.assertNotNull(heatmap.surface());
    heatmap.close();
    English.install();
    Tokens.look(new ClientLook(Theme.CYAN, Style.WIRE));
    shot("projection-gallery", "maps", new int[] {640, 360}, true);
    shot("projection-trend", "maps?renderer=tick-time", new int[] {640, 360}, true);
    shot("projection-metrics", "maps?renderer=react-metrics", new int[] {640, 360}, true);
    shot("projection-share-small", "maps?renderer=event-mod-pie-map", new int[] {320, 180}, true);
    Assertions.assertEquals(0, client.openCount());
  }

  @Test
  void aWallStaysWithinTheByteBudget() {
    MapView view = client.openView("chunk-sampler-map", 4, 4);
    long started = clock.get();
    for (int tick = 0; tick < 200; tick++) {
      tick(50L);
    }
    double seconds = (clock.get() - started) / 1000.0;
    Assertions.assertTrue(view.frames() > 0);
    Assertions.assertTrue(bytesSent / seconds <= FrameLimits.MAP_BYTES_PER_SECOND * 1.25,
        "sent " + bytesSent + " bytes in " + seconds + " s");
    Assertions.assertEquals(512, view.surface().pixelWidth());
  }

  @Test
  void mapsPlaceInEveryStyle() {
    English.install();
    for (Style style : Style.values()) {
      for (Theme theme : new Theme[] {Theme.MONO, Theme.CYAN}) {
        Tokens.look(new ClientLook(theme, style));
        String suffix = style.id() + "-" + theme.id();
        String gallery = "maps/" + MapsPlace.slug(client.listing().get(0).category());
        for (int[] size : new int[][] {{640, 360}, {320, 180}}) {
          String tag = suffix + (size[0] == 640 ? "" : "-small");
          shot("gallery-" + tag, gallery, size, true);
          shot("all-" + tag, "maps", size, true);
          shot("large-" + tag, "maps?renderer=react-metrics", size, true);
          shot("wall-" + tag, "maps?renderer=entity-pressure-heatmap", size, true);
        }
        shot("loading-" + suffix, "maps", new int[] {640, 360}, false);
        park(new MapPickRequest("tick-time", 1, 1, (MapPick pick) -> {
        }, () -> {
        }));
        shot("pick-" + suffix, "maps?pick=1", new int[] {640, 360}, true);
        Assertions.assertEquals(0, client.openCount(), "the place closes what it opened");
      }
    }
  }

  private void shot(String name, String route, int[] size, boolean settle) {
    MapsPlace shown = new MapsPlace(settle ? client : waiting(), () -> UiSurfaces.ARRAY);
    shown.opened();
    shown.navigate(Route.parse(route));
    if (settle) {
      SoftwareDraw draw = new SoftwareDraw(size[0], size[1], 2.0);
      try {
        for (int round = 0; round < 60; round++) {
          paint(draw, shown, size[0], size[1]);
          tick(1_000L);
        }
      } finally {
        draw.dispose();
      }
    }
    Shots.png((UiDraw draw) -> paint(draw, shown, size[0], size[1]), size[0], size[1], size[0] == 640 ? 2.0 : 4.0,
        shot("place/" + name + ".png"));
    shown.closed();
    shown.dispose();
  }

  private static MapClient waiting() {
    MapClient waiting = new MapClient((ClientFrame frame) -> true, () -> UiSurfaces.ARRAY);
    waiting.session(true);
    return waiting;
  }

  private void paint(UiDraw draw, MapsPlace place, int width, int height) {
    RenderContext context = new RenderContext().set(-1, -1, clock.get());
    int frameW = Math.min(width - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_W);
    int frameH = Math.min(height - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_H);
    int frameX = (width - frameW) / 2;
    int frameY = (height - frameH) / 2;
    context.skin().frame(draw, frameX, frameY, frameW, frameH, context.theme(), FrameRole.CONSOLE, 1.0F, 0);
    draw.text("REACT   HEALTH   LOAD   MAPS   CONTROLS", frameX + Tokens.PAD, frameY + 6, context.theme().sub(),
        UiFont.BODY);
    int contextY = frameY + Tokens.TOPBAR;
    StringBuilder crumbs = new StringBuilder("MAPS");
    for (Crumb crumb : place.crumbs()) {
      crumbs.append(" > ").append(crumb.label());
    }
    int toolsX = frameX + frameW - Tokens.PAD - frameW / 2;
    draw.text(TextFit.cut(draw, crumbs.toString(), toolsX - frameX - 2 * Tokens.PAD, UiFont.BODY, false),
        frameX + Tokens.PAD, contextY + 4, context.theme().text(), UiFont.BODY);
    int contentY = contextY + Tokens.CONTEXT;
    int contentH = frameH - Tokens.TOPBAR - Tokens.CONTEXT - Tokens.STATUS;
    context.skin().divider(draw, frameX, contentY, frameX + frameW, contentY, context.theme());
    context.skin().divider(draw, frameX, contentY + contentH, frameX + frameW, contentY + contentH, context.theme());
    Columns columns = new Columns();
    columns.bounds(frameX + Tokens.PAD, contentY + Tokens.GRID, frameW - 2 * Tokens.PAD,
        Math.max(0, contentH - 2 * Tokens.GRID), frameW);
    place.layout(columns, toolsX, contextY, frameW / 2, Tokens.CONTEXT);
    place.render(draw, context);
  }

  private static void park(MapPickRequest request) {
    try {
      java.lang.reflect.Method method = MapPickRequest.class.getDeclaredMethod("pending", MapPickRequest.class);
      method.setAccessible(true);
      method.invoke(null, request);
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
  }

  private void tick(long advanceMs) {
    clock.addAndGet(advanceMs);
    Motion.clock(clock::get);
    List<Runnable> due = new ArrayList<>(scheduled);
    scheduled.clear();
    for (Runnable task : due) {
      task.run();
    }
  }

  private boolean toServer(ClientFrame frame) {
    try {
      ClientFrame decoded = FrameCodec.decodeClient(FrameCodec.encode(frame));
      service.received(PLAYER, decoded, projections, this::toClient);
      return true;
    } catch (ClientProtocolException exception) {
      throw new AssertionError(exception);
    }
  }

  private boolean toClient(ServerFrame frame) {
    try {
      byte[] wire = FrameCodec.encode(frame);
      bytesSent += wire.length;
      client.accept(FrameCodec.decodeServer(wire));
      return true;
    } catch (ClientProtocolException exception) {
      throw new AssertionError(exception);
    }
  }

  private static Path shot(String name) {
    return Shots.directory().resolve("maps").resolve(name);
  }

  private static boolean uniform(int[] pixels) {
    for (int pixel : pixels) {
      if (pixel != pixels[0]) {
        return false;
      }
    }
    return true;
  }

  @SuppressWarnings("unchecked")
  private static MapHost<Object> inertHost() {
    return (MapHost<Object>) Proxy.newProxyInstance(MapHost.class.getClassLoader(), new Class<?>[] {MapHost.class},
        (Object proxy, java.lang.reflect.Method method, Object[] args) -> {
          Class<?> type = method.getReturnType();
          if (type == boolean.class) {
            return false;
          }
          if (type == int.class) {
            return -1;
          }
          if (type == long.class) {
            return 0L;
          }
          if (type == double.class) {
            return 0.0;
          }
          if (List.class.isAssignableFrom(type)) {
            return List.of();
          }
          return null;
        });
  }
}
