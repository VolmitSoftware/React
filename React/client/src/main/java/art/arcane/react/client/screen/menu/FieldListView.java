package art.arcane.react.client.screen.menu;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.controls.MenuModel;
import art.arcane.react.client.screen.operate.Paint;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code settings.fields}: one row per setting with the editor its type takes, the way the Controls tab edits knobs:
 * switches, steppers with a typed value, text, option pickers, and sections that open deeper.
 */
final class FieldListView extends MenuView {
  static final int STEP_DOWN = 1;
  static final int STEP_UP = 2;
  static final int PICK = 3;
  static final int OPTION = 4;
  static final int DISMISS = 5;
  private static final int ROW_H = 20;
  private static final int STEP_W = 14;
  private static final int OPTION_H = 14;

  private final String emptyText = Lang.get("react.client.menu.empty");
  private final String changeText = Lang.get("react.client.menu.change");
  private final List<MenuModel.Tile> fields = new ArrayList<>();
  private final Map<String, Draft> drafts = new HashMap<>();
  private final Map<Draft, MenuModel.Tile> owners = new HashMap<>();
  private final List<String> options = new ArrayList<>();
  private MenuModel.Tile picking;

  @Override
  void refresh(MenuScreen menu, boolean same) {
    if (!same) {
      drafts.clear();
    }
    owners.clear();
    fields.clear();
    picking = null;
    for (MenuModel.Tile tile : model.role("field")) {
      fields.add(tile);
      Draft.Kind kind = draftKind(tile.text("kind"));
      if (kind != null) {
        Draft draft = drafts.computeIfAbsent(tile.key(), (String key) -> new Draft(kind, Draft.MAX_LENGTH));
        draft.reset(tile.text("value"), false);
        owners.put(draft, tile);
      }
    }
  }

  private static Draft.Kind draftKind(String kind) {
    switch (kind) {
      case "integer":
        return Draft.Kind.INTEGER;
      case "decimal":
        return Draft.Kind.DECIMAL;
      case "text":
        return Draft.Kind.TEXT;
      default:
        return null;
    }
  }

  @Override
  void render(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int h) {
    Theme theme = context.theme();
    int gap = context.style() == Style.SLAB ? 2 : 0;
    rowStep = ROW_H + gap;
    list(x, y, w, h, fields.size() * rowStep);
    if (fields.isEmpty()) {
      draw.text(emptyText, x + (w - draw.textWidth(emptyText, UiFont.BODY)) / 2, y + 24, theme.sub(), UiFont.BODY);
      return;
    }
    int editorW = Math.max(110, Math.min(190, w * 42 / 100));
    int pickY = 0;
    int pickX = 0;
    draw.pushScissor(x, y, x + w, y + h);
    for (int index = 0; index < fields.size(); index++) {
      int ry = y + index * rowStep - scroll;
      if (ry + ROW_H < y || ry > y + h) {
        continue;
      }
      MenuModel.Tile tile = fields.get(index);
      int editorX = x + w - 6 - editorW;
      row(menu, draw, context, tile, x, ry, w - 4, editorX - 4, editorW);
      if (tile == picking) {
        pickX = editorX - 4 + STEP_W;
        pickY = ry + ROW_H;
      }
    }
    draw.popScissor();
    scrollbar(draw, theme);
    if (picking != null) {
      options(menu, draw, context, x, y, w, h, pickX, pickY, editorW - 2 * STEP_W);
    }
  }

