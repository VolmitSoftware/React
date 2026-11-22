package art.arcane.react.client.screen.health;

import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.data.FixtureServer;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.Memory;
import art.arcane.react.client.screen.PaletteEntry;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.testing.NullDraw;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.FocusChain;
import art.arcane.react.client.ui.kit.Slip;

import java.nio.file.Path;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** A HEALTH place over captured burner payloads, laid out as the console frame lays it out at a screen size. */
final class HealthFixture implements PlaceHost {
  final FixtureServer server;
  final HealthPlace place;
  final List<Route> routes = new ArrayList<>();
  final List<String> palettes = new ArrayList<>();
  final Memory memory = new Memory();
  final RenderContext context = new RenderContext();
  final Columns columns = new Columns();
  private final Slip slip = new Slip();
  private final FocusChain focus = new FocusChain();
  final NullDraw draw;
  private static final List<HealthFixture> OPEN = new ArrayList<>();

  HealthFixture(String platform, Path config, int screenW, int screenH) {
    server = FixtureServer.load(platform, ClientRole.ADMIN);
    place = new HealthPlace(server.api, server.feed, config, ZoneOffset.UTC);
    draw = new NullDraw(screenW, screenH);
    place.attach(this);
    layout(screenW, screenH);
    place.opened();
    place.navigate(Route.of("health"));
    OPEN.add(this);
  }

  /** Disposes every fixture made since the last call, so no trace keeps a surface. */
  static void disposeAll() {
    for (HealthFixture fixture : OPEN) {
      fixture.place.closed();
      fixture.place.dispose();
    }
    OPEN.clear();
  }

  /** The console frame's content grid and tools rectangle for a screen of {@code screenW} by {@code screenH}. */
  void layout(int screenW, int screenH) {
    int frameW = Math.min(screenW - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_W);
    int frameH = Math.min(screenH - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_H);
    int frameX = (screenW - frameW) / 2;
    int frameY = (screenH - frameH) / 2;
    int contentY = frameY + Tokens.TOPBAR + Tokens.CONTEXT;
    int contentH = frameH - Tokens.TOPBAR - Tokens.CONTEXT - Tokens.STATUS;
    columns.bounds(frameX + Tokens.PAD, contentY + Tokens.GRID, frameW - 2 * Tokens.PAD, contentH - 2 * Tokens.GRID,
        frameW);
    place.layout(columns, frameX + frameW / 2 - Tokens.PAD, frameY + Tokens.TOPBAR, frameW / 2, Tokens.CONTEXT);
  }

  /** Streams every recorded frame and renders until the requests the renders made have come back. */
  HealthFixture settle() {
    server.streamAll();
    return frames(4);
  }

  HealthFixture frames(int rounds) {
    Motion.clock(server::now);
    try {
      for (int round = 0; round < rounds; round++) {
        place.render(draw, context.set(-1, -1, server.now()));
        server.settle();
        server.advance(50L);
      }
      place.render(draw, context.set(-1, -1, server.now()));
    } finally {
      Motion.clock(null);
    }
    return this;
  }

  String state() {
    return place.qa("health", new String[] {"state"});
  }

  @Override
  public void go(Route route) {
    routes.add(route);
  }

  @Override
  public void palette(String kindFilter, Consumer<PaletteEntry> onPick) {
    palettes.add(kindFilter);
  }

  @Override
  public Slip slip() {
    return slip;
  }

  @Override
  public FocusChain focus() {
    return focus;
  }

  @Override
  public Memory memory() {
    return memory;
  }

  @Override
  public ClientSession session() {
    return server.session;
  }

  @Override
  public void closeConsole() {
  }
}
