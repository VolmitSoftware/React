package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

/** Draws a value in fixed character cells, right-aligned, so changing digits never move their neighbours. */
public final class Digits {
  private static final String[] CHARS = new String[128];

  static {
    for (int code = 32; code < CHARS.length; code++) {
      CHARS[code] = String.valueOf((char) code);
    }
  }

  private Digits() {
  }

  /** {@code text} with its last cell ending at {@code rightX}. */
  public static void draw(UiDraw draw, String text, int rightX, int y, int argb, UiFont font, boolean strong) {
    if (text == null) {
      return;
    }
    int cell = Reserve.cell(font);
    int left = rightX - text.length() * cell;
    for (int index = 0; index < text.length(); index++) {
      char character = text.charAt(index);
      String glyph = character < CHARS.length && CHARS[character] != null ? CHARS[character] : "?";
      int glyphW = draw.textWidth(glyph, font, strong);
      draw.text(glyph, left + index * cell + (cell - glyphW) / 2, y, argb, font, strong);
    }
  }

  /** The width {@code text} takes in cells. */
  public static int width(String text, UiFont font) {
    return text == null ? 0 : text.length() * Reserve.cell(font);
  }
}
