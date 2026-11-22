package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.Locale;
import java.util.function.Consumer;

/** The six widget types as live miniatures in one row; a click or Enter picks one. Left and Right move. */
final class HudAddMenu extends Component {
  static final int PAD = 4;
  static final int MAX_TILE_W = 80;
  private static final int LABEL_H = 12;
  private static final HudWidgetType[] TYPES = HudWidgetType.values();

  private final HudData data;
  private final Consumer<HudWidgetType> pick;
  private final HudWidgetSpec[] samples = new HudWidgetSpec[TYPES.length];
  private final String[] names = new String[TYPES.length];
  private final TextFit fit = new TextFit();
  private int cursor;

  HudAddMenu(HudData data, Consumer<HudWidgetType> pick) {
    this.data = data;
    this.pick = pick;
    for (int index = 0; index < TYPES.length; index++) {
      HudWidgetType type = TYPES[index];
      samples[index] = HudEditScreen.fresh(type, "preview", HudPlacement.at(HudAnchor.CENTER, 0, 0));
      names[index] = Lang.get(type.labelKey()).toUpperCase(Locale.ROOT);
    }
  }

  /** The tile width for a screen {@code screenW} wide. */
  static int tileW(int screenW) {
    return Math.max(36, Math.min(MAX_TILE_W, (screenW - 8 - PAD * (TYPES.length + 1)) / TYPES.length));
  }

  static int width(int screenW) {
    return PAD + TYPES.length * (tileW(screenW) + PAD);
  }

  static int height(int screenW) {
    return 2 * PAD + tileH(tileW(screenW)) + LABEL_H;
  }

  private static int tileH(int tileW) {
    return Math.round(tileW * 0.6F);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    int tileW = (w - PAD) / TYPES.length - PAD;
    int tileH = h - 2 * PAD - LABEL_H;
    for (int index = 0; index < TYPES.length; index++) {
      int tileX = x + PAD + index * (tileW + PAD);
      int tileY = y + PAD;
      boolean over = context.mouseX() >= tileX && context.mouseX() < tileX + tileW && context.mouseY() >= tileY
          && context.mouseY() < tileY + tileH + LABEL_H;
      context.skin().row(draw, tileX, tileY, tileW, tileH + LABEL_H, theme, over || index == cursor ? 1.0F : 0.0F,
          0.0F, RowState.NORMAL);
      HudPreview.render(draw, data, TYPES[index], samples[index], tileX + 2, tileY + 2, tileW - 4, tileH - 4,
          context.nowMs());
      String name = fit.fit(draw, index, names[index], tileW - 4, UiFont.CAPTION, true);
      draw.text(name, tileX + (tileW - draw.textWidth(name, UiFont.CAPTION, true)) / 2,
          Chrome.middle(draw, tileY + tileH, LABEL_H, UiFont.CAPTION), theme.text(), UiFont.CAPTION, true);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!pressedInside(event)) {
      return contains(event.x(), event.y());
    }
    int tileW = (w - PAD) / TYPES.length - PAD;
    int index = (int) ((event.x() - x - PAD) / (tileW + PAD));
    if (index >= 0 && index < TYPES.length) {
      pick.accept(TYPES[index]);
    }
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event)) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.LEFT:
        cursor = Math.floorMod(cursor - 1, TYPES.length);
        return true;
      case UiKeys.RIGHT:
        cursor = Math.floorMod(cursor + 1, TYPES.length);
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        pick.accept(TYPES[cursor]);
        return true;
      default:
        return false;
    }
  }
}