  private void row(MenuScreen menu, UiDraw draw, RenderContext context, MenuModel.Tile tile, int x, int y, int w,
                   int editorX, int editorW) {
    Theme theme = context.theme();
    String kind = tile.text("kind");
    boolean section = kind.equals("section");
    boolean hover = hover(context, x, y, w, ROW_H);
    rowBack(draw, context, x, y, w, ROW_H, section && hover, false);
    Draft draft = drafts.get(tile.key());
    boolean dirty = draft != null && draft.dirty();
    int pad = context.style() == Style.SLAB ? 4 : 0;
    if (dirty) {
      draw.fill(x + pad, y + ROW_H / 2 - 2, x + pad + 3, y + ROW_H / 2 + 1, theme.line());
    }
    int textY = textY(draw, y, ROW_H, UiFont.BODY);
    int labelX = x + pad + 6;
    if (section) {
      draw.glyph(Glyph.CONFIG, labelX, y + (ROW_H - 8) / 2, 8, theme.sub());
      labelX += 12;
    }
    String label = fit.fit(draw, tile.label(), editorX - labelX - 10, UiFont.BODY, section, context.style());
    draw.text(label, labelX, textY, section ? theme.text() : dirty ? theme.line() : theme.text(), UiFont.BODY, section);
    if (context.style() == Style.WIRE && !section) {
      Paint.leader(draw, theme, labelX + draw.textWidth(label, UiFont.BODY) + 4, editorX - 4,
          textY + draw.lineHeight(UiFont.BODY) - 2);
    }
    int ey = y + 3;
    int eh = ROW_H - 6;
    int right = editorX + editorW;
    switch (kind) {
      case "bool":
        menu.toggle(draw, right - Paint.SWITCH_W, y + (ROW_H - Paint.SWITCH_H) / 2, tile.data().path("on").asBoolean(false),
            tile, "apply");
        break;
      case "integer":
      case "decimal":
        menu.viewButton(draw, editorX, ey, STEP_W, eh, "", Glyph.MINUS, STEP_DOWN, tile.index(), false, false);
        menu.input(draw, editorX + STEP_W + 2, ey, editorW - 2 * STEP_W - 4, eh, draft, "");
        menu.viewButton(draw, right - STEP_W, ey, STEP_W, eh, "", Glyph.PLUS, STEP_UP, tile.index(), false, false);
        break;
      case "text":
        menu.input(draw, editorX, ey, editorW, eh, draft, "");
        break;
      case "enum": {
        menu.opButton(draw, editorX, ey, STEP_W, eh, "", Glyph.BACK, tile, "previous", false);
        int valueX = editorX + STEP_W + 2;
        int valueW = editorW - 2 * STEP_W - 4;
        boolean open = tile == picking;
        boolean over = hover(context, valueX, ey, valueW, eh);
        draw.fill(valueX, ey, valueX + valueW, ey + eh, open ? theme.dim() : over ? theme.faint() : 0);
        draw.hairlineH(valueX, valueX + valueW, ey + eh - 1, open || over ? theme.line() : theme.dim());
        String value = fitValue.fit(draw, tile.text("value"), valueW - 14, UiFont.BODY, true, context.style());
        draw.text(value, valueX + (valueW - 10 - draw.textWidth(value, UiFont.BODY, true)) / 2, textY(draw, ey, eh, UiFont.BODY),
            theme.text(), UiFont.BODY, true);
        draw.glyph(Glyph.COLLAPSE, valueX + valueW - 10, ey + (eh - 7) / 2, 7, theme.sub());
        menu.viewArea(valueX, ey, valueW, eh, PICK, tile.index());
        menu.opButton(draw, right - STEP_W, ey, STEP_W, eh, "", Glyph.EXPAND, tile, "next", false);
        break;
      }
      case "language": {
        String value = fitValue.fit(draw, tile.text("value"), editorW - width(draw, changeText, true) - 6, UiFont.BODY,
            false, context.style());
        draw.text(value, editorX, textY, theme.text(), UiFont.BODY);
        int buttonW = width(draw, changeText, true);
        menu.opButton(draw, right - buttonW, ey, buttonW, eh, changeText, Glyph.WORLD, tile, "language", false);
        break;
      }
      case "section": {
        menu.opArea(x, y, w, ROW_H, tile, tile.has("open") ? "open" : "none");
        JsonNode count = tile.data().path("count");
        String shown = count.isNumber() ? Integer.toString(count.asInt()) : Tokens.MISSING;
        right(draw, shown, right - 14, textY, theme.sub(), UiFont.BODY, false);
        draw.glyph(Glyph.EXPAND, right - 9, y + (ROW_H - 8) / 2, 8, hover ? theme.line() : theme.dim());
        break;
      }
      default:
        right(draw, fitValue.fit(draw, tile.text("value"), editorW, UiFont.BODY, false, context.style()), right, textY,
            theme.sub(), UiFont.BODY, false);
        break;
    }
  }

  private void options(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int h, int px, int py,
                       int pw) {
    Theme theme = context.theme();
    menu.viewArea(x, y, w, h, DISMISS, 0);
    int ph = options.size() * OPTION_H + 4;
    if (py + ph > y + h) {
      py = Math.max(y, py - ROW_H - ph + 3);
    }
    int width = Math.max(pw, 60);
    draw.fill(px, py, px + width, py + ph, theme.panel() | 0xFF000000);
    Chrome.outline(draw, px, py, width, ph, theme.dim());
    String current = picking.text("value");
    for (int index = 0; index < options.size(); index++) {
      int oy = py + 2 + index * OPTION_H;
      String option = options.get(index);
      boolean selected = option.equals(current);
      boolean over = hover(context, px, oy, width, OPTION_H);
      if (selected || over) {
        draw.fill(px + 1, oy, px + width - 1, oy + OPTION_H, selected ? theme.dim() : theme.faint());
      }
      draw.text(fitValue.fit(draw, option, width - 10, UiFont.BODY, selected, context.style()), px + 5,
          textY(draw, oy, OPTION_H, UiFont.BODY), selected ? theme.line() : theme.text(), UiFont.BODY, selected);
      menu.viewArea(px, oy, width, OPTION_H, OPTION, index);
    }
  }

  @Override
  void act(MenuScreen menu, int code, int arg) {
    if (code == OPTION) {
      if (picking != null && arg >= 0 && arg < options.size() && !options.get(arg).equals(picking.text("value"))) {
        menu.send(picking, options.get(arg));
      }
      picking = null;
      return;
    }
    if (code == DISMISS) {
      picking = null;
      return;
    }
    if (arg < 0 || arg >= model.tiles.size()) {
      return;
    }
    MenuModel.Tile tile = model.tiles.get(arg);
    if (code == PICK) {
      picking = picking == tile ? null : tile;
      options.clear();
      for (JsonNode option : tile.data().path("options")) {
        options.add(option.asText(""));
      }
      return;
    }
    Draft draft = drafts.get(tile.key());
    if (draft != null && (code == STEP_DOWN || code == STEP_UP)) {
      String next = draft.stepped(code == STEP_UP ? 1 : -1);
      if (!next.equals(draft.text())) {
        draft.set(next);
        submit(menu, draft);
      }
    }
  }

  @Override
  Draft draft(MenuModel.Tile tile) {
    return drafts.get(tile.key());
  }

  @Override
  void submit(MenuScreen menu, Draft draft) {
    MenuModel.Tile tile = owners.get(draft);
    if (tile != null && draft.valid() && draft.dirty()) {
      menu.send(tile, draft.text().strip());
      draft.commit();
    }
  }
}
