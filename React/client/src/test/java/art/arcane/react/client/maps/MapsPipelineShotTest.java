package art.arcane.react.client.maps;

import art.arcane.react.api.rendering.MapRuntime;
import art.arcane.react.api.rendering.MapSettings;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.FrameCodec;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.maps.MapsTab;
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
import art.arcane.react.client.ui.kit.Frame;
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
  private static final int CONSOLE_W = Tokens.CONSOLE_MAX_W;
  private static final int CONSOLE_H = Tokens.CONSOLE_MAX_H;

  private final List<Runnable> scheduled = new ArrayList<>();
  private final AtomicLong clock = new AtomicLong(1_000_000L);
  private MapRuntime<Object> runtime;
  private ClientMapService service;
  private MapClient client;
  private long bytesSent;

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
  void mapsTabInEveryStyle() {
    for (Style style : Style.values()) {
      for (Theme theme : new Theme[] {Theme.MONO, Theme.CYAN}) {
        Tokens.look(new ClientLook(theme, style));
        String suffix = style.id() + "-" + theme.id();
        MapsTab gallery = new MapsTab(client, () -> UiSurfaces.ARRAY);
        settle(gallery);
        Shots.png((UiDraw draw) -> paint(draw, gallery), CONSOLE_W + 40, CONSOLE_H + 40, 2.0,
            shot("tab/gallery-" + suffix + ".png"));

        MapsTab detail = new MapsTab(client, () -> UiSurfaces.ARRAY);
        detail.opened();
        Assertions.assertTrue(detail.select("react-metrics"));
        settle(detail);
        Shots.png((UiDraw draw) -> paint(draw, detail), CONSOLE_W + 40, CONSOLE_H + 40, 2.0,
            shot("tab/detail-" + suffix + ".png"));
        detail.closed();

        MapsTab wall = new MapsTab(client, () -> UiSurfaces.ARRAY);
        wall.opened();
        Assertions.assertTrue(wall.select("entity-pressure-heatmap"));
        settle(wall);
        Shots.png((UiDraw draw) -> paint(draw, wall), CONSOLE_W + 40, CONSOLE_H + 40, 2.0,
            shot("tab/wall-" + suffix + ".png"));
        wall.closed();
        gallery.closed();
        Assertions.assertEquals(0, client.openCount(), "the tab closes what it opened");
      }
    }
  }

  private void settle(MapsTab tab) {
    tab.opened();
    SoftwareDraw draw = new SoftwareDraw(CONSOLE_W + 40, CONSOLE_H + 40, 2.0);
    try {
      for (int round = 0; round < 60; round++) {
        paint(draw, tab);
        tick(1_000L);
      }
    } finally {
      draw.dispose();
    }
  }

  private void paint(UiDraw draw, MapsTab tab) {
    Frame frame = new Frame("MAPS", FrameRole.CONSOLE);
    frame.bounds(20, 20, CONSOLE_W, CONSOLE_H);
    RenderContext context = new RenderContext().set(-1, -1, clock.get());
    frame.render(draw, context);
    tab.bounds(frame.contentX(), frame.contentY(), frame.contentW(), frame.contentH());
    tab.render(draw, context);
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
      service.received(PLAYER, decoded, this::toClient);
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
