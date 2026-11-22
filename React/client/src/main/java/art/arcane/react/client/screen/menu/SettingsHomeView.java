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
import java.util.List;

/** {@code settings.root}: the categories with how many of their modules are on, the presets, and the config files. */
final class SettingsHomeView extends MenuView {
  private static final int CARD_MIN = 34;
  private static final int CARD_MAX = 56;
  private static final int BIG_ICON = 24;
  private static final int PRESET_H = 20;
  private static final String[] PRESET_ORDER = {"off", "light", "balanced", "high"};

  private final String categoriesText = Lang.get("react.client.menu.categories");
  private final String presetsText = Lang.get("react.client.menu.presets");
  private final String filesText = Lang.get("react.client.menu.files");
  private final String applyText = Lang.get("react.client.menu.apply");
  private final List<MenuModel.Tile> categories = new ArrayList<>();
  private final List<MenuModel.Tile> presets = new ArrayList<>();
  private final List<MenuScreen.Ask> asks = new ArrayList<>();
  private final List<MenuModel.Tile> links = new ArrayList<>();
  private final List<String> counts = new ArrayList<>();

  @Override
  void refresh(MenuScreen menu, boolean same) {
    categories.clear();
    counts.clear();
    for (MenuModel.Tile tile : model.role("category")) {
      categories.add(tile);
      counts.add(Lang.get("react.client.menu.on.count", tile.data().path("on").asInt(0), tile.data().path("total").asInt(0)));
    }
    presets.clear();
    asks.clear();
    for (String id : PRESET_ORDER) {
      for (MenuModel.Tile tile : model.role("preset")) {
        if (tile.text("preset").equals(id)) {
          presets.add(tile);
          asks.add(new MenuScreen.Ask(tile, "preset", Lang.get("react.client.menu.preset.confirm", tile.label()), applyText));
        }
      }
    }
    links.clear();
    links.addAll(model.role("link"));
  }

  @Override
  void render(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int h) {
    Theme theme = context.theme();
    int sideW = Math.max(120, Math.min(170, w * 32 / 100));
    int mainW = w - sideW - Tokens.GUTTER * 2;
    caption(draw, theme, categoriesText, x, y);
    int top = y + 12;
    int gap = context.style() == Style.STRIP ? 0 : 4;
    int columns = mainW >= 300 ? 2 : 1;
    int cardW = (mainW - gap * (columns - 1)) / columns;
    int rows = (categories.size() + columns - 1) / columns;
    int cardH = Math.max(CARD_MIN, Math.min(CARD_MAX, (y + h - top - gap * Math.max(0, rows - 1)) / Math.max(1, rows)));
    rowStep = cardH + gap;
    list(x, top, mainW, y + h - top, rows * rowStep);
    draw.pushScissor(x, top, x + mainW, y + h);
    for (int index = 0; index < categories.size(); index++) {
      int cx = x + (index % columns) * (cardW + gap);
      int cy = top + (index / columns) * rowStep - scroll;
      if (cy + cardH < top || cy > y + h) {
        continue;
      }
      card(menu, draw, context, categories.get(index), counts.get(index), cx, cy, cardW, cardH);
    }
    draw.popScissor();
    scrollbar(draw, theme);

    int divider = x + mainW + Tokens.GUTTER;
    draw.hairlineV(divider, y, y + h, theme.faint());
    int sx = divider + Tokens.GUTTER;
    caption(draw, theme, presetsText, sx, y);
    int py = y + 12;
    for (int index = 0; index < presets.size(); index++) {
      preset(menu, draw, context, presets.get(index), index, sx, py, sideW, PRESET_H);
      py += PRESET_H + (context.style() == Style.STRIP ? 0 : 3);
    }
    py += Tokens.GUTTER;
    caption(draw, theme, filesText, sx, py);
    py += 12;
    for (MenuModel.Tile link : links) {
      Glyph glyph = link.key().endsWith("advanced") ? Glyph.TWEAK : Glyph.CONFIG;
      menu.opButton(draw, sx, py, sideW, PRESET_H, link.label(), glyph, link, "open", false);
      py += PRESET_H + 3;
    }
  }

  private void card(MenuScreen menu, UiDraw draw, RenderContext context, MenuModel.Tile tile, String count, int x, int y,
                    int w, int h) {
    Theme theme = context.theme();
    boolean hover = hover(context, x, y, w, h);
    rowBack(draw, context, x, y, w, h, hover, false);
    if (context.style() == Style.WIRE) {
      Chrome.outline(draw, x, y, w, h, hover ? theme.sub() : theme.faint());
    }
    int icon = h >= 44 ? BIG_ICON : ICON;
    int pad = 9;
    draw.item(tile.icon(), x + pad, y + (h - icon) / 2, icon);
    int textX = x + pad + icon + 9;
    int on = tile.data().path("on").asInt(0);
    int total = Math.max(1, tile.data().path("total").asInt(0));
    int top = y + (h - 26) / 2;
    String label = fit.fit(draw, tile.label(), x + w - textX - 18, UiFont.BODY, true, context.style());
    draw.text(label, textX, top, hover ? theme.line() : theme.text(), UiFont.BODY, true);
    draw.text(count, textX, top + 12, on > 0 ? theme.sub() : Chrome.fade(theme.sub(), 0.7F), UiFont.CAPTION);
    draw.glyph(Glyph.EXPAND, x + w - 15, y + (h - 8) / 2, 8, hover ? theme.line() : theme.dim());
    int barY = top + 23;
    int barW = x + w - 22 - textX;
    draw.fill(textX, barY, textX + barW, barY + 2, theme.faint());
    draw.fill(textX, barY, textX + Math.round(barW * on / (float) total), barY + 2, theme.line());
    menu.opArea(x, y, w, h, tile, "open");
  }

  private void preset(MenuScreen menu, UiDraw draw, RenderContext context, MenuModel.Tile tile, int level, int x, int y,
                      int w, int h) {
    Theme theme = context.theme();
    boolean hover = hover(context, x, y, w, h);
    context.skin().button(draw, x, y, w, h, theme, "", null, hover ? UiState.HOVER : UiState.IDLE, hover ? 1.0F : 0.0F,
        false);
    menu.askArea(x, y, w, h, asks.get(level));
    int textY = textY(draw, y, h, UiFont.BODY);
    draw.text(tile.label(), x + 8, textY, hover ? theme.line() : theme.text(), UiFont.BODY, true);
    int pipW = 4;
    int pipH = 6;
    int pipX = x + w - 8 - 3 * (pipW + 2);
    int pipY = y + (h - pipH) / 2;
    for (int pip = 0; pip < 3; pip++) {
      int px = pipX + pip * (pipW + 2);
      draw.fill(px, pipY, px + pipW, pipY + pipH, pip < level ? theme.line() : theme.faint());
    }
  }
}
