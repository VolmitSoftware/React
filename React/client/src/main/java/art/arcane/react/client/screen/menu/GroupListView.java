package art.arcane.react.client.screen.menu;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.controls.MenuModel;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** {@code monitor.groups}: one card per monitor group with its live values, and a card that names a new group. */
final class GroupListView extends MenuView {
  static final int NEW = 1;
  static final int CREATE = 2;
  private static final int CARD_H = 70;
  private static final int CELLS = 3;

  private final String newText = Lang.get("react.client.menu.group.new");
  private final String nameText = Lang.get("react.client.menu.group.name");
  private final String createText = Lang.get("react.client.menu.group.create");
  private final Draft name = new Draft(Draft.Kind.TEXT, 32);
  private final List<MenuModel.Tile> groups = new ArrayList<>();
  private final List<String> counts = new ArrayList<>();
  private final Set<String> samplers = new LinkedHashSet<>();
  private MenuModel.Tile create;
  private boolean naming;

  @Override
  void refresh(MenuScreen menu, boolean same) {
    groups.clear();
    counts.clear();
    samplers.clear();
    for (MenuModel.Tile tile : model.role("group")) {
      groups.add(tile);
      int count = 0;
      for (JsonNode sampler : tile.data().path("samplers")) {
        samplers.add(sampler.path("id").asText(""));
        count++;
      }
      counts.add(Lang.get("react.client.menu.group.samplers", count));
    }
    create = model.first("create");
    if (!same) {
      naming = false;
      name.reset("", true);
    }
  }

  @Override
  Set<String> samplers() {
    return samplers;
  }

  @Override
  void render(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int h) {
    Theme theme = context.theme();
    int gap = context.style() == Style.STRIP ? 2 : 4;
    int columns = w >= 340 ? 2 : 1;
    int cardW = (w - 4 - gap * (columns - 1)) / columns;
    int cards = groups.size() + 1;
    rowStep = CARD_H + gap;
    list(x, y, w, h, ((cards + columns - 1) / columns) * rowStep);
    draw.pushScissor(x, y, x + w, y + h);
    for (int index = 0; index < cards; index++) {
      int cx = x + (index % columns) * (cardW + gap);
      int cy = y + (index / columns) * rowStep - scroll;
      if (cy + CARD_H < y || cy > y + h) {
        continue;
      }
      if (index < groups.size()) {
        card(menu, draw, context, groups.get(index), counts.get(index), cx, cy, cardW);
      } else {
        newCard(menu, draw, context, cx, cy, cardW);
      }
    }
    draw.popScissor();
    scrollbar(draw, theme);
  }

