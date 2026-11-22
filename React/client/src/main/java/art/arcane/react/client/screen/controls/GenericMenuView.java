package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A server menu of a kind the console has no pane for: one row per tile, and one button per named op of the shown tile. */
final class GenericMenuView extends ControlView implements Rows.Listener {
  private final Rows rows = new Rows(this);
  private final List<Button> buttons = new ArrayList<>();
  private long builtAt = -1L;
  private String selected;
  private String buttonsFor;

  GenericMenuView(ControlsHost host) {
    super(host);
    rows.empty(Lang.get("react.client.controls.menu.closed"));
  }

  private MenuModel model() {
    MenuSession session = host.menu();
    return session.kind() == MenuSession.Kind.OTHER ? session.current() : null;
  }

  @Override
  String stageTitle() {
    MenuModel model = model();
    return model == null ? Lang.get("react.client.controls.node.menu") : model.title;
  }

  @Override
  String inspectorTitle() {
    MenuModel.Tile tile = tile(selected);
    return tile == null ? "" : tile.label();
  }

  private MenuModel.Tile tile(String key) {
    MenuModel model = model();
    return model == null || key == null ? null : model.key(key);
  }

  @Override
  void layout() {
    rows.bounds(sx, sy, sw, sh);
    for (int index = 0; index < buttons.size(); index++) {
      buttons.get(index).bounds(ix + Tokens.GRID, iy + index * (Tokens.ROW + Tokens.GRID), iw - 2 * Tokens.GRID,
          Tokens.ROW);
    }
  }

  private void sync() {
    MenuModel model = model();
    if (model == null) {
      rows.rows(List.of());
      buttons.clear();
      return;
    }
    if (builtAt != host.menu().revision()) {
      builtAt = host.menu().revision();
      List<Rows.Row> list = new ArrayList<>();
      for (MenuModel.Tile tile : model.tiles) {
        if (!tile.label().isEmpty() || !tile.ops().isEmpty()) {
          list.add(Rows.Row.of(tile.key(), tile.label(), ""));
        }
      }
      rows.rows(list);
      buttonsFor = null;
    }
    rows.select(selected);
    MenuModel.Tile tile = tile(selected);
    if (tile != null && !tile.key().equals(buttonsFor)) {
      buttonsFor = tile.key();
      buttons.clear();
      for (Map.Entry<String, ?> op : tile.ops().entrySet()) {
        String name = op.getKey();
        String key = "react.client.controls.op." + name.toLowerCase(Locale.ROOT);
        String label = Lang.get(key);
        String tileKey = tile.key();
        buttons.add(new Button(label.equals(key) ? name : label, null,
            () -> host.track(host.menu().click(host.menu().depth(), tileKey, name),
                Lang.get("react.client.controls.verb.applying"), () -> {
                }, () -> {
                })));
      }
      layout();
    }
  }

  @Override
  void renderStage(UiDraw draw, RenderContext context) {
    sync();
    rows.render(draw, context);
  }

  @Override
  void renderInspector(UiDraw draw, RenderContext context) {
    sync();
    for (Button button : buttons) {
      button.render(draw, context);
    }
  }

  @Override
  boolean mouse(UiMouseEvent event) {
    for (Button button : buttons) {
      if (button.mouse(event)) {
        return true;
      }
    }
    return rows.mouse(event);
  }

  @Override
  boolean scroll(double mouseX, double mouseY, double amount) {
    return rows.scroll(mouseX, mouseY, amount);
  }

  @Override
  boolean key(UiKeyEvent event, int pane) {
    if (pane == PANE_INSPECTOR && !buttons.isEmpty() && event.action() != UiKeyEvent.Action.RELEASE
        && event.key() == UiKeys.ENTER) {
      return buttons.get(0).activate();
    }
    return rows.key(event);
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

  @Override
  public void preview(String id) {
  }

  @Override
  public void commit(String id) {
    selected = id;
  }

  @Override
  public void flip(String id, boolean on) {
  }
}
