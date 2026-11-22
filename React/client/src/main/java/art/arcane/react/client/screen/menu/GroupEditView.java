package art.arcane.react.client.screen.menu;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.controls.MenuModel;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiState;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * {@code monitor.group}: the group's samplers with the header picked by radio and each moved or removed by its own
 * button, beside a live preview of the group and its name, colour and delete controls.
 */
final class GroupEditView extends MenuView {
  static final int RENAME = 1;
  private static final int ROW_H = 22;
  private static final int SMALL = 14;

  private final String samplersText = Lang.get("react.client.menu.samplers");
  private final String headerText = Lang.get("react.client.menu.header");
  private final String previewText = Lang.get("react.client.menu.preview");
  private final String nameText = Lang.get("react.client.menu.group.name");
  private final String colorText = Lang.get("react.client.menu.color");
  private final String changeText = Lang.get("react.client.menu.change");
  private final String renameText = Lang.get("react.client.menu.rename");
  private final String addText = Lang.get("react.client.menu.sampler.add");
  private final String deleteText = Lang.get("react.client.menu.group.delete");
  private final String emptyText = Lang.get("react.client.menu.group.empty");
  private final Draft name = new Draft(Draft.Kind.TEXT, 32);
  private final GroupPreview preview = new GroupPreview();
  private final List<MenuModel.Tile> rows = new ArrayList<>();
  private final List<GroupPreview.Sampler> ordered = new ArrayList<>();
  private final Set<String> samplers = new LinkedHashSet<>();
  private MenuModel.Tile rename;
  private MenuModel.Tile color;
  private MenuModel.Tile add;
  private MenuModel.Tile delete;
  private MenuScreen.Ask deleteAsk;
  private String head = "";
  private String hexText = "";
  private int argb;

  @Override
  void refresh(MenuScreen menu, boolean same) {
    rows.clear();
    ordered.clear();
    samplers.clear();
    head = "";
    for (MenuModel.Tile tile : model.role("sampler")) {
      rows.add(tile);
      String id = tile.text("id");
      samplers.add(id);
      ordered.add(new GroupPreview.Sampler(id, tile.text("name"), tile.text("value")));
      if (tile.data().path("head").asBoolean(false)) {
        head = id;
      }
    }
    rename = model.first("rename");
    color = model.first("color");
    add = model.first("add");
    delete = model.first("delete");
    deleteAsk = new MenuScreen.Ask(delete, "delete-group", Lang.get("react.client.menu.group.delete.confirm", model.text("group")),
        deleteText);
    name.reset(rename == null ? model.text("group") : rename.text("value"), !same);
    argb = GroupPreview.argb(model.text("color"), 0xFFFFFFFF);
    hexText = model.text("color").toUpperCase(Locale.ROOT);
    preview.group(model.text("group"), ordered, head);
  }

  @Override
  Set<String> samplers() {
    return samplers;
  }

  @Override
  void render(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int h) {
    Theme theme = context.theme();
    int sideW = Math.max(130, Math.min(180, w * 36 / 100));
    int mainW = w - sideW - 2 * Tokens.GUTTER;
    caption(draw, theme, samplersText, x, y);
    int addH = 16;
    int top = y + 12;
    int bottom = y + h - addH - 6;
    int gap = context.style() == Style.SLAB ? 2 : 0;
    rowStep = ROW_H + gap;
    list(x, top, mainW, bottom - top, rows.size() * rowStep);
    if (rows.isEmpty()) {
      draw.text(emptyText, x + (mainW - draw.textWidth(emptyText, UiFont.BODY)) / 2, top + 24, theme.sub(), UiFont.BODY);
    }
    draw.pushScissor(x, top, x + mainW, bottom);
    for (int index = 0; index < rows.size(); index++) {
      int ry = top + index * rowStep - scroll;
      if (ry + ROW_H < top || ry > bottom) {
        continue;
      }
      row(menu, draw, context, rows.get(index), index, x, ry, mainW - 4);
    }
    draw.popScissor();
    scrollbar(draw, theme);
    menu.opButton(draw, x, y + h - addH, width(draw, addText, true) + 8, addH, addText, Glyph.PLUS, add, "add-sampler",
        true);

    int divider = x + mainW + Tokens.GUTTER;
    draw.hairlineV(divider, y, y + h, theme.faint());
    int sx = divider + Tokens.GUTTER;
    int sy = y;
    caption(draw, theme, previewText, sx, sy);
    sy += 12;
    preview.render(menu, draw, context, sx, sy, sideW, argb);
    sy += preview.height() + 10;

    caption(draw, theme, nameText, sx, sy);
    sy += 11;
    int renameW = width(draw, renameText, false);
    boolean dirty = name.dirty();
    menu.input(draw, sx, sy, dirty ? sideW - renameW - 4 : sideW, 16, name, nameText);
    if (dirty) {
      menu.viewButton(draw, sx + sideW - renameW, sy, renameW, 16, renameText, null, RENAME, 0, false, true);
    }
    sy += 16 + 10;

    caption(draw, theme, colorText, sx, sy);
    sy += 11;
    draw.fill(sx, sy, sx + 16, sy + 16, argb);
    Chrome.outline(draw, sx, sy, 16, 16, theme.dim());
    draw.text(hexText, sx + 22, textY(draw, sy, 16, UiFont.BODY),
        theme.text(), UiFont.BODY);
    int changeW = width(draw, changeText, false);
    menu.opButton(draw, sx + sideW - changeW, sy, changeW, 16, changeText, null, color, "recolor-group", false);

    int deleteW = width(draw, deleteText, true);
    int dy = y + h - 16;
    boolean enabled = delete != null && delete.has("delete-group");
    UiState state = !enabled ? UiState.DISABLED : hover(context, sx, dy, deleteW, 16) ? UiState.HOVER : UiState.IDLE;
    context.skin().button(draw, sx, dy, deleteW, 16, theme, "", null, state, state == UiState.HOVER ? 1.0F : 0.0F, false);
    draw.glyph(Glyph.DELETE, sx + 6, dy + 4, 8, Tokens.BAD);
    draw.text(deleteText, sx + 17, textY(draw, dy, 16, UiFont.BODY), Tokens.BAD, UiFont.BODY, true);
    menu.askArea(sx, dy, deleteW, 16, deleteAsk);
  }

