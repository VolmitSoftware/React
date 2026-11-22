package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.hud.HudLayout;
import art.arcane.react.client.hud.HudPresets;
import art.arcane.react.client.hud.HudPreview;
import art.arcane.react.client.hud.HudWidgetSpec;
import art.arcane.react.client.hud.HudWidgetType;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Popover;
import art.arcane.react.client.ui.kit.TextField;
import art.arcane.react.client.ui.kit.TextFit;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The monitor groups, over the server's monitor menu: groups in the stage with a new-group row, and the shown group in
 * the inspector under the live monitor widget, with its colour, name, samplers (header, reorder by drag or Alt and an
 * arrow, Delete removes), a sampler picker and DELETE. Every act is the tile op the menu expects.
 */
final class MonitorView extends MenuBackedView implements Rows.Listener {
  static final String NEW = "+";
  static final String FEED_OWNER = "controls";
  private static final int PREVIEW_H = 44;
  private static final int SWATCH = 12;
  private static final int BUTTON_W = 80;
  private static final String[] ADJUST = {"darken", "brighten", "desaturate", "saturate", "spin-left", "spin-right"};

  private final Rows groups = new Rows(this);
  private final TextField naming = new TextField("", (String text) -> {
  });
  private final TextField rename = new TextField("", (String text) -> {
  });
  private final TextField filter = new TextField("", (String text) -> {
  });
  private final Rows picker = new Rows(new Rows.Listener() {
    @Override
    public void preview(String id) {
    }

    @Override
    public void commit(String id) {
      pick(id);
    }

    @Override
    public void flip(String id, boolean on) {
    }
  });
  private final Button add = new Button(Lang.get("react.client.controls.monitor.add_sampler"), Glyph.PLUS,
      this::openPicker);
  private final Button delete = new Button(Lang.get("react.client.controls.monitor.delete"), Glyph.DELETE,
      this::deleteGroup);
  private final Popover popover = new Popover();
  private final ColorPanel colors = new ColorPanel();
  private final TextFit fit = new TextFit();
  private final Set<String> subscribed = new LinkedHashSet<>();
  private final String applying = Lang.get("react.client.controls.verb.applying");
  private final String headText = Lang.get("react.client.controls.monitor.head");
  private long builtAt = -1L;
  private String selected;
  private boolean isNaming;
  private boolean editingName;
  private int cursor = -1;
  private int dragFrom = -1;
  private int samplersY;
  private int swatchX;
  private int swatchY;
  private HudWidgetSpec previewSpec;
  private MenuModel nameFrom;
  private MenuModel followed;

  MonitorView(ControlsHost host) {
    super(host, MenuSession.Kind.MONITOR, "react config monitor");
    naming.maxLength(32);
    rename.maxLength(32);
    filter.maxLength(48);
    delete.weight(ButtonWeight.DESTRUCTIVE);
    delete.confirm(true);
    popover.content(colors);
  }

  @Override
  String stageTitle() {
    return Lang.get("react.client.controls.monitor.groups");
  }

  @Override
  String stageMeta() {
    MenuModel root = level(0);
    return root == null ? "" : Integer.toString(root.role("group").size());
  }

  @Override
  String inspectorTitle() {
    MenuModel group = groupModel();
    return group == null ? "" : group.text("group");
  }

  @Override
  boolean inspectorFoot() {
    return true;
  }

  /** The group level while it shows the selected group. */
  MenuModel groupModel() {
    MenuModel model = level(1);
    return model != null && model.view.equals("monitor.group") && model.text("group").equals(selected) ? model : null;
  }

  /** Level 2 while it is the view {@code view} below the selected group. */
  private MenuModel below(String view) {
    MenuModel model = level(2);
    return groupModel() != null && model != null && model.view.equals(view) ? model : null;
  }

