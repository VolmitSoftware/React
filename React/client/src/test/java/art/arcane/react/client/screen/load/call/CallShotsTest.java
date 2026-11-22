package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.data.FixtureServer;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.Place;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.screen.load.LoadDimension;
import art.arcane.react.client.screen.load.LoadPlace;
import art.arcane.react.client.screen.load.LoadWindow;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Columns;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Offscreen PNGs of the CALL dimension inside the console over captured profiler payloads. */
class CallShotsTest {
  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  @Test
  void everyStateInEverySkin() throws IOException {
    List<Path> written = new ArrayList<>();
    for (Style style : Style.values()) {
      for (Theme theme : new Theme[] {Theme.MONO, Theme.CYAN}) {
        String suffix = "-" + style.id() + "-" + theme.id();
        written.add(shot("live" + suffix, style, theme, 640, 360, 2.0, running(), ClientRole.ADMIN, "load/call", 1,
            null));
        written.add(shot("capture" + suffix, style, theme, 640, 360, 2.0, TraceApi.server(), ClientRole.ADMIN,
            "load/call/" + TraceApi.CAPTURE, 1, null));
      }
    }
    Style wire = Style.WIRE;
    Theme mono = Theme.MONO;
    written.add(shot("stopped", wire, mono, 640, 360, 2.0, TraceApi.server(), ClientRole.OPERATOR, "load/call", 1,
        null));
    written.add(shot("hot-owner", wire, mono, 640, 360, 2.0, running(), ClientRole.OPERATOR,
        "load/call?owner=React", 1, (CallDimension dimension) -> dimension.segments().select(0)));
    written.add(shot("owners", wire, mono, 640, 360, 2.0, running(), ClientRole.OPERATOR, "load/call", 1,
        (CallDimension dimension) -> dimension.segments().select(2)));
    written.add(shot("threads", wire, mono, 640, 360, 2.0, running(), ClientRole.OPERATOR, "load/call", 1,
        (CallDimension dimension) -> dimension.segments().select(3)));
    written.add(shot("viewer", wire, mono, 640, 360, 2.0, running(), ClientRole.VIEWER, "load/call", 1, null));
    written.add(shot("empty", wire, mono, 640, 360, 2.0, empty(), ClientRole.OPERATOR, "load/call", 1, null));
    written.add(shot("loading", wire, mono, 640, 360, 2.0, new TraceApi(), ClientRole.OPERATOR, "load/call", 1,
        null));
    written.add(shot("error", wire, mono, 640, 360, 2.0, TraceApi.server().fail(TraceApi.TREE, 500),
        ClientRole.OPERATOR, "load/call", 1, null));
    written.add(shot("reset-sheet", wire, mono, 640, 360, 2.0, running(), ClientRole.OPERATOR, "load/call", 1,
        (CallDimension dimension) -> dimension.controls().reset().activate()));
    written.add(shot("strip", wire, mono, 640, 360, 2.0, running(), ClientRole.OPERATOR, "load/call", 4, null));
    written.add(shot("regular", wire, mono, 480, 300, 2.0, running(), ClientRole.OPERATOR, "load/call", 1, null));
    written.add(shot("compact", wire, mono, 320, 180, 4.0, running(), ClientRole.OPERATOR, "load/call", 1, null));
    written.add(shot("wide", wire, Theme.AMBER, 960, 540, 2.0, running(), ClientRole.OPERATOR, "load/call", 1,
        null));
    for (Path path : written) {
      assertTrue(Files.size(path) > 0, path.toString());
    }
  }

  private static TraceApi running() {
    return TraceApi.server().get("/api/v1/profiler", "profiler-state-running.json");
  }

  private static TraceApi empty() {
    return TraceApi.server().get("/api/v1/profiler", "profiler-state-idle.json")
        .get("/api/v1/profiler/owners", "profiler-owners-empty.json").get(TraceApi.TREE, "profiler-tree-empty.json")
        .get("/api/v1/snapshots?kind=profile", "snapshots-none.json");
  }

  /** {@code dimensions} 1 gives LOAD only CALL; 4 adds three empty dimensions, as LOAD has. */
  private static Path shot(String name, Style style, Theme theme, int width, int height, double scale, TraceApi api,
      ClientRole role, String route, int dimensions, Consumer<CallDimension> steps) {
    FixtureServer server = FixtureServer.load("paper", role);
    Motion.clock(server::now);
    Tokens.look(new ClientLook(theme, style));
    CallDimension call = new CallDimension(api, () -> role, (String text) -> {
    });
    List<LoadDimension> dims = new ArrayList<>();
    String[][] others = {{"owner", "owners"}, {"world", "world"}, {"chunk", "heatmap"}};
    for (String[] other : others) {
      if (dims.size() < dimensions - 1) {
        dims.add(new Blank(other[0], "react.client.tab." + other[1]));
      }
    }
    dims.add(call);
    List<Supplier<Place>> places = List.of(() -> new LoadPlace(new LoadWindow.Shared(), dims.toArray(new LoadDimension[0])));
    ConsoleScreen screen = new ConsoleScreen(server.session, places, Route.parse(route));
    screen.init(width, height);
    SoftwareDraw scratch = new SoftwareDraw(width, height, scale);
    try {
      server.streamAll();
      for (int round = 0; round < 4; round++) {
        screen.render(scratch, -1, -1, server.now());
        server.settle();
        server.advance(100L);
      }
      call.segments().select(1);
      if (steps != null) {
        steps.accept(call);
      }
      for (int round = 0; round < 3; round++) {
        screen.render(scratch, -1, -1, server.now());
        server.advance(100L);
      }
    } finally {
      scratch.dispose();
    }
    server.advance(1_000L);
    Path out = Shots.directory().resolve("call-" + name.toLowerCase(Locale.ROOT) + ".png");
    Shots.png((UiDraw draw) -> screen.render(draw, -1, -1, server.now()), width, height, scale, out);
    screen.closed();
    return out;
  }

  /** A dimension with nothing in it, standing in for LOAD's others. */
  private static final class Blank implements LoadDimension {
    private final String id;
    private final String titleKey;

    private Blank(String id, String titleKey) {
      this.id = id;
      this.titleKey = titleKey;
    }

    @Override
    public String id() {
      return id;
    }

    @Override
    public String titleKey() {
      return titleKey;
    }

    @Override
    public void attach(PlaceHost host) {
    }

    @Override
    public void opened() {
    }

    @Override
    public void closed() {
    }

    @Override
    public void dispose() {
    }

    @Override
    public void navigate(Route route) {
    }

    @Override
    public Route route() {
      return Route.of("load", id);
    }

    @Override
    public List<Crumb> crumbs() {
      return List.of();
    }

    @Override
    public void layout(Columns columns, int toolsX, int toolsY, int toolsW, int toolsH) {
    }

    @Override
    public void render(UiDraw draw, RenderContext context) {
    }

    @Override
    public boolean back() {
      return false;
    }

    @Override
    public boolean mouse(UiMouseEvent event) {
      return false;
    }

    @Override
    public boolean scroll(double mouseX, double mouseY, double amount) {
      return false;
    }

    @Override
    public boolean key(UiKeyEvent event) {
      return false;
    }

    @Override
    public boolean character(int codePoint, int modifiers) {
      return false;
    }

    @Override
    public void index(PaletteSink sink) {
    }

    @Override
    public String qa(String command, String[] args) {
      return null;
    }
  }
}
