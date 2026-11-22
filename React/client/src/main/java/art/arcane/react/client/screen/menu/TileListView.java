package art.arcane.react.client.screen.menu;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.controls.MenuModel;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Any menu screen without a view of its own: one row per tile with a named button for each of its actions. */
final class TileListView extends MenuView {
  private static final int ROW_H = 20;

  private final List<MenuModel.Tile> rows = new ArrayList<>();
  private final List<List<String>> labels = new ArrayList<>();
  private final List<String[]> ops = new ArrayList<>();

  @Override
  void refresh(MenuScreen menu, boolean same) {
    rows.clear();
    labels.clear();
    ops.clear();
    for (MenuModel.Tile tile : model.tiles) {
      if (tile.label().isEmpty() && tile.ops().isEmpty()) {
        continue;
      }
      rows.add(tile);
      List<String> names = new ArrayList<>();
      for (String op : tile.ops().keySet()) {
        String key = "react.client.menu.op." + op.toLowerCase(Locale.ROOT);
        String label = Lang.get(key);
        names.add(label.equals(key) ? op : label);
      }
      labels.add(names);
      ops.add(tile.ops().keySet().toArray(new String[0]));
    }
  }

  @Override
  void render(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int h) {
    Theme theme = context.theme();
    int gap = context.style() == Style.SLAB ? 2 : 0;
    rowStep = ROW_H + gap;
    list(x, y, w, h, rows.size() * rowStep);
    draw.pushScissor(x, y, x + w, y + h);
    for (int index = 0; index < rows.size(); index++) {
      int ry = y + index * rowStep - scroll;
      if (ry + ROW_H < y || ry > y + h) {
        continue;
      }
      MenuModel.Tile tile = rows.get(index);
      rowBack(draw, context, x, ry, w - 4, ROW_H, hover(context, x, ry, w - 4, ROW_H), false);
      if (!tile.icon().isEmpty()) {
        draw.item(tile.icon(), x + 3, ry + (ROW_H - ICON) / 2, ICON);
      }
      int right = x + w - 6;
      List<String> names = labels.get(index);
      String[] named = ops.get(index);
      for (int at = named.length - 1; at >= 0; at--) {
        int bw = width(draw, names.get(at));
        right -= bw;
        menu.opButton(draw, right, ry + 3, bw, ROW_H - 6, names.get(at), null, tile, named[at], at == 0);
        right -= 4;
      }
      draw.text(fit.fit(draw, tile.label(), right - x - 28, UiFont.BODY, false, context.style()), x + 24,
          textY(draw, ry, ROW_H, UiFont.BODY), theme.text(), UiFont.BODY);
    }
    draw.popScissor();
    scrollbar(draw, theme);
  }
}
