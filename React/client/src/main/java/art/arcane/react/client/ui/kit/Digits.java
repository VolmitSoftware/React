package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

/**
 * Draws a value right-aligned with every digit in a fixed cell, so changing digits never move their neighbours.
 * Other characters (signs, separators, units) keep their natural width. The cell is the active family's widest digit,
 * never more than {@link Reserve#cell}, so slots sized by {@link Reserve} always hold the value.
 */
public final class Digits {
  private static final String[] CHARS = new String[128];
  private static final char[] SCRATCH = new char[64];
  private static final int[][] CELLS = new int[UiFont.values().length][2];
  private static ClientLook cellsLook;
  private static UiDraw cellsDraw;

  static {
    for (int code = 32; code < CHARS.length; code++) {
      CHARS[code] = String.valueOf((char) code);
    }
  }

  private Digits() {
  }

  /** {@code text} with its last character ending at {@code rightX}. Draw on the render thread only. */
  public static void draw(UiDraw draw, String text, int rightX, int y, int argb, UiFont font, boolean strong) {
    if (text == null) {
      return;
    }
    int length = Math.min(SCRATCH.length, text.length());
    text.getChars(0, length, SCRATCH, 0);
    draw(draw, SCRATCH, length, rightX, y, argb, font, strong);
  }

  /** The first {@code length} characters of {@code chars}, as {@link #draw(UiDraw, String, int, int, int, UiFont, boolean)}. */
  public static void draw(UiDraw draw, char[] chars, int length, int rightX, int y, int argb, UiFont font,
      boolean strong) {
    int cell = cell(draw, font, strong);
    int cursor = rightX;
    for (int index = length - 1; index >= 0; index--) {
      String glyph = glyph(chars[index]);
      int glyphW = draw.textWidth(glyph, font, strong);
      if (Character.isDigit(chars[index])) {
        cursor -= cell;
        draw.text(glyph, cursor + (cell - glyphW) / 2, y, argb, font, strong);
      } else {
        cursor -= glyphW;
        draw.text(glyph, cursor, y, argb, font, strong);
      }
    }
  }

  /** Room for {@code text} at one cell per character: never less than it draws. */
  public static int width(String text, UiFont font) {
    return text == null ? 0 : text.length() * Reserve.cell(font);
  }

  /** The width {@code text} draws: a cell per digit and the natural width of everything else. */
  public static int width(UiDraw draw, String text, UiFont font, boolean strong) {
    if (text == null) {
      return 0;
    }
    int cell = cell(draw, font, strong);
    int total = 0;
    for (int index = 0; index < text.length(); index++) {
      char character = text.charAt(index);
      total += Character.isDigit(character) ? cell : draw.textWidth(glyph(character), font, strong);
    }
    return total;
  }

  /** The digit cell of the active family: its widest digit, at most {@link Reserve#cell}. */
  static int cell(UiDraw draw, UiFont font, boolean strong) {
    ClientLook look = Tokens.current();
    if (look != cellsLook || draw != cellsDraw) {
      cellsLook = look;
      cellsDraw = draw;
      for (int[] row : CELLS) {
        row[0] = 0;
        row[1] = 0;
      }
    }
    int[] row = CELLS[font.ordinal()];
    int weight = strong ? 1 : 0;
    if (row[weight] == 0) {
      int widest = 1;
      for (char digit = '0'; digit <= '9'; digit++) {
        widest = Math.max(widest, draw.textWidth(CHARS[digit], font, strong));
      }
      row[weight] = Math.min(Reserve.cell(font), widest);
    }
    return row[weight];
  }

  private static String glyph(char character) {
    return character < CHARS.length && CHARS[character] != null ? CHARS[character] : "?";
  }
}
