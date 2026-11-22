package art.arcane.react.client.screen.menu;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.controls.MenuModel;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiState;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@code monitor.color}: the preset swatches, which apply at once, and a mixer for a custom colour with its hex code and
 * adjustments, previewed on the group as the HUD shows it.
 */
final class ColorView extends MenuView {
  private static final int SWATCH = 22;
  private static final int SWATCH_GAP = 4;
  private static final int SWATCH_COLUMNS = 6;
  private static final String[] ADJUST = {"darken", "brighten", "desaturate", "saturate", "spin-left", "spin-right"};

  private final String presetsText = Lang.get("react.client.menu.color.presets");
  private final String mixText = Lang.get("react.client.menu.color.mix");
  private final String previewText = Lang.get("react.client.menu.preview");
  private final String hexText = Lang.get("react.client.menu.color.hex");
  private final String useText = Lang.get("react.client.menu.color.use");
  private final String cancelText = Lang.get("react.client.menu.cancel");
  private final String currentText = Lang.get("react.client.menu.color.current");
  private final String newText = Lang.get("react.client.menu.color.new");
  private final String[] adjustText = new String[ADJUST.length];
  private final Draft hex = new Draft(Draft.Kind.HEX, 7);
  private final GroupPreview preview = new GroupPreview();
  private final List<MenuModel.Tile> swatches = new ArrayList<>();
  private final MenuModel.Tile[] adjust = new MenuModel.Tile[ADJUST.length];
  private MenuModel.Tile use;
  private MenuModel.Tile hexTile;
  private MenuModel.Tile back;
  private String initialHex = "";
  private String customHex = "";
  private int initial;
  private int custom;

  ColorView() {
    for (int index = 0; index < ADJUST.length; index++) {
      adjustText[index] = Lang.get("react.client.menu.color." + ADJUST[index]);
    }
  }

  @Override
  void refresh(MenuScreen menu, boolean same) {
    swatches.clear();
    swatches.addAll(model.role("swatch"));
    for (int index = 0; index < ADJUST.length; index++) {
      adjust[index] = null;
      for (MenuModel.Tile tile : model.role("adjust")) {
        if (tile.text("adjust").equals(ADJUST[index])) {
          adjust[index] = tile;
        }
      }
    }
    use = model.first("use");
    hexTile = model.first("hex");
    back = model.first("back");
    initialHex = model.text("color").toUpperCase(Locale.ROOT);
    customHex = model.text("custom").toUpperCase(Locale.ROOT);
    initial = GroupPreview.argb(initialHex, 0xFFFFFFFF);
    custom = GroupPreview.argb(customHex, initial);
    hex.reset(customHex, true);
    preview.group(model.text("group"), model.text("head"), model.data.path("samplers"));
  }

  @Override
  void render(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int h) {
    Theme theme = context.theme();
    int leftW = (w - 2 * Tokens.GUTTER) / 2;
    int size = Math.max(SWATCH, Math.min(34, (leftW - 4 - (SWATCH_COLUMNS - 1) * SWATCH_GAP) / SWATCH_COLUMNS));
    caption(draw, theme, presetsText, x, y);
    int top = y + 12;
    for (int index = 0; index < swatches.size(); index++) {
      MenuModel.Tile tile = swatches.get(index);
      int sx = x + 2 + (index % SWATCH_COLUMNS) * (size + SWATCH_GAP);
      int sy = top + (index / SWATCH_COLUMNS) * (size + SWATCH_GAP);
      int color = GroupPreview.argb(tile.text("color"), 0xFF808080);
      boolean over = hover(context, sx, sy, size, size);
      draw.fill(sx, sy, sx + size, sy + size, color);
      if (color == initial) {
        Chrome.outline(draw, sx - 2, sy - 2, size + 4, size + 4, theme.line());
      } else if (over) {
        Chrome.outline(draw, sx - 1, sy - 1, size + 2, size + 2, theme.text());
      }
      menu.opArea(sx, sy, size, size, tile, "pick-color");
    }
    int rows = (swatches.size() + SWATCH_COLUMNS - 1) / SWATCH_COLUMNS;
    int py = top + rows * (size + SWATCH_GAP) + 10;
    caption(draw, theme, previewText, x, py);
    preview.render(menu, draw, context, x, py + 12, leftW, custom);

    int mx = x + leftW + Tokens.GUTTER * 2;
    int mixW = x + w - mx;
    draw.hairlineV(mx - Tokens.GUTTER, y, y + h, theme.faint());
    caption(draw, theme, mixText, mx, y);
    int sy = y + 12;
    int half = (mixW - 4) / 2;
    swatch(draw, theme, mx, sy, half, initial, currentText);
    swatch(draw, theme, mx + half + 4, sy, half, custom, newText);
    sy += 50;
    caption(draw, theme, hexText, mx, sy);
    sy += 11;
    menu.input(draw, mx, sy, mixW, 16, hex, "#RRGGBB");
    sy += 26;
    int buttonW = (mixW - 4) / 2;
    for (int index = 0; index < ADJUST.length; index++) {
      int bx = mx + (index % 2) * (buttonW + 4);
      int by = sy + (index / 2) * 22;
      adjustButton(menu, draw, context, adjust[index], adjustText[index], bx, by, buttonW, 18);
    }
    int actionsY = y + h - 16;
    int cancelW = width(draw, cancelText, false);
    int useW = width(draw, useText, true);
    menu.opButton(draw, x + w - cancelW, actionsY, cancelW, 16, cancelText, null, back, "back-group", false);
    menu.opButton(draw, x + w - cancelW - 4 - useW, actionsY, useW, 16, useText, Glyph.CHECK, use, "use-color", true);
  }

  private void swatch(UiDraw draw, Theme theme, int x, int y, int w, int argb, String label) {
    draw.fill(x, y, x + w, y + 34, argb);
    Chrome.outline(draw, x, y, w, 34, theme.dim());
    draw.text(label, x, y + 37, theme.sub(), UiFont.CAPTION);
  }

  private void adjustButton(MenuScreen menu, UiDraw draw, RenderContext context, MenuModel.Tile tile, String label, int x,
                            int y, int w, int h) {
    Theme theme = context.theme();
    boolean enabled = tile != null && tile.has("adjust-color");
    UiState state = !enabled ? UiState.DISABLED : hover(context, x, y, w, h) ? UiState.HOVER : UiState.IDLE;
    context.skin().button(draw, x, y, w, h, theme, "", null, state, state == UiState.HOVER ? 1.0F : 0.0F, false);
    if (tile != null) {
      int color = GroupPreview.argb(tile.text("color"), custom);
      draw.fill(x + 4, y + 4, x + 12, y + h - 4, color);
    }
    draw.text(fit.fit(draw, label, w - 20, UiFont.BODY, true, context.style()), x + 16, textY(draw, y, h, UiFont.BODY),
        enabled ? theme.text() : theme.sub(), UiFont.BODY, true);
    menu.opArea(x, y, w, h, tile, "adjust-color");
  }

  @Override
  Draft draft(MenuModel.Tile tile) {
    return tile == hexTile ? hex : null;
  }

  @Override
  void submit(MenuScreen menu, Draft draft) {
    if (draft == hex && hexTile != null && hex.valid()) {
      String text = hex.text().strip();
      menu.send(hexTile, text.startsWith("#") ? text : "#" + text);
      hex.commit();
    }
  }
}
