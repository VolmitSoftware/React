package art.arcane.react.client.screen.load;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.Digits;
import art.arcane.react.client.ui.kit.Reserve;

/** Row pieces the LOAD dimensions share: list rows, fixed value cells, share bars, section heads. */
final class LoadRows {
  static final int ICON = 10;
  static final int INSET = Tokens.GRID;
  static final int TEXT_X = INSET + ICON + Tokens.GRID + 2;
  static final int BAR_W = 24;
  static final int BAR_H = 3;
  static final int STATUS_GLYPH = 6;
  /** A ms/s or ms value: up to {@code 1,234} or {@code 12.34}. */
  static final int VALUE_W = Reserve.digits(6);
  /** A count such as {@code 12,345}. */
  static final int COUNT_W = Reserve.digits(7);
  /** The least room a name keeps before a row drops its secondary columns: a recognizable prefix. */
  static final int NAME_MIN = Reserve.digits(8);
  private static final String VANILLA = "minecraft:";

  private LoadRows() {
  }

  /** The row background in the skin: hover wash, selection fill, the off state for rows that cost nothing. */
  static void row(UiDraw draw, RenderContext context, int x, int y, int w, float hover, float selected,
      RowState state) {
    context.skin().row(draw, x, y, w, Tokens.ROW, context.theme(), hover, selected, state);
  }

  static int textY(UiDraw draw, int rowY, int rowH, UiFont font) {
    return Chrome.middle(draw, rowY, rowH, font);
  }

  /** A value in fixed cells ending at {@code right}. */
  static void value(UiDraw draw, String text, int right, int rowY, int rowH, int ink, boolean strong) {
    Digits.draw(draw, text, right, textY(draw, rowY, rowH, UiFont.BODY), Tokens.MISSING.equals(text) ? Chrome.fade(ink,
        0.5F) : ink, UiFont.BODY, strong);
  }

  /** A unit one size down in {@code theme.sub}, its right edge at {@code right}. */
  static void unit(UiDraw draw, Theme theme, String unit, int right, int rowY, int rowH) {
    int unitW = draw.textWidth(unit, UiFont.CAPTION);
    draw.text(unit, right - unitW, textY(draw, rowY, rowH, UiFont.CAPTION) + 1, theme.sub(), UiFont.CAPTION);
  }

  /** A share bar: the faint track and the fill at the rank's alpha. */
  static void share(UiDraw draw, Theme theme, int x, int rowY, int rowH, int w, float fraction, int argb) {
    int top = rowY + (rowH - BAR_H) / 2;
    draw.fill(x, top, x + w, top + BAR_H, theme.faint());
    int fill = Math.round(Math.max(0.0F, Math.min(1.0F, fraction)) * w);
    if (fill > 0) {
      draw.fill(x, top, x + fill, top + BAR_H, argb);
    }
  }

  /** A status word with its glyph, right-aligned to {@code right}; plain sub text without a status. */
  static void status(UiDraw draw, Theme theme, String word, int status, int right, int rowY, int rowH) {
    int wordW = draw.textWidth(word, UiFont.CAPTION);
    int ink = status == 0 ? theme.sub() : status;
    draw.text(word, right - wordW, textY(draw, rowY, rowH, UiFont.CAPTION) + 1, ink, UiFont.CAPTION);
    if (status != 0) {
      Glyph glyph = status == Tokens.BAD ? Glyph.BAD : status == Tokens.WARN ? Glyph.WARN : Glyph.GOOD;
      draw.glyph(glyph, right - wordW - STATUS_GLYPH - 2, rowY + (rowH - STATUS_GLYPH) / 2, STATUS_GLYPH, status);
    }
  }

  /** A section head inside a pane body: caption at the left, a count or total at the right, a hairline under. */
  static void section(UiDraw draw, RenderContext context, String title, String meta, int x, int y, int w) {
    Theme theme = context.theme();
    int textY = textY(draw, y, Tokens.ROW, UiFont.CAPTION);
    draw.text(title, x + INSET, textY, theme.sub(), UiFont.CAPTION);
    if (meta != null && !meta.isEmpty()) {
      draw.text(meta, x + w - INSET - draw.textWidth(meta, UiFont.CAPTION), textY, theme.sub(), UiFont.CAPTION);
    }
    context.skin().divider(draw, x + INSET, y + Tokens.ROW - 1, x + w - INSET, y + Tokens.ROW - 1, theme);
  }

  /** A world's name as shown: the server's name, else its key, without the vanilla namespace. */
  static String worldName(String key, String name) {
    String shown = name == null || name.isEmpty() ? key == null ? "" : key : name;
    return shown.startsWith(VANILLA) ? shown.substring(VANILLA.length()) : shown;
  }

  static boolean inside(double px, double py, int x, int y, int w, int h) {
    return px >= x && py >= y && px < x + w && py < y + h;
  }
}
