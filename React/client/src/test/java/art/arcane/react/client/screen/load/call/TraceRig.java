package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Component;

import java.util.ArrayList;
import java.util.List;

/** One CALL dimension laid out as the console lays out LOAD at a screen size, rendered offscreen and clicked. */
final class TraceRig {
  final TraceApi api;
  final TraceHost host = new TraceHost();
  final CallDimension dimension;
  final List<String> clipboard = new ArrayList<>();
  final Columns columns = new Columns();
  final int width;
  final int height;
  private final RenderContext context = new RenderContext();
  private long now = 1_000_000L;
  private int mouseX = -1;
  private int mouseY = -1;

  TraceRig(TraceApi api, ClientRole role, int width, int height, int toolsW) {
    this.api = api;
    this.width = width;
    this.height = height;
    Motion.clock(() -> now);
    dimension = new CallDimension(api, () -> role, clipboard::add);
    host.dimension(dimension);
    dimension.attach(host);
    dimension.opened();
    int frameW = Math.min(width - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_W);
    int frameH = Math.min(height - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_H);
    int frameX = (width - frameW) / 2;
    int frameY = (height - frameH) / 2;
    int contentY = frameY + Tokens.TOPBAR + Tokens.CONTEXT;
    int contentH = frameH - Tokens.TOPBAR - Tokens.CONTEXT - Tokens.STATUS;
    columns.bounds(frameX + Tokens.PAD, contentY + Tokens.GRID, frameW - 2 * Tokens.PAD, contentH - 2 * Tokens.GRID,
        frameW);
    int tools = Math.min(toolsW, frameW - 2 * Tokens.PAD);
    dimension.navigate(Route.of("load", "call"));
    dimension.layout(columns, frameX + frameW - Tokens.PAD - tools, frameY + Tokens.TOPBAR, tools, Tokens.CONTEXT);
  }

  TraceRig(TraceApi api, ClientRole role) {
    this(api, role, 640, 360, 400);
  }

  TraceRig go(String route) {
    host.go(Route.parse(route));
    return this;
  }

  /** Renders a few frames so requests land and the UI settles. */
  TraceRig render() {
    SoftwareDraw draw = new SoftwareDraw(width, height, 1.0);
    try {
      for (int frame = 0; frame < 3; frame++) {
        draw(draw);
        now += 50L;
      }
    } finally {
      draw.dispose();
    }
    return this;
  }

  void draw(UiDraw draw) {
    dimension.render(draw, context.set(mouseX, mouseY, now));
  }

  TraceRig hover(Component target) {
    mouseX = target.x() + target.w() / 2;
    mouseY = target.y() + target.h() / 2;
    return this;
  }

  TraceRig hoverAt(int x, int y) {
    mouseX = x;
    mouseY = y;
    return this;
  }

  TraceRig click(Component target) {
    return clickAt(target.x() + target.w() / 2, target.y() + target.h() / 2);
  }

  TraceRig clickAt(int x, int y) {
    dimension.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, UiKeys.MOUSE_LEFT, 0));
    dimension.mouse(new UiMouseEvent(UiMouseEvent.Action.RELEASE, x, y, UiKeys.MOUSE_LEFT, 0));
    return render();
  }

  TraceRig key(int key) {
    dimension.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, key, 0, 0));
    dimension.key(new UiKeyEvent(UiKeyEvent.Action.RELEASE, key, 0, 0));
    return render();
  }

  TraceRig advance(long ms) {
    now += ms;
    return this;
  }

  long now() {
    return now;
  }
}
