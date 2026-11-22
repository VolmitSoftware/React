package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;

/**
 * A pane over one of the server's own menus. Arriving asks the server to open it with the player's command; the
 * pane then follows the {@link MenuSession}, and a closed menu shows its empty state with a way to open it again.
 */
abstract class MenuBackedView extends ControlView {
  private static final int BUTTON_W = 96;

  private final MenuSession.Kind kind;
  private final String command;
  private final Button reopen = new Button(Lang.get("react.client.controls.reopen"), Glyph.RESET, this::ask);
  private boolean asked;

  protected MenuBackedView(ControlsHost host, MenuSession.Kind kind, String command) {
    super(host);
    this.kind = kind;
    this.command = command;
    reopen.weight(ButtonWeight.QUIET);
  }

  protected final MenuSession session() {
    return host.menu();
  }

  /** True while the session holds this pane's menu. */
  protected final boolean attached() {
    return host.menu().kind() == kind && host.menu().open();
  }

  /** Level {@code index} of this pane's menu, or null. */
  protected final MenuModel level(int index) {
    return host.menu().kind() == kind ? host.menu().level(index) : null;
  }

  @Override
  void opened() {
    asked = false;
  }

  /** Asks for the menu once per visit when the session does not hold it. */
  protected final void ensure() {
    if (!attached() && !asked) {
      ask();
    }
  }

  private void ask() {
    asked = true;
    if (!host.command(command)) {
      host.shell().slip().notConnected();
    }
  }

  @Override
  void layout() {
    reopen.bounds(sx + Tokens.GRID, sy + Tokens.ROW + Tokens.GRID, Math.min(BUTTON_W, sw - 2 * Tokens.GRID),
        Tokens.ROW);
    place();
  }

  /** Places the pane's own components. */
  abstract void place();

  /** Draws the loading or closed state in the stage; true when the menu is not on hand. */
  protected final boolean absent(UiDraw draw, RenderContext context) {
    ensure();
    if (level(0) != null && attached()) {
      return false;
    }
    if (level(0) != null && !host.menu().open()) {
      line(draw, context, Glyph.CLOSE, Lang.get("react.client.controls.menu.closed"), sx, sy, sw);
      reopen.render(draw, context);
    } else {
      loading(draw, context, sx, sy, sw, sh);
    }
    return true;
  }

  protected final boolean reopenMouse(UiMouseEvent event) {
    return !attached() && level(0) != null && reopen.mouse(event);
  }
}
