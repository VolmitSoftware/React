package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Facts;

import java.util.ArrayList;
import java.util.List;

/**
 * The server's language menu for one scope, the player's own or the server's: every language by its own name with its
 * coverage, the current one marked, the chosen one in the inspector with APPLY at the foot. The server scope confirms
 * through the modal sheet.
 */
final class LanguageView extends MenuBackedView implements Rows.Listener {
  private static final int BUTTON_W = 72;

  private final String scope;
  private final Rows rows = new Rows(this);
  private final Facts facts = new Facts();
  private final Button apply = new Button(Lang.get("react.client.controls.apply"), Glyph.CHECK, this::apply);
  private final Button reset = new Button(Lang.get("react.client.controls.reset"), Glyph.RESET, this::reset);
  private long builtAt = -1L;
  private String selected;
  private String factsFor;
  private boolean scopeAsked;
  private Request sending;

  LanguageView(ControlsHost host, String scope) {
    super(host, MenuSession.Kind.LANGUAGE, "react language");
    this.scope = scope;
    apply.primary(true);
    facts.reserve(4);
  }

  @Override
  String stageTitle() {
    return Lang.get("react.client.controls.node.language");
  }

  @Override
  String stageMeta() {
    return Lang.get("react.client.controls.scope." + scope);
  }

  @Override
  String inspectorTitle() {
    MenuModel.Tile tile = locale(selected);
    return tile == null ? "" : display(tile);
  }

  @Override
  boolean inspectorFoot() {
    return true;
  }

  private static String display(MenuModel.Tile tile) {
    String name = tile.text("native");
    return name.isEmpty() ? tile.label() : name;
  }

  /** The locale tile for {@code code}, or null. */
  MenuModel.Tile locale(String code) {
    MenuModel model = model();
    if (model == null || code == null) {
      return null;
    }
    for (MenuModel.Tile tile : model.role("locale")) {
      if (tile.text("locale").equals(code)) {
        return tile;
      }
    }
    return null;
  }

  /** The menu while it shows this scope, else null. */
  MenuModel model() {
    MenuModel model = level(0);
    return model != null && scope.equals(model.text("scope")) ? model : null;
  }

  /** The locale the server reports as current for this scope. */
  String current() {
    MenuModel model = model();
    if (model == null) {
      return null;
    }
    for (MenuModel.Tile tile : model.role("locale")) {
      if (tile.data().path("current").asBoolean(false)) {
        return tile.text("locale");
      }
    }
    return model.text("current");
  }

  @Override
  void place() {
    rows.bounds(sx, sy, sw, sh);
    facts.bounds(ix, iy, iw, facts.height());
    int buttonY = iFoot + (Tokens.ROW_CONTROL - Tokens.ROW) / 2;
    apply.bounds(ix + iw - BUTTON_W - Tokens.GRID, buttonY, BUTTON_W, Tokens.ROW);
    reset.bounds(ix + iw - 2 * BUTTON_W - 2 * Tokens.GRID, buttonY, BUTTON_W, Tokens.ROW);
  }

  private void sync() {
    MenuModel raw = level(0);
    if (raw != null && attached() && !scope.equals(raw.text("scope")) && !scopeAsked && !session().busy()) {
      scopeAsked = true;
      session().click(0, "scope-" + scope, "scope");
    }
    MenuModel model = model();
    if (model == null) {
      return;
    }
    scopeAsked = false;
    if (builtAt != session().revision()) {
      builtAt = session().revision();
      List<Rows.Row> list = new ArrayList<>();
      String current = current();
      for (MenuModel.Tile tile : model.role("locale")) {
        int completion = tile.data().path("completion").asInt(-1);
        String code = tile.text("locale");
        list.add(Rows.Row.of(code, display(tile), completion < 0 ? Tokens.MISSING : completion + "%")
            .bar(completion < 0 ? -1.0F : completion / 100.0F).marked(code.equals(current)));
      }
      rows.rows(list);
      factsFor = null;
      if (selected == null || locale(selected) == null) {
        selected = current;
      }
    }
    rows.select(selected);
    MenuModel.Tile tile = locale(selected);
    if (tile != null && !selected.equals(factsFor)) {
      factsFor = selected;
      facts.clear();
      facts.add(Lang.get("react.client.controls.language.name"), tile.text("name"));
      facts.add(Lang.get("react.client.controls.language.code"), tile.text("locale"));
      int completion = tile.data().path("completion").asInt(-1);
      facts.add(Lang.get("react.client.controls.language.coverage"), completion < 0 ? "" : completion + "%");
    }
    boolean waiting = sending != null && sending.state() == Request.State.PENDING;
    boolean change = tile != null && !tile.text("locale").equals(current()) && tile.has("pick-locale");
    apply.state(waiting ? ControlState.PENDING : change ? ControlState.NORMAL : ControlState.DISABLED);
    MenuModel.Tile resetTile = model.first("reset");
    reset.state(resetTile == null || !resetTile.has("reset") ? ControlState.DISABLED
        : waiting ? ControlState.PENDING : ControlState.NORMAL);
  }

  @Override
  void renderStage(UiDraw draw, RenderContext context) {
    if (absent(draw, context)) {
      return;
    }
    sync();
    if (model() == null) {
      loading(draw, context, sx, sy, sw, sh);
      return;
    }
    rows.render(draw, context);
  }

  @Override
  void renderInspector(UiDraw draw, RenderContext context) {
    sync();
    if (model() == null || locale(selected) == null) {
      return;
    }
    facts.render(draw, context);
    apply.render(draw, context);
    if (model().first("reset") != null) {
      reset.render(draw, context);
    }
  }

  void apply() {
    MenuModel.Tile tile = locale(selected);
    if (tile == null) {
      return;
    }
    String key = tile.key();
    if ("server".equals(scope)) {
      host.sheet(Lang.get("react.client.controls.language.server", display(tile)), "",
          Lang.get("react.client.controls.apply"), ButtonWeight.PRIMARY, () -> pick(key));
      return;
    }
    pick(key);
  }

  private void pick(String key) {
    sending = session().click(0, key, "pick-locale");
    host.track(sending, Lang.get("react.client.controls.verb.applying"), () -> {
    }, () -> {
    });
  }

  private void reset() {
    sending = session().click(0, "locale-reset", "reset");
    host.track(sending, Lang.get("react.client.controls.verb.applying"), () -> {
    }, () -> {
    });
  }

  boolean idle() {
    return (sending == null || sending.state() != Request.State.PENDING) && !session().busy();
  }

  /** Selects {@code code} and applies it; the server sheet is answered by the caller. */
  boolean choose(String code) {
    if (locale(code) == null) {
      return false;
    }
    selected = code;
    sync();
    if (!apply.enabled()) {
      return false;
    }
    apply();
    return true;
  }

  @Override
  boolean mouse(UiMouseEvent event) {
    if (reopenMouse(event)) {
      return true;
    }
    return apply.mouse(event) || reset.mouse(event) || rows.mouse(event);
  }

  @Override
  boolean scroll(double mouseX, double mouseY, double amount) {
    return rows.scroll(mouseX, mouseY, amount);
  }

  @Override
  boolean key(UiKeyEvent event, int pane) {
    if (pane == PANE_INSPECTOR) {
      if (event.action() != UiKeyEvent.Action.RELEASE && (event.key() == UiKeys.ENTER
          || event.key() == UiKeys.SPACE)) {
        return apply.activate();
      }
      return false;
    }
    return rows.key(event);
  }

  @Override
  void navigate(List<String> rest, Route route) {
    String code = route.param("locale");
    if (code != null) {
      selected = code;
    }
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
