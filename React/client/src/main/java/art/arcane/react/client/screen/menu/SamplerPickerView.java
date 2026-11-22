package art.arcane.react.client.screen.menu;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.controls.MenuModel;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * {@code monitor.picker}: every sampler the group can add, searched by name and narrowed by category, each added with
 * its own button. Values are live for the rows on screen.
 */
final class SamplerPickerView extends MenuView {
  static final int CATEGORY = 1;
  private static final int ROW_H = 20;
  private static final int RAIL_ROW = 18;

  private final Draft search = new Draft(Draft.Kind.TEXT, 48);
  private final String searchText = Lang.get("react.client.menu.search");
  private final String allText = Lang.get("react.client.menu.all");
  private final String addText = Lang.get("react.client.menu.add");
  private final String noMatchText = Lang.get("react.client.menu.nomatch");
  private final List<MenuModel.Tile> all = new ArrayList<>();
  private final List<MenuModel.Tile> shown = new ArrayList<>();
  private final List<String> categories = new ArrayList<>();
  private final List<String> categoryCounts = new ArrayList<>();
  private final Set<String> visible = new LinkedHashSet<>();
  private String category = "";
  private String shownFor;
  private String shownCategory;
  private int firstVisible = -1;
  private int lastVisible = -1;
  private MenuScreen menu;

  @Override
  void refresh(MenuScreen screen, boolean same) {
    menu = screen;
    all.clear();
    Map<String, Integer> counts = new LinkedHashMap<>();
    for (MenuModel.Tile tile : model.role("sampler")) {
      all.add(tile);
      counts.merge(tile.text("group"), 1, Integer::sum);
    }
    categories.clear();
    categoryCounts.clear();
    categories.add("");
    categoryCounts.add(Integer.toString(all.size()));
    for (Map.Entry<String, Integer> entry : counts.entrySet()) {
      categories.add(entry.getKey());
      categoryCounts.add(Integer.toString(entry.getValue()));
    }
    if (!same) {
      search.reset("", true);
      category = "";
    }
    shownFor = null;
    firstVisible = -1;
  }

  @Override
  Set<String> samplers() {
    return visible;
  }

  private void filter() {
    if (search.text() == shownFor && category.equals(shownCategory)) {
      return;
    }
    shownFor = search.text();
    shownCategory = category;
    String query = shownFor.strip().toLowerCase(Locale.ROOT);
    shown.clear();
    for (MenuModel.Tile tile : all) {
      if (!category.isEmpty() && !tile.text("group").equals(category)) {
        continue;
      }
      if (query.isEmpty() || tile.text("name").toLowerCase(Locale.ROOT).contains(query)
          || tile.text("id").toLowerCase(Locale.ROOT).contains(query)) {
        shown.add(tile);
      }
    }
    scroll = 0;
    firstVisible = -1;
  }

