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

/**
 * {@code language}: every language React offers by its own name, with how much of React it translates. The current one
 * is marked; a row picks a language and Apply sends it. A player who may change both sees a You / Server switch.
 */
final class LanguageView extends MenuView {
  static final int ROW = 1;
  private static final String PICK = "pick-locale";
  private static final String RESET = "reset";
  private static final int ROW_H = 22;
  private static final int BAR_W = 44;
  private static final int SEARCH_W = 150;
  private static final int FOOT_H = 16;

  private final Draft search = new Draft(Draft.Kind.TEXT, 48);
  private final String searchText = Lang.get("react.client.menu.search");
  private final String applyText = Lang.get("react.client.menu.apply");
  private final String selfText = Lang.get("react.client.language.self");
  private final String serverText = Lang.get("react.client.language.server");
  private final String resetText = Lang.get("react.client.language.reset");
  private final String serverTag = Lang.get("react.client.language.server_default");
  private final String noMatchText = Lang.get("react.client.menu.nomatch");
  private final List<MenuModel.Tile> all = new ArrayList<>();
  private final List<MenuModel.Tile> shown = new ArrayList<>();
  private final List<MenuModel.Tile> scopes = new ArrayList<>();
  private final List<String> percents = new ArrayList<>();
  private MenuModel.Tile reset;
  private MenuModel.Tile current;
  private String selectedLocale = "";
  private String shownFor;

  @Override
  void refresh(MenuScreen menu, boolean same) {
    String scopeBefore = model == null ? "" : model.text("scope");
    all.clear();
    all.addAll(model.role("locale"));
    scopes.clear();
    scopes.addAll(model.role("scope"));
    reset = model.first("reset");
    current = null;
    for (MenuModel.Tile tile : all) {
      if (tile.data().path("current").asBoolean(false)) {
        current = tile;
      }
    }
    if (!same || selectedLocale.isEmpty() || find(selectedLocale) == null) {
      selectedLocale = current == null ? "" : current.text("locale");
    }
    if (!same) {
      search.reset("", true);
    }
    shownFor = null;
  }

  private MenuModel.Tile find(String locale) {
    for (MenuModel.Tile tile : all) {
      if (tile.text("locale").equals(locale)) {
        return tile;
      }
    }
    return null;
  }

  private void filter() {
    if (search.text() == shownFor) {
      return;
    }
    shownFor = search.text();
    String query = shownFor.strip().toLowerCase(Locale.ROOT);
    shown.clear();
    percents.clear();
    for (MenuModel.Tile tile : all) {
      if (query.isEmpty() || tile.text("native").toLowerCase(Locale.ROOT).contains(query)
          || tile.text("name").toLowerCase(Locale.ROOT).contains(query)
          || tile.text("locale").toLowerCase(Locale.ROOT).contains(query)) {
        shown.add(tile);
        int completion = tile.data().path("completion").asInt(-1);
        percents.add(completion < 0 ? Tokens.MISSING : completion + "%");
      }
    }
    scroll = 0;
  }

  @Override
  void render(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int h) {
    Theme theme = context.theme();
    filter();
    int barH = 14;
    int left = x;
    for (int index = 0; index < scopes.size(); index++) {
      MenuModel.Tile tile = scopes.get(index);
      boolean self = tile.text("scope").equals("self");
      String label = self ? selfText : serverText;
      int bw = width(draw, label, true);
      boolean selected = tile.data().path("selected").asBoolean(false);
      menu.opButton(draw, left, y, bw, barH, label, self ? Glyph.PLAYER : Glyph.WORLD, tile, "scope", selected);
      left += bw + Tokens.GRID;
    }
    int searchW = Math.min(SEARCH_W, Math.max(60, w - (left - x) - 16));
    draw.glyph(Glyph.SEARCH, x + w - searchW - 12, y + 3, 8, theme.sub());
    menu.input(draw, x + w - searchW, y, searchW, barH, search, searchText);

    int top = y + barH + 6;
    int footY = y + h - FOOT_H;
    int gap = context.style() == Style.SLAB ? 2 : 0;
    rowStep = ROW_H + gap;
    int listBottom = footY - 6;
    list(x, top, w, listBottom - top, shown.size() * rowStep);
    if (shown.isEmpty()) {
      draw.text(noMatchText, x + (w - draw.textWidth(noMatchText, UiFont.BODY)) / 2, top + 24, theme.sub(), UiFont.BODY);
    } else {
      draw.pushScissor(x, top, x + w, listBottom);
      for (int index = 0; index < shown.size(); index++) {
        int ry = top + index * rowStep - scroll;
        if (ry + ROW_H < top || ry > listBottom) {
          continue;
        }
        row(menu, draw, context, shown.get(index), percents.get(index), index, x, ry, w - 4);
      }
      draw.popScissor();
      scrollbar(draw, theme);
    }
    footer(menu, draw, context, x, footY, w);
  }

