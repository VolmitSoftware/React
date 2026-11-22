package art.arcane.react.client.screen.menu;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.controls.MenuModel;
import art.arcane.react.client.screen.operate.Paint;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** {@code settings.index}: a filterable list of modules or config sections, each with its on switch where it has one. */
final class EntryListView extends MenuView {
  private static final int ROW_H = 20;
  private static final int FILTER_W = 150;

  private final Draft filter = new Draft(Draft.Kind.TEXT, 48);
  private final String filterText = Lang.get("react.client.menu.filter");
  private final String emptyText = Lang.get("react.client.menu.empty");
  private final List<MenuModel.Tile> entries = new ArrayList<>();
  private final List<MenuModel.Tile> shown = new ArrayList<>();
  private String shownFor;
  private String summary = "";
  private boolean toggles;

  @Override
  void refresh(MenuScreen menu, boolean same) {
    if (!same) {
      filter.reset("", true);
    }
    entries.clear();
    int on = 0;
    toggles = false;
    for (MenuModel.Tile tile : model.role("entry")) {
      entries.add(tile);
      if (tile.has("toggle")) {
        toggles = true;
        if (tile.data().path("on").asBoolean(false)) {
          on++;
        }
      }
    }
    summary = toggles ? Lang.get("react.client.menu.on.count", on, entries.size()) : Integer.toString(entries.size());
    shownFor = null;
  }

  private void filterRows() {
    if (filter.text() == shownFor) {
      return;
    }
    shownFor = filter.text();
    String query = shownFor.strip().toLowerCase(Locale.ROOT);
    shown.clear();
    for (MenuModel.Tile tile : entries) {
      if (query.isEmpty() || tile.label().toLowerCase(Locale.ROOT).contains(query)
          || tile.text("group").toLowerCase(Locale.ROOT).contains(query)) {
        shown.add(tile);
      }
    }
  }

  @Override
  void render(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int h) {
    Theme theme = context.theme();
    filterRows();
    int barH = 14;
    caption(draw, theme, summary, x, y + 3);
    int filterW = Math.min(FILTER_W, w / 2);
    draw.glyph(Glyph.SEARCH, x + w - filterW - 12, y + 3, 8, theme.sub());
    menu.input(draw, x + w - filterW, y, filterW, barH, filter, filterText);
    int top = y + barH + 6;
    int gap = context.style() == Style.SLAB ? 2 : 0;
    rowStep = ROW_H + gap;
    list(x, top, w, y + h - top, shown.size() * rowStep);
    if (shown.isEmpty()) {
      String text = entries.isEmpty() ? emptyText : Lang.get("react.client.menu.nomatch");
      draw.text(text, x + (w - draw.textWidth(text, UiFont.BODY)) / 2, top + 24, theme.sub(), UiFont.BODY);
      return;
    }
    int groupX = x + w * 52 / 100;
    draw.pushScissor(x, top, x + w, y + h);
    for (int index = 0; index < shown.size(); index++) {
      int ry = top + index * rowStep - scroll;
      if (ry + ROW_H < top || ry > y + h) {
        continue;
      }
      row(menu, draw, context, shown.get(index), x, ry, w - 4, groupX);
    }
    draw.popScissor();
    scrollbar(draw, theme);
  }

  private void row(MenuScreen menu, UiDraw draw, RenderContext context, MenuModel.Tile tile, int x, int y, int w,
                   int groupX) {
    Theme theme = context.theme();
    boolean hover = hover(context, x, y, w, ROW_H);
    rowBack(draw, context, x, y, w, ROW_H, hover, false);
    menu.opArea(x, y, w - 46, ROW_H, tile, "open");
    draw.item(tile.icon(), x + 3, y + (ROW_H - ICON) / 2, ICON);
    int textY = textY(draw, y, ROW_H, UiFont.BODY);
    int labelRight = tile.text("group").isEmpty() ? x + w - 50 : groupX - 6;
    draw.text(fit.fit(draw, tile.label(), labelRight - (x + 24), UiFont.BODY, false, context.style()), x + 24, textY,
        hover ? theme.line() : theme.text(), UiFont.BODY);
    if (!tile.text("group").isEmpty()) {
      draw.text(fitSub.fit(draw, tile.text("group"), x + w - 56 - groupX, UiFont.CAPTION, false, context.style()), groupX,
          textY(draw, y, ROW_H, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    }
    int chevronX = x + w - 12;
    draw.glyph(Glyph.EXPAND, chevronX, y + (ROW_H - 8) / 2, 8, hover ? theme.line() : theme.dim());
    if (tile.has("toggle")) {
      boolean on = tile.data().path("on").asBoolean(false);
      boolean active = tile.data().path("active").asBoolean(false);
      int switchX = chevronX - 8 - Paint.SWITCH_W;
      menu.toggle(draw, switchX, y + (ROW_H - Paint.SWITCH_H) / 2, on, tile, "toggle");
      int dot = switchX - 8;
      draw.fill(dot, y + ROW_H / 2 - 2, dot + 4, y + ROW_H / 2 + 2, active ? Tokens.GOOD : theme.dim());
    }
  }

}