  @Override
  void place() {
    groups.bounds(sx, sy, sw, sh);
    int newRow = groups.indexOf(NEW);
    naming.bounds(sx + Tokens.GRID, sy + Math.max(0, newRow) * Tokens.ROW, sw - 2 * Tokens.GRID, Tokens.ROW);
    swatchX = ix + Tokens.GRID;
    swatchY = iy + PREVIEW_H + Tokens.GRID + (Tokens.ROW - SWATCH) / 2;
    int nameY = iy + PREVIEW_H + Tokens.GRID + Tokens.ROW;
    rename.bounds(ix + iw / 3, nameY + 2, iw - iw / 3 - Tokens.GRID, Tokens.ROW);
    samplersY = nameY + Tokens.ROW_CONTROL + Tokens.GRID;
    filter.bounds(ix + Tokens.GRID, iy, iw - 2 * Tokens.GRID, Tokens.ROW);
    picker.bounds(ix, iy + Tokens.ROW + Tokens.GRID, iw, Math.max(0, ih - Tokens.ROW - Tokens.GRID));
    int buttonY = iFoot + (Tokens.ROW_CONTROL - Tokens.ROW) / 2;
    add.bounds(ix + Tokens.GRID, buttonY, BUTTON_W + Tokens.PAD, Tokens.ROW);
    delete.bounds(ix + iw - BUTTON_W - Tokens.GRID, buttonY, BUTTON_W, Tokens.ROW);
  }

  private void sync() {
    MenuModel root = level(0);
    if (root == null) {
      return;
    }
    if (builtAt != session().revision()) {
      builtAt = session().revision();
      List<Rows.Row> list = new ArrayList<>();
      for (MenuModel.Tile tile : root.role("group")) {
        list.add(Rows.Row.of(tile.text("name"), tile.text("name"), Integer.toString(tile.data().path("samplers")
            .size())).swatch(argb(tile.text("color"), 0)));
      }
      if (root.first("create") != null) {
        list.add(Rows.Row.of(NEW, Lang.get("react.client.controls.monitor.new_group"), ""));
      }
      groups.rows(list);
      MenuModel pick = below("monitor.picker");
      if (pick != null) {
        refilter();
      }
      colors.sync(below("monitor.color"));
      if (below("monitor.color") == null && popover.isOpen()) {
        popover.close();
      }
      subscribe();
    }
    MenuModel shownGroup = level(1);
    if (shownGroup != followed) {
      followed = shownGroup;
      if (shownGroup != null && shownGroup.view.equals("monitor.group")) {
        selected = shownGroup.text("group");
      }
    }
    if (level(1) == null && attached() && !session().busy() && !root.role("group").isEmpty()) {
      MenuModel.Tile wanted = selected == null ? null : groupTile(selected);
      MenuModel.Tile tile = wanted == null ? root.role("group").get(0) : wanted;
      selected = tile.text("name");
      session().open(0, tile.key(), "edit-group");
    }
    groups.select(selected);
    MenuModel group = groupModel();
    if (group != nameFrom && !editingName) {
      nameFrom = group;
      MenuModel.Tile tile = group == null ? null : group.first("rename");
      rename.value(group == null ? "" : tile == null || tile.text("value").isEmpty() ? group.text("group")
          : tile.text("value"));
    }
    boolean groupOn = groupModel() != null && !session().busy();
    add.state(groupOn ? ControlState.NORMAL : ControlState.DISABLED);
    delete.state(groupOn ? ControlState.NORMAL : ControlState.DISABLED);
  }

  private MenuModel.Tile groupTile(String name) {
    MenuModel root = level(0);
    if (root == null) {
      return null;
    }
    for (MenuModel.Tile tile : root.role("group")) {
      if (tile.text("name").equals(name)) {
        return tile;
      }
    }
    return null;
  }

  private void subscribe() {
    Set<String> ids = new LinkedHashSet<>();
    MenuModel group = groupModel();
    if (group != null) {
      for (MenuModel.Tile tile : group.role("sampler")) {
        ids.add(tile.text("id"));
      }
    }
    MenuModel pick = below("monitor.picker");
    if (pick != null) {
      for (MenuModel.Tile tile : pick.role("sampler")) {
        ids.add(tile.text("id"));
      }
    }
    if (!ids.equals(subscribed)) {
      subscribed.clear();
      subscribed.addAll(ids);
      ReactClient.feed().subscribe(FEED_OWNER, new LinkedHashSet<>(ids));
    }
  }

  @Override
  void closed() {
    if (!subscribed.isEmpty()) {
      subscribed.clear();
      ReactClient.feed().subscribe(FEED_OWNER, Set.of());
    }
    popover.close();
  }