  private void row(MenuScreen menu, UiDraw draw, RenderContext context, MenuModel.Tile tile, String percent, int index,
                   int x, int y, int w) {
    Theme theme = context.theme();
    boolean isCurrent = tile == current;
    boolean picked = tile.text("locale").equals(selectedLocale);
    boolean over = hover(context, x, y, w, ROW_H);
    rowBack(draw, context, x, y, w, ROW_H, over, picked);
    menu.viewArea(x, y, w, ROW_H, ROW, index);
    if (isCurrent) {
      draw.glyph(Glyph.CHECK, x + 5, y + (ROW_H - 8) / 2, 8, theme.line());
    }
    int barX = x + w - BAR_W - 6;
    int percentRight = barX - 6;
    int completion = tile.data().path("completion").asInt(-1);
    Paint.bar(draw, theme, barX, y + ROW_H / 2 - 1, BAR_W, 3, completion < 0 ? 0.0F : completion / 100.0F, theme.line());
    right(draw, percent, percentRight, textY(draw, y, ROW_H, UiFont.CAPTION), completion < 0 ? theme.sub() : theme.text(),
        UiFont.CAPTION, false);
    int codeRight = percentRight - 34;
    String code = tile.text("locale");
    right(draw, code, codeRight, textY(draw, y, ROW_H, UiFont.CAPTION), theme.sub(), UiFont.CAPTION, false);
    int textRight = codeRight - draw.textWidth(code, UiFont.CAPTION) - 8;
    if (tile.data().path("server").asBoolean(false) && "self".equals(model.text("scope"))) {
      int tagW = draw.textWidth(serverTag, UiFont.CAPTION) + 6;
      int tagX = textRight - tagW;
      Paint.outline(draw, tagX, y + 5, tagW, ROW_H - 10, theme.dim());
      draw.text(serverTag, tagX + 3, textY(draw, y, ROW_H, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
      textRight = tagX - 6;
    }
    int nameX = x + 18;
    String nativeName = tile.text("native");
    String english = tile.text("name");
    int nameW = Math.max(0, textRight - nameX);
    String shownNative = fit.fit(draw, nativeName, nameW, UiFont.BODY, isCurrent, context.style());
    int textY = textY(draw, y, ROW_H, UiFont.BODY);
    draw.text(shownNative, nameX, textY, picked || over ? theme.line() : theme.text(), UiFont.BODY, isCurrent);
    int englishX = nameX + draw.textWidth(shownNative, UiFont.BODY, isCurrent) + 8;
    if (!english.equalsIgnoreCase(nativeName) && englishX < textRight - 20) {
      draw.text(fitSub.fit(draw, english, textRight - englishX, UiFont.CAPTION, false, context.style()), englishX,
          textY(draw, y, ROW_H, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    }
  }

  private void footer(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w) {
    Theme theme = context.theme();
    context.skin().divider(draw, x, x + w, y - 4, theme);
    MenuModel.Tile picked = find(selectedLocale);
    String pickedName = picked == null ? Tokens.MISSING : picked.text("native");
    draw.text(fitValue.fit(draw, pickedName, w / 2, UiFont.BODY, true, context.style()), x,
        textY(draw, y, FOOT_H, UiFont.BODY), theme.text(), UiFont.BODY, true);
    int applyW = width(draw, applyText, true);
    int applyX = x + w - applyW;
    MenuModel.Tile target = picked != null && picked != current ? picked : null;
    menu.opButton(draw, applyX, y, applyW, FOOT_H, applyText, Glyph.CHECK, target, PICK, true);
    if (reset != null) {
      int resetW = width(draw, resetText, true);
      menu.opButton(draw, applyX - Tokens.GRID - resetW, y, resetW, FOOT_H, resetText, Glyph.RESET, reset,
          RESET, false);
    }
  }

  @Override
  void act(MenuScreen menu, int code, int arg) {
    if (code == ROW && arg >= 0 && arg < shown.size()) {
      selectedLocale = shown.get(arg).text("locale");
    }
  }
}
