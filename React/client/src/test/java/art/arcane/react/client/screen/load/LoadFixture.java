package art.arcane.react.client.screen.load;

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

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** A LOAD place over a captured burner, laid out on a 640 by 360 console grid, with a host that records routes. */
final class LoadFixture implements PlaceHost {
  static final int FRAME_W = 616;
  final FixtureServer server;
  final LoadSources sources;
  final LoadPlace place;
  final Columns columns = new Columns();
  final List<Route> routes = new ArrayList<>();
  final Memory memory = new Memory();
  final Slip slip = new Slip();
  final FocusChain focus = new FocusChain();
  final NullDraw draw = new NullDraw(640, 360);
  final RenderContext context = new RenderContext();
  boolean closed;

  LoadFixture(String platform, ClientRole role) {
    this(FixtureServer.load(platform, role));
  }

  LoadFixture(FixtureServer server) {
    this.server = server;
    this.sources = new LoadSources(server.api, server.feed, server.session, ZoneOffset.UTC);
    this.place = new LoadPlace(sources);
    place.attach(this);
    layout(FRAME_W);
  }

  void layout(int frameW) {
    columns.bounds(20, 60, frameW - 16, 280, frameW);
    place.layout(columns, 320, 32, 300, Tokens.CONTEXT);
  }

  /** Opens {@code route} and lets the data settle. */
  LoadFixture open(String route) {
    place.opened();
    place.navigate(Route.parse(route));
    server.streamAll();
    settle();
    return this;
  }

  /** Renders, lets the requests that render made go out and come back, and repeats until the data settles. */
  void settle() {
    Motion.clock(server::now);
    try {
      for (int round = 0; round < 6; round++) {
        context.set(-1, -1, server.now());
        place.render(draw, context);
        server.settle();
      }
      context.set(-1, -1, server.now());
      place.render(draw, context);
    } finally {
      Motion.clock(null);
    }
  }

  /** Gives back every surface the place holds. */
  void close() {
    place.closed();
    place.dispose();
  }

  @Override
  public void go(Route route) {
    routes.add(route);
    String dimension = route.segment(1);
    if ("load".equals(route.place()) && !"call".equals(dimension)) {
      place.navigate(route);
    }
  }

  @Override
  public void palette(String kindFilter, Consumer<PaletteEntry> onPick) {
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
    closed = true;
  }
}