  private void refilter() {
    MenuModel pick = below("monitor.picker");
    List<Rows.Row> list = new ArrayList<>();
    String query = filter.value().strip().toLowerCase(Locale.ROOT);
    if (pick != null) {
      for (MenuModel.Tile tile : pick.role("sampler")) {
        String name = tile.text("name");
        if (query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query)
            || tile.text("id").toLowerCase(Locale.ROOT).contains(query)) {
          list.add(Rows.Row.of(tile.key(), name, tile.text("group")));
        }
      }
    }
    picker.rows(list);
    picker.empty(Lang.get("react.client.controls.no_match", filter.value()));
  }

  @Override
  void renderStage(UiDraw draw, RenderContext context) {
    if (absent(draw, context)) {
      return;
    }
    sync();
    groups.render(draw, context);
    if (isNaming) {
      context.skin().row(draw, sx, naming.y(), sw, Tokens.ROW, context.theme(), 0.0F, 0.0F, RowState.NORMAL);
      naming.render(draw, context);
    }
  }

  @Override
  void renderInspector(UiDraw draw, RenderContext context) {
    sync();
    MenuModel group = groupModel();
    if (group == null) {
      if (selected != null && attached()) {
        loading(draw, context, ix, iy, iw, ih);
      }
      return;
    }
    if (below("monitor.picker") != null) {
      filter.render(draw, context);
      picker.render(draw, context);
      return;
    }
    Theme theme = context.theme();
    HudPreview.render(draw, HudWidgetType.MONITOR, previewSpec(), ix, iy, iw, PREVIEW_H, context.nowMs());
    int color = argb(group.text("color"), theme.line());
    boolean overSwatch = inside(context.mouseX(), context.mouseY(), swatchX, swatchY, SWATCH, SWATCH);
    draw.fill(swatchX, swatchY, swatchX + SWATCH, swatchY + SWATCH, color);
    Chrome.outline(draw, swatchX, swatchY, SWATCH, SWATCH, overSwatch ? theme.line() : theme.dim());
    int headY = Chrome.middle(draw, swatchY - (Tokens.ROW - SWATCH) / 2, Tokens.ROW, UiFont.BODY);
    draw.text(group.text("color").toUpperCase(Locale.ROOT), swatchX + SWATCH + Tokens.GRID, headY, theme.sub(),
        UiFont.BODY);
    int nameRow = rename.y() - 2;
    draw.text(Lang.get("react.client.controls.monitor.name"), ix + Tokens.GRID,
        Chrome.middle(draw, nameRow, Tokens.ROW_CONTROL, UiFont.BODY), theme.text(), UiFont.BODY);
    rename.render(draw, context);
    List<MenuModel.Tile> samplers = group.role("sampler");
    int bottom = iy + ih;
    draw.pushScissor(ix, samplersY, ix + iw, bottom);
    for (int index = 0; index < samplers.size(); index++) {
      int top = samplersY + index * Tokens.ROW;
      if (top >= bottom) {
        break;
      }
      sampler(draw, context, samplers.get(index), index, top);
    }
    draw.popScissor();
    if (samplers.isEmpty()) {
      line(draw, context, null, Lang.get("react.client.controls.monitor.empty"), ix, samplersY, iw);
    }
    add.render(draw, context);
    delete.render(draw, context);
  }

  private void sampler(UiDraw draw, RenderContext context, MenuModel.Tile tile, int index, int top) {
    Theme theme = context.theme();
    boolean over = inside(context.mouseX(), context.mouseY(), ix, top, iw, Tokens.ROW);
    boolean head = tile.data().path("head").asBoolean(false);
    context.skin().row(draw, ix, top, iw, Tokens.ROW, theme, over || index == cursor ? 1.0F : 0.0F,
        index == dragFrom ? 1.0F : 0.0F, RowState.NORMAL);
    draw.glyph(Glyph.MOVE, ix + Tokens.GRID, top + (Tokens.ROW - 6) / 2, 6, theme.sub());
    int textY = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
    String value = value(tile.text("id"), tile.text("value"));
    int right = ix + iw - Tokens.GRID;
    int headW = draw.textWidth(headText, UiFont.CAPTION);
    if (head) {
      draw.text(headText, right - headW, Chrome.middle(draw, top, Tokens.ROW, UiFont.CAPTION), theme.line(),
          UiFont.CAPTION);
    }
    right -= headW + Tokens.GRID;
    int valueW = draw.textWidth(value, UiFont.BODY, context.skin().strongValues());
    draw.text(value, right - valueW, textY, theme.text(), UiFont.BODY, context.skin().strongValues());
    int left = ix + 2 * Tokens.GRID + 6;
    draw.text(fit.fit(draw, index, tile.text("name"), Math.max(0, right - valueW - Tokens.GRID - left), UiFont.BODY,
        false), left, textY, theme.text(), UiFont.BODY);
    if (index == cursor && focusShown) {
      context.skin().focus(draw, ix, top, iw, Tokens.ROW, theme);
    }
  }

  private boolean focusShown;

  /** The live value of a sampler when the stream has it, else the menu's. */
  static String value(String id, String fallback) {
    HudFeed.Sample sample = ReactClient.feed().value(id);
    if (sample.available) {
      return sample.suffix.isEmpty() ? sample.display : sample.display + " " + sample.suffix;
    }
    return fallback == null || fallback.isBlank() || fallback.strip().chars().allMatch((int c) -> c == '-') ? Tokens.MISSING
        : fallback;
  }

  private HudWidgetSpec previewSpec() {
    if (previewSpec == null) {
      HudLayout layout = ReactClient.hud().config().activeLayout();
      for (HudWidgetSpec spec : layout.widgets()) {
        if (spec.type() == HudWidgetType.MONITOR) {
          previewSpec = spec;
        }
      }
      if (previewSpec == null) {
        previewSpec = HudPresets.operator().widgets().get(0);
      }
    }
    return previewSpec;
  }

  @Override
  void renderOverlay(UiDraw draw, RenderContext context) {
    popover.render(draw, context);
  }

  static int argb(String hex, int fallback) {
    String digits = hex == null ? "" : hex.startsWith("#") ? hex.substring(1) : hex;
    if (digits.length() != 6) {
      return fallback;
    }
    try {
      return 0xFF000000 | Integer.parseInt(digits, 16);
    } catch (NumberFormatException invalid) {
      return fallback;
    }
  }

  // Acts.

  private void act(Request request) {
    act(request, () -> {
    });
  }

  private void act(Request request, Runnable ok) {
    host.track(request, applying, ok, () -> {
    });
  }

  /** Returns to the group list so it shows the server's names again, then reopens group {@code name}. */
  private void reopen(String name) {
    act(session().open(0, "group-" + name, "edit-group"));
  }

  /** Creates group {@code name}; the server opens it. */
  void create(String name) {
    MenuModel root = level(0);
    MenuModel.Tile tile = root == null ? null : root.first("create");
    if (tile == null || name.isBlank()) {
      return;
    }
    isNaming = false;
    String clean = name.strip();
    selected = clean;
    act(session().input(0, tile.key(), clean), () -> reopen(clean));
  }

  void renameTo(String name) {
    MenuModel group = groupModel();
    MenuModel.Tile tile = group == null ? null : group.first("rename");
    if (tile == null || name.isBlank() || name.strip().equals(group.text("group"))) {
      return;
    }
    String clean = name.strip();
    selected = clean;
    act(session().input(1, tile.key(), clean), () -> reopen(clean));
  }

  /** Sends {@code op} on the sampler {@code id} of the shown group. */
  void samplerOp(String id, String op) {
    MenuModel group = groupModel();
    if (group == null) {
      return;
    }
    for (MenuModel.Tile tile : group.role("sampler")) {
      if (tile.text("id").equals(id) && tile.has(op)) {
        act(session().click(1, tile.key(), op));
        return;
      }
    }
  }

  /** Moves sampler {@code from} to position {@code to} with one up or down act per step. */
  void move(int from, int to) {
    MenuModel group = groupModel();
    if (group == null || from == to || from < 0 || to < 0) {
      return;
    }
    List<MenuModel.Tile> samplers = group.role("sampler");
    if (from >= samplers.size() || to >= samplers.size()) {
      return;
    }
    String key = samplers.get(from).key();
    String op = to < from ? "up" : "down";
    for (int step = 0; step < Math.abs(to - from); step++) {
      act(session().click(1, key, op));
    }
    cursor = to;
  }

  void openPicker() {
    MenuModel group = groupModel();
    MenuModel.Tile tile = group == null ? null : group.first("add");
    if (tile != null) {
      filter.value("");
      act(session().open(1, tile.key(), "add-sampler"));
    }
  }

  /** Adds the picker sampler with tile key {@code key}; the server returns to the group. */
  void pick(String key) {
    if (below("monitor.picker") != null) {
      act(session().click(2, key, "pick-sampler"));
    }
  }

  /** Adds the picker sampler {@code id}; false when the picker is not open or does not offer it. */
  boolean pickId(String id) {
    MenuModel pick = below("monitor.picker");
    if (pick == null) {
      return false;
    }
    for (MenuModel.Tile tile : pick.role("sampler")) {
      if (tile.text("id").equals(id)) {
        pick(tile.key());
        return true;
      }
    }
    return false;
  }

  private void closeBelow() {
    MenuModel model = level(2);
    if (model != null && groupModel() != null && session().depth() == 2) {
      MenuModel.Tile back = model.first("back");
      if (back != null && !back.ops().isEmpty()) {
        act(session().click(2, back.key(), back.ops().keySet().iterator().next()));
        return;
      }
    }
    session().trim(2);
  }

  void openColors() {
    MenuModel group = groupModel();
    MenuModel.Tile tile = group == null ? null : group.first("color");
    if (tile == null) {
      return;
    }
    act(session().open(1, tile.key(), "recolor-group"));
    popover.open(swatchX, swatchY + SWATCH + Tokens.GRID, Math.min(ColorPanel.WIDTH, iw), ColorPanel.HEIGHT,
        () -> {
          if (below("monitor.color") != null) {
            closeBelow();
          }
        });
  }

  void deleteGroup() {
    MenuModel group = groupModel();
    MenuModel.Tile tile = group == null ? null : group.first("delete");
    if (tile != null) {
      selected = null;
      act(session().click(1, tile.key(), "delete-group"));
    }
  }

  boolean idle() {
    return !session().busy();
  }

  String selected() {
    return selected;
  }

  /** Picks preset swatch {@code index} of the open colour menu; false when it is not open. */
  boolean swatch(int index) {
    MenuModel model = below("monitor.color");
    if (model == null || index < 0 || index >= model.role("swatch").size()) {
      return false;
    }
    act(session().click(2, model.role("swatch").get(index).key(), "pick-color"));
    return true;
  }

  /** Types {@code hex} into the open colour menu and uses it; false when it is not open. */
  boolean hex(String hex) {
    MenuModel model = below("monitor.color");
    MenuModel.Tile tile = model == null ? null : model.first("hex");
    if (tile == null) {
      return false;
    }
    act(session().input(2, tile.key(), hex.startsWith("#") ? hex : "#" + hex));
    return true;
  }

  // Input.

  @Override
  boolean mouse(UiMouseEvent event) {
    if (popover.isOpen()) {
      return popover.mouse(event);
    }
    if (reopenMouse(event)) {
      return true;
    }
    if (isNaming && naming.mouse(event)) {
      return true;
    }
    if (below("monitor.picker") != null) {
      if (filter.mouse(event)) {
        filter.focus(true, false);
        return true;
      }
      if (picker.mouse(event)) {
        return true;
      }
    }
    if (add.mouse(event) || delete.mouse(event)) {
      return true;
    }
    MenuModel group = groupModel();
    if (group != null && below("monitor.picker") == null) {
      if (event.action() == UiMouseEvent.Action.PRESS && inside(event.x(), event.y(), swatchX, swatchY, SWATCH,
          SWATCH)) {
        openColors();
        return true;
      }
      if (event.action() == UiMouseEvent.Action.PRESS && rename.contains(event.x(), event.y())) {
        editingName = true;
        rename.focus(true, false);
        rename.mouse(event);
        return true;
      }
      if (editingName && rename.mouse(event)) {
        return true;
      }
      if (event.action() == UiMouseEvent.Action.PRESS && editingName) {
        stopRename(true);
      }
      int index = (int) Math.floor((event.y() - samplersY) / Tokens.ROW);
      List<MenuModel.Tile> samplers = group.role("sampler");
      boolean inList = event.x() >= ix && event.x() < ix + iw && event.y() >= samplersY && index < samplers.size();
      if (event.action() == UiMouseEvent.Action.PRESS && event.button() == UiKeys.MOUSE_LEFT && inList
          && index >= 0) {
        cursor = index;
        focusShown = false;
        if (event.x() < ix + 3 * Tokens.GRID + 6) {
          dragFrom = index;
        } else if (event.x() >= ix + iw - 4 * Tokens.PAD) {
          samplerOp(samplers.get(index).text("id"), "header");
        }
        return true;
      }
      if (event.action() == UiMouseEvent.Action.RELEASE && dragFrom >= 0) {
        int to = Math.max(0, Math.min(samplers.size() - 1, index));
        move(dragFrom, to);
        dragFrom = -1;
        return true;
      }
    }
    if (event.action() == UiMouseEvent.Action.PRESS && isNaming && !naming.contains(event.x(), event.y())) {
      isNaming = false;
    }
    return groups.mouse(event);
  }

  @Override
  boolean scroll(double mouseX, double mouseY, double amount) {
    return picker.scroll(mouseX, mouseY, amount) || groups.scroll(mouseX, mouseY, amount);
  }

  @Override
  boolean key(UiKeyEvent event, int pane) {
    if (popover.isOpen()) {
      return popover.key(event);
    }
    boolean down = event.action() != UiKeyEvent.Action.RELEASE;
    if (isNaming) {
      if (down && (event.key() == UiKeys.ENTER || event.key() == UiKeys.KP_ENTER)) {
        isNaming = false;
        create(naming.value());
        return true;
      }
      if (down && event.key() == UiKeys.ESCAPE) {
        isNaming = false;
        return true;
      }
      return naming.key(event) || down;
    }
    if (editingName) {
      if (down && (event.key() == UiKeys.ENTER || event.key() == UiKeys.KP_ENTER)) {
        stopRename(true);
        return true;
      }
      if (down && event.key() == UiKeys.ESCAPE) {
        stopRename(false);
        return true;
      }
      return rename.key(event) || down;
    }
    if (below("monitor.picker") != null) {
      if (down && event.key() == UiKeys.ESCAPE) {
        closeBelow();
        return true;
      }
      if (filter.key(event)) {
        refilter();
        return true;
      }
      return picker.key(event);
    }
    if (pane == PANE_STAGE) {
      return groups.key(event);
    }
    MenuModel group = groupModel();
    if (group == null || !down) {
      return false;
    }
    List<MenuModel.Tile> samplers = group.role("sampler");
    focusShown = true;
    switch (event.key()) {
      case UiKeys.UP:
        if ((event.modifiers() & UiKeys.MOD_ALT) != 0 && cursor > 0) {
          move(cursor, cursor - 1);
        } else {
          cursor = Math.max(0, cursor - 1);
        }
        return true;
      case UiKeys.DOWN:
        if ((event.modifiers() & UiKeys.MOD_ALT) != 0 && cursor >= 0 && cursor < samplers.size() - 1) {
          move(cursor, cursor + 1);
        } else {
          cursor = Math.min(samplers.size() - 1, cursor + 1);
        }
        return true;
      case UiKeys.DELETE:
        if (cursor >= 0 && cursor < samplers.size()) {
          samplerOp(samplers.get(cursor).text("id"), "remove");
        }
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        if (cursor >= 0 && cursor < samplers.size()) {
          samplerOp(samplers.get(cursor).text("id"), "header");
        }
        return true;
      default:
        return delete.key(event);
    }
  }

  private void stopRename(boolean commit) {
    editingName = false;
    rename.focus(false, false);
    if (commit) {
      renameTo(rename.value());
    } else {
      nameFrom = null;
    }
  }

  @Override
  boolean character(int codePoint, int modifiers) {
    if (popover.isOpen()) {
      return popover.character(codePoint, modifiers);
    }
    if (isNaming) {
      naming.focus(true, false);
      return naming.character(codePoint, modifiers);
    }
    if (editingName) {
      return rename.character(codePoint, modifiers);
    }
    if (below("monitor.picker") != null) {
      filter.focus(true, false);
      boolean typed = filter.character(codePoint, modifiers);
      refilter();
      return typed;
    }
    return false;
  }

  @Override
  boolean back() {
    if (popover.isOpen()) {
      popover.close();
      return true;
    }
    if (isNaming || editingName) {
      isNaming = false;
      stopRename(false);
      return true;
    }
    if (below("monitor.picker") != null) {
      closeBelow();
      return true;
    }
    if (delete.confirming()) {
      delete.cancelConfirm();
      return true;
    }
    return false;
  }

  @Override
  void navigate(List<String> rest, Route route) {
    selected = rest.isEmpty() ? selected : rest.get(0);
  }

  @Override
  List<String> rest() {
    return selected == null ? List.of() : List.of(selected);
  }

  @Override
  List<String> crumbs() {
    List<String> out = new ArrayList<>();
    if (selected != null) {
      out.add(selected);
    }
    return out;
  }

  @Override
  public void preview(String id) {
  }

  @Override
  public void commit(String id) {
    if (NEW.equals(id)) {
      isNaming = true;
      naming.value("");
      naming.focus(true, true);
      return;
    }
    selected = id;
    cursor = -1;
    popover.close();
    MenuModel.Tile tile = groupTile(id);
    if (tile != null && groupModel() == null) {
      act(session().open(0, tile.key(), "edit-group"));
    }
  }

  @Override
  public void flip(String id, boolean on) {
  }

  @Override
  boolean deeper() {
    return !isNaming;
  }

  /** The colour menu as a popover: preset swatches, the hex code and the mixer's adjustments. */
  private final class ColorPanel extends Component {
    static final int WIDTH = 168;
    static final int HEIGHT = 112;
    private static final int CELL = 18;
    private final TextField hexField = new TextField("", (String text) -> {
    });
    private final Button use = new Button(Lang.get("react.client.controls.monitor.use"), Glyph.CHECK, this::useColor);
    private final TextFit labels = new TextFit();
    private final String[] adjustText = new String[ADJUST.length];
    private MenuModel model;

    private ColorPanel() {
      hexField.maxLength(7);
      use.primary(true);
      for (int index = 0; index < ADJUST.length; index++) {
        adjustText[index] = Lang.get("react.client.controls.color." + ADJUST[index]);
      }
    }

    void sync(MenuModel next) {
      model = next;
      if (next != null && !hexField.focused()) {
        hexField.value(next.text("custom").toUpperCase(Locale.ROOT));
      }
    }

    private void useColor() {
      MenuModel shown = model;
      if (shown == null) {
        return;
      }
      String text = hexField.value().strip();
      MenuModel.Tile hexTile = shown.first("hex");
      MenuModel.Tile useTile = shown.first("use");
      if (hexTile != null && text.matches("#?[0-9a-fA-F]{6}")
          && !text.equalsIgnoreCase(shown.text("custom"))) {
        act(session().input(2, hexTile.key(), text.startsWith("#") ? text : "#" + text));
      }
      if (useTile != null) {
        act(session().click(2, useTile.key(), "use-color"));
      }
    }

    @Override
    public void render(UiDraw draw, RenderContext context) {
      Theme theme = context.theme();
      if (model == null) {
        loading(draw, context, x, y, w, h);
        return;
      }
      List<MenuModel.Tile> swatches = model.role("swatch");
      int columns = Math.max(1, (w - Tokens.GRID) / (CELL + Tokens.GRID));
      for (int index = 0; index < swatches.size(); index++) {
        int cx = x + Tokens.GRID + (index % columns) * (CELL + Tokens.GRID);
        int cy = y + Tokens.GRID + (index / columns) * (CELL + Tokens.GRID);
        draw.fill(cx, cy, cx + CELL, cy + CELL, argb(swatches.get(index).text("color"), theme.dim()));
        if (inside(context.mouseX(), context.mouseY(), cx, cy, CELL, CELL)) {
          Chrome.outline(draw, cx - 1, cy - 1, CELL + 2, CELL + 2, theme.line());
        }
      }
      int rowsUsed = (swatches.size() + columns - 1) / columns;
      int hexY = y + Tokens.GRID + rowsUsed * (CELL + Tokens.GRID);
      int custom = argb(model.text("custom"), theme.line());
      draw.fill(x + Tokens.GRID, hexY + 2, x + Tokens.GRID + 12, hexY + 14, custom);
      hexField.bounds(x + Tokens.GRID + 16, hexY, w / 2 - Tokens.GRID, Tokens.ROW);
      hexField.render(draw, context);
      use.bounds(x + w / 2 + 16, hexY, w / 2 - 16 - Tokens.GRID, Tokens.ROW);
      use.render(draw, context);
      int adjustY = hexY + Tokens.ROW + Tokens.GRID;
      int cellW = (w - Tokens.GRID) / 3 - Tokens.GRID;
      for (int index = 0; index < ADJUST.length; index++) {
        int ax = x + Tokens.GRID + (index % 3) * (cellW + Tokens.GRID);
        int ay = adjustY + (index / 3) * (Tokens.ROW + 2);
        MenuModel.Tile tile = adjust(index);
        boolean over = inside(context.mouseX(), context.mouseY(), ax, ay, cellW, Tokens.ROW);
        context.skin().button(draw, ax, ay, cellW, Tokens.ROW, theme, ButtonWeight.NORMAL, over ? 1.0F : 0.0F, 0.0F,
            tile == null ? ControlState.DISABLED : ControlState.NORMAL);
        if (tile != null) {
          draw.fill(ax + 3, ay + 4, ax + 7, ay + Tokens.ROW - 4, argb(tile.text("color"), custom));
        }
        draw.text(labels.fit(draw, index, adjustText[index], cellW - 12, UiFont.CAPTION, false), ax + 10,
            Chrome.middle(draw, ay, Tokens.ROW, UiFont.CAPTION), theme.text(), UiFont.CAPTION);
      }
    }

    private MenuModel.Tile adjust(int index) {
      for (MenuModel.Tile tile : model.role("adjust")) {
        if (tile.text("adjust").equals(ADJUST[index]) && tile.has("adjust-color")) {
          return tile;
        }
      }
      return null;
    }

    @Override
    public boolean mouse(UiMouseEvent event) {
      if (model == null) {
        return false;
      }
      if (use.mouse(event)) {
        return true;
      }
      if (hexField.mouse(event)) {
        hexField.focus(true, false);
        return true;
      }
      if (event.action() != UiMouseEvent.Action.PRESS || !contains(event.x(), event.y())) {
        return false;
      }
      List<MenuModel.Tile> swatches = model.role("swatch");
      int columns = Math.max(1, (w - Tokens.GRID) / (CELL + Tokens.GRID));
      for (int index = 0; index < swatches.size(); index++) {
        int cx = x + Tokens.GRID + (index % columns) * (CELL + Tokens.GRID);
        int cy = y + Tokens.GRID + (index / columns) * (CELL + Tokens.GRID);
        if (inside(event.x(), event.y(), cx, cy, CELL, CELL)) {
          act(session().click(2, swatches.get(index).key(), "pick-color"));
          return true;
        }
      }
      int rowsUsed = (swatches.size() + columns - 1) / columns;
      int adjustY = y + Tokens.GRID + rowsUsed * (CELL + Tokens.GRID) + Tokens.ROW + Tokens.GRID;
      int cellW = (w - Tokens.GRID) / 3 - Tokens.GRID;
      for (int index = 0; index < ADJUST.length; index++) {
        int ax = x + Tokens.GRID + (index % 3) * (cellW + Tokens.GRID);
        int ay = adjustY + (index / 3) * (Tokens.ROW + 2);
        MenuModel.Tile tile = adjust(index);
        if (tile != null && inside(event.x(), event.y(), ax, ay, cellW, Tokens.ROW)) {
          act(session().click(2, tile.key(), "adjust-color"));
          return true;
        }
      }
      return true;
    }

    @Override
    public boolean key(UiKeyEvent event) {
      if (hexField.focused() && event.action() != UiKeyEvent.Action.RELEASE
          && (event.key() == UiKeys.ENTER || event.key() == UiKeys.KP_ENTER)) {
        useColor();
        return true;
      }
      return hexField.focused() && hexField.key(event);
    }

    @Override
    public boolean character(int codePoint, int modifiers) {
      if (Character.digit(codePoint, 16) < 0 && codePoint != '#') {
        return true;
      }
      hexField.focus(true, false);
      return hexField.character(codePoint, modifiers);
    }
  }

  /** The sampler ids of the shown group, in order. */
  List<String> samplerIds() {
    List<String> out = new ArrayList<>();
    MenuModel group = groupModel();
    if (group != null) {
      for (MenuModel.Tile tile : group.role("sampler")) {
        out.add(tile.text("id"));
      }
    }
    return out;
  }

  /** The header sampler of the shown group, or null. */
  String headId() {
    MenuModel group = groupModel();
    if (group != null) {
      for (MenuModel.Tile tile : group.role("sampler")) {
        if (tile.data().path("head").asBoolean(false)) {
          return tile.text("id");
        }
      }
    }
    return null;
  }

  /** The sampler ids the open picker offers. */
  List<String> pickerIds() {
    List<String> out = new ArrayList<>();
    MenuModel pick = below("monitor.picker");
    if (pick != null) {
      for (MenuModel.Tile tile : pick.role("sampler")) {
        out.add(tile.text("id"));
      }
    }
    return out;
  }

  /** The tiles of the open colour menu, for scripted checks. */
  List<JsonNode> swatches() {
    MenuModel model = below("monitor.color");
    List<JsonNode> out = new ArrayList<>();
    if (model != null) {
      for (MenuModel.Tile tile : model.role("swatch")) {
        out.add(tile.data());
      }
    }
    return out;
  }
}