  @Override
  void render(MenuScreen screen, UiDraw draw, RenderContext context, int x, int y, int w, int h) {
    Theme theme = context.theme();
    filter();
    int railW = Math.max(110, Math.min(150, w * 30 / 100));
    int gap = context.style() == Style.SLAB ? 2 : 0;
    int railRow = Math.max(12, Math.min(RAIL_ROW, h / Math.max(1, categories.size()) - gap));
    for (int index = 0; index < categories.size(); index++) {
      int ry = y + index * (railRow + gap);
      if (ry + railRow > y + h) {
        break;
      }
      String key = categories.get(index);
      boolean selected = key.equals(category);
      boolean over = hover(context, x, ry, railW, railRow);
      rowBack(draw, context, x, ry, railW, railRow, over, selected);
      String label = key.isEmpty() ? allText : key;
      String count = categoryCounts.get(index);
      int countW = draw.textWidth(count, UiFont.CAPTION);
      draw.text(fit.fit(draw, label, railW - countW - 16, UiFont.BODY, selected, context.style()), x + 6,
          textY(draw, ry, railRow, UiFont.BODY), selected ? theme.line() : theme.text(), UiFont.BODY, selected);
      right(draw, count, x + railW - 5, textY(draw, ry, railRow, UiFont.CAPTION), theme.sub(), UiFont.CAPTION, false);
      screen.viewArea(x, ry, railW, railRow, CATEGORY, index);
    }
    int lx = x + railW + Tokens.GUTTER;
    int lw = w - railW - Tokens.GUTTER;
    draw.hairlineV(lx - Tokens.GUTTER / 2, y, y + h, theme.faint());
    draw.glyph(Glyph.SEARCH, lx, y + 3, 8, theme.sub());
    screen.input(draw, lx + 12, y, lw - 12, 14, search, searchText);
    int top = y + 20;
    rowStep = ROW_H + gap;
    list(lx, top, lw, y + h - top, shown.size() * rowStep);
    if (shown.isEmpty()) {
      draw.text(noMatchText, lx + (lw - draw.textWidth(noMatchText, UiFont.BODY)) / 2, top + 24, theme.sub(), UiFont.BODY);
      track(-1, -1);
      return;
    }
    int addW = width(draw, addText, true);
    int first = -1;
    int last = -1;
    draw.pushScissor(lx, top, lx + lw, y + h);
    for (int index = 0; index < shown.size(); index++) {
      int ry = top + index * rowStep - scroll;
      if (ry + ROW_H < top || ry > y + h) {
        continue;
      }
      if (first < 0) {
        first = index;
      }
      last = index;
      row(screen, draw, context, shown.get(index), lx, ry, lw - 4, addW);
    }
    draw.popScissor();
    scrollbar(draw, theme);
    track(first, last);
  }

  private void row(MenuScreen screen, UiDraw draw, RenderContext context, MenuModel.Tile tile, int x, int y, int w, int addW) {
    Theme theme = context.theme();
    boolean over = hover(context, x, y, w, ROW_H);
    rowBack(draw, context, x, y, w, ROW_H, over, false);
    screen.opArea(x, y, w - addW - 4, ROW_H, tile, "pick-sampler");
    draw.item(tile.icon(), x + 3, y + (ROW_H - ICON) / 2, ICON);
    int textY = textY(draw, y, ROW_H, UiFont.BODY);
    String value = screen.value(tile.text("id"), tile.text("value"));
    int valueRight = x + w - addW - 8;
    int valueW = draw.textWidth(value, UiFont.BODY, true);
    draw.text(value, valueRight - valueW, textY, theme.text(), UiFont.BODY, true);
    int nameRight = valueRight - valueW - 8;
    if (category.isEmpty()) {
      String group = fitSub.fit(draw, tile.text("group"), 90, UiFont.CAPTION, false, context.style());
      int groupW = draw.textWidth(group, UiFont.CAPTION);
      nameRight -= groupW + 8;
      draw.text(group, nameRight + 8, textY(draw, y, ROW_H, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    }
    draw.text(fit.fit(draw, tile.text("name"), nameRight - (x + 24), UiFont.BODY, false, context.style()), x + 24, textY,
        over ? theme.line() : theme.text(), UiFont.BODY);
    screen.opButton(draw, x + w - addW, y + 3, addW, ROW_H - 6, addText, Glyph.PLUS, tile, "pick-sampler", false);
  }

  /** Streams the values of the rows on screen once the visible range settles on new rows. */
  private void track(int first, int last) {
    if (first == firstVisible && last == lastVisible) {
      return;
    }
    firstVisible = first;
    lastVisible = last;
    visible.clear();
    for (int index = Math.max(0, first); index >= 0 && index <= last && index < shown.size(); index++) {
      visible.add(shown.get(index).text("id"));
    }
    if (menu != null) {
      menu.resubscribe();
    }
  }

  @Override
  void act(MenuScreen screen, int code, int arg) {
    if (code == CATEGORY && arg >= 0 && arg < categories.size()) {
      category = categories.get(arg);
    }
  }
}
