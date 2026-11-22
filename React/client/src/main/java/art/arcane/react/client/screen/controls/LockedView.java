package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;

import java.util.List;

/**
 * A server section the player's role does not reach through the API: the missing role, and a button that asks the
 * server for its settings menu, which serves the section when the server allows the player to configure React.
 */
final class LockedView extends ControlView {
  private static final int BUTTON_W = 120;

  private final String title;
  private final String needs;
  private final Button menu = new Button(Lang.get("react.client.controls.open_menu"), Glyph.CONFIG, this::ask);

  LockedView(ControlsHost host, String title, String needs) {
    super(host);
    this.title = title;
    this.needs = needs;
    menu.weight(ButtonWeight.QUIET);
  }

  @Override
  String stageTitle() {
    return title;
  }

  @Override
  String inspectorTitle() {
    return "";
  }

  @Override
  void layout() {
    menu.bounds(sx + Tokens.GRID, sy + Tokens.ROW + Tokens.GRID, Math.min(BUTTON_W, sw - 2 * Tokens.GRID), Tokens.ROW);
  }

  private void ask() {
    if (!host.command("react config gui")) {
      host.shell().slip().notConnected();
    } else {
      host.shell().slip().pending(Lang.get("react.client.controls.verb.opening"));
    }
  }

  @Override
  void renderStage(UiDraw draw, RenderContext context) {
    line(draw, context, Glyph.LOCK, role(needs), sx, sy, sw);
    menu.render(draw, context);
  }

  @Override
  void renderInspector(UiDraw draw, RenderContext context) {
  }

  @Override
  boolean mouse(UiMouseEvent event) {
    return menu.mouse(event);
  }

  @Override
  boolean key(UiKeyEvent event, int pane) {
    if (event.action() != UiKeyEvent.Action.RELEASE && (event.key() == UiKeys.ENTER || event.key() == UiKeys.SPACE)) {
      return menu.activate();
    }
    return false;
  }

  @Override
  void navigate(List<String> rest, Route route) {
  }

  @Override
  List<String> rest() {
    return List.of();
  }

  @Override
  List<String> crumbs() {
    return List.of();
  }
}
