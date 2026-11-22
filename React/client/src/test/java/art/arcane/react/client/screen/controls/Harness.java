package art.arcane.react.client.screen.controls;

import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.data.FixtureServer;
import art.arcane.react.client.hud.HudRenderer;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.Memory;
import art.arcane.react.client.screen.PaletteEntry;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.FocusChain;
import art.arcane.react.client.ui.kit.Slip;

import java.util.function.Consumer;

/** A CONTROLS place in a console-sized grid over fixture data, with a shell that records what it is asked. */
final class Harness {
  final FakeApi api;
  final HudRenderer renderer = new HudRenderer();
  final ClientSession session;
  final Slip slip = new Slip();
  final Columns columns = new Columns();
  final ControlsPlace place;
  final RenderContext context = new RenderContext();
  boolean closed;

  Harness(ClientRole role, FakeApi api, int width, int height) {
    this.api = api;
    this.session = FixtureServer.load("paper", role).session;
    ScreenClient.get().session().close();
    Undo.SESSION.clear();
    place = new ControlsPlace(api, () -> renderer);
    place.attach(new PlaceHost() {
      @Override
      public void go(Route route) {
        place.navigate(route);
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
        return new FocusChain();
      }

      @Override
      public Memory memory() {
        return new Memory();
      }

      @Override
      public ClientSession session() {
        return session;
      }

      @Override
      public void closeConsole() {
        closed = true;
      }
    });
    int frameW = Math.min(width - 24, 736);
    int frameH = Math.min(height - 24, 414);
    columns.bounds((width - frameW) / 2 + 8, (height - frameH) / 2 + 40, frameW - 16, frameH - 76, frameW);
    place.layout(columns, 0, 0, 0, 16);
    place.opened();
  }

  Harness go(String route) {
    place.navigate(Route.parse(route));
    return render();
  }

  Harness render() {
    SoftwareDraw draw = new SoftwareDraw(640, 360, 1.0);
    try {
      for (int pass = 0; pass < 3; pass++) {
        context.set(-1, -1, Motion.now());
        place.render(draw, context);
      }
    } finally {
      draw.dispose();
    }
    return this;
  }

  Harness key(int key, int modifiers) {
    place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, key, 0, modifiers));
    return render();
  }

  Harness click(double x, double y) {
    place.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, UiKeys.MOUSE_LEFT, 0));
    place.mouse(new UiMouseEvent(UiMouseEvent.Action.RELEASE, x, y, UiKeys.MOUSE_LEFT, 0));
    return render();
  }
}