  private void row(MenuScreen menu, UiDraw draw, RenderContext context, MenuModel.Tile tile, int index, int x, int y,
                   int w) {
    Theme theme = context.theme();
    boolean isHead = tile.data().path("head").asBoolean(false);
    boolean hover = hover(context, x, y, w, ROW_H);
    rowBack(draw, context, x, y, w, ROW_H, hover, false);
    int radioX = x + 3;
    int radioY = y + (ROW_H - 9) / 2;
    boolean radioHover = hover(context, radioX - 2, y, 13, ROW_H);
    Chrome.outline(draw, radioX, radioY, 9, 9, isHead ? argb : radioHover ? theme.line() : theme.sub());
    if (isHead) {
      draw.fill(radioX + 2, radioY + 2, radioX + 7, radioY + 7, argb);
    }
    menu.opArea(radioX - 2, y, 13, ROW_H, tile, "header");
    draw.item(tile.icon(), x + 18, y + (ROW_H - ICON) / 2, ICON);
    int buttonsW = 3 * (SMALL + 2);
    int valueRight = x + w - buttonsW - 6;
    String value = menu.value(tile.text("id"), tile.text("value"));
    int valueW = draw.textWidth(value, UiFont.BODY, true);
    int textY = textY(draw, y, ROW_H, UiFont.BODY);
    draw.text(value, valueRight - valueW, textY, isHead ? argb : theme.text(), UiFont.BODY, true);
    int tagW = isHead ? draw.textWidth(headerText, UiFont.CAPTION, true) + 6 : 0;
    String label = fit.fit(draw, tile.text("name"), valueRight - valueW - 8 - tagW - (x + 38), UiFont.BODY, false,
        context.style());
    draw.text(label, x + 38, textY, theme.text(), UiFont.BODY);
    if (isHead) {
      draw.text(headerText, x + 38 + draw.textWidth(label, UiFont.BODY) + 6, textY(draw, y, ROW_H, UiFont.CAPTION) + 1,
          theme.sub(), UiFont.CAPTION, true);
    }
    int bx = x + w - buttonsW;
    int by = y + (ROW_H - SMALL) / 2;
    arrow(menu, draw, context, bx, by, tile, "up", index > 0, true);
    arrow(menu, draw, context, bx + SMALL + 2, by, tile, "down", index < rows.size() - 1, false);
    menu.opButton(draw, bx + 2 * (SMALL + 2), by, SMALL, SMALL, "", Glyph.DELETE, tile, "remove", false);
  }

  private void arrow(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, MenuModel.Tile tile, String op,
                     boolean enabled, boolean up) {
    Theme theme = context.theme();
    if (enabled) {
      menu.opButton(draw, x, y, SMALL, SMALL, "", null, tile, op, false);
    } else {
      context.skin().button(draw, x, y, SMALL, SMALL, theme, "", null, UiState.DISABLED, 0.0F, false);
    }
    int color = enabled ? hover(context, x, y, SMALL, SMALL) ? theme.line() : theme.text() : theme.dim();
    int cx = x + SMALL / 2;
    int top = y + 5;
    for (int step = 0; step < 4; step++) {
      int row = up ? top + step : top + 3 - step;
      draw.fill(cx - step - 1, row, cx + step, row + 1, color);
    }
  }

  @Override
  void act(MenuScreen menu, int code, int arg) {
    if (code == RENAME) {
      submit(menu, name);
    }
  }

  @Override
  Draft draft(MenuModel.Tile tile) {
    return tile == rename ? name : null;
  }

  @Override
  void submit(MenuScreen menu, Draft draft) {
    if (draft == name && rename != null && name.dirty() && !name.text().isBlank()) {
      menu.send(rename, name.text().strip());
      name.commit();
    }
  }
}