  private void card(MenuScreen menu, UiDraw draw, RenderContext context, MenuModel.Tile tile, String count, int x, int y,
                    int w) {
    Theme theme = context.theme();
    boolean hover = hover(context, x, y, w, CARD_H);
    rowBack(draw, context, x, y, w, CARD_H, hover, false);
    if (context.style() == Style.WIRE) {
      Chrome.outline(draw, x, y, w, CARD_H, hover ? theme.sub() : theme.faint());
    }
    int color = GroupPreview.argb(tile.text("color"), theme.line());
    draw.fill(x, y, x + 3, y + CARD_H, color);
    int pad = 9;
    int countW = draw.textWidth(count, UiFont.CAPTION);
    draw.text(fit.fit(draw, tile.text("name"), w - 2 * pad - countW - 16, UiFont.BODY, true, context.style()), x + pad, y + 6,
        theme.text(), UiFont.BODY, true);
    right(draw, count, x + w - 18, y + 7, theme.sub(), UiFont.CAPTION, false);
    draw.glyph(Glyph.EXPAND, x + w - 13, y + 6, 8, hover ? theme.line() : theme.dim());
    String head = tile.text("head");
    JsonNode headNode = null;
    for (JsonNode sampler : tile.data().path("samplers")) {
      if (sampler.path("id").asText("").equals(head)) {
        headNode = sampler;
      }
    }
    int valueY = y + 20;
    if (headNode == null) {
      draw.text(menu.value("", ""), x + pad, valueY, theme.dim(), UiFont.TITLE, false);
    } else {
      String value = menu.value(head, headNode.path("value").asText(""));
      draw.text(value, x + pad, valueY, color, UiFont.TITLE, true);
      int valueW = draw.textWidth(value, UiFont.TITLE, true);
      draw.text(fitSub.fit(draw, headNode.path("name").asText(""), w - 2 * pad - valueW - 6, UiFont.CAPTION, false,
          context.style()), x + pad + valueW + 6, valueY + UiFont.TITLE.size() - UiFont.CAPTION.size(), theme.sub(),
          UiFont.CAPTION);
    }
    int cellW = (w - 2 * pad - (CELLS - 1) * 8) / CELLS;
    int cellY = y + CARD_H - 23;
    int cell = 0;
    for (JsonNode sampler : tile.data().path("samplers")) {
      String id = sampler.path("id").asText("");
      if (id.equals(head) || cell >= CELLS) {
        continue;
      }
      int cx = x + pad + cell * (cellW + 8);
      draw.hairlineH(cx, cx + cellW, cellY - 3, theme.faint());
      draw.text(fitSub.fit(draw, sampler.path("name").asText(""), cellW, UiFont.CAPTION, false, context.style()), cx, cellY,
          theme.sub(), UiFont.CAPTION);
      draw.text(fitValue.fit(draw, menu.value(id, sampler.path("value").asText("")), cellW, UiFont.CAPTION, true,
          context.style()), cx, cellY + 10, theme.text(), UiFont.CAPTION, true);
      cell++;
    }
    menu.opArea(x, y, w, CARD_H, tile, "edit-group");
  }

  private void newCard(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w) {
    Theme theme = context.theme();
    if (create == null) {
      return;
    }
    if (!naming) {
      boolean hover = hover(context, x, y, w, CARD_H);
      for (int dx = x; dx < x + w; dx += 4) {
        draw.fill(dx, y, Math.min(dx + 2, x + w), y + 1, hover ? theme.line() : theme.dim());
        draw.fill(dx, y + CARD_H - 1, Math.min(dx + 2, x + w), y + CARD_H, hover ? theme.line() : theme.dim());
      }
      for (int dy = y; dy < y + CARD_H; dy += 4) {
        draw.fill(x, dy, x + 1, Math.min(dy + 2, y + CARD_H), hover ? theme.line() : theme.dim());
        draw.fill(x + w - 1, dy, x + w, Math.min(dy + 2, y + CARD_H), hover ? theme.line() : theme.dim());
      }
      int labelW = draw.textWidth(newText, UiFont.BODY, true) + 12;
      int lx = x + (w - labelW) / 2;
      int ly = y + (CARD_H - 9) / 2;
      draw.glyph(Glyph.PLUS, lx, ly, 8, hover ? theme.line() : theme.sub());
      draw.text(newText, lx + 12, ly, hover ? theme.line() : theme.text(), UiFont.BODY, true);
      menu.viewArea(x, y, w, CARD_H, NEW, 0);
      return;
    }
    rowBack(draw, context, x, y, w, CARD_H, false, false);
    Chrome.outline(draw, x, y, w, CARD_H, theme.line());
    int pad = 9;
    caption(draw, theme, nameText, x + pad, y + 6);
    int buttonW = width(draw, createText, true);
    menu.input(draw, x + pad, y + 20, w - 2 * pad - buttonW - 6, 16, name, nameText);
    menu.viewButton(draw, x + w - pad - buttonW, y + 20, buttonW, 16, createText, Glyph.CHECK, CREATE, 0, false, true);
  }

  @Override
  void act(MenuScreen menu, int code, int arg) {
    if (code == NEW) {
      naming = true;
      menu.edit(name);
    } else if (code == CREATE) {
      submit(menu, name);
    }
  }

  @Override
  Draft draft(MenuModel.Tile tile) {
    return tile == create ? name : null;
  }

  @Override
  void submit(MenuScreen menu, Draft draft) {
    if (draft == name && create != null && !name.text().isBlank()) {
      menu.send(create, name.text().strip());
      name.commit();
    }
  }
}
