package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

/**
 * Remembers how a string was cut to a width, so a steady frame reuses the result instead of measuring and allocating.
 * Strings are compared by identity: callers hand in the same preformatted instances until the data changes.
 */
public final class TextFit {
  public static final String ELLIPSIS = "…";
  private String[] inputs = new String[0];
  private String[] outputs = new String[0];
  private int[] widths = new int[0];
  private byte[] fonts = new byte[0];

  public String fit(UiDraw draw, int slot, String text, int maxWidth, UiFont font, boolean strong) {
    if (text == null || text.isEmpty()) {
      return "";
    }
    if (slot >= inputs.length) {
      grow(slot + 1);
    }
    byte key = (byte) (font.ordinal() * 2 + (strong ? 1 : 0));
    if (inputs[slot] == text && widths[slot] == maxWidth && fonts[slot] == key) {
      return outputs[slot];
    }
    String result = cut(draw, text, maxWidth, font, strong);
    inputs[slot] = text;
    outputs[slot] = result;
    widths[slot] = maxWidth;
    fonts[slot] = key;
    return result;
  }

  /** True when {@code text} carries a digit: a value that must never be cut, only given room. */
  public static boolean numeric(String text) {
    if (text == null) {
      return false;
    }
    for (int index = 0; index < text.length(); index++) {
      if (Character.isDigit(text.charAt(index))) {
        return true;
      }
    }
    return false;
  }

  /** The longest prefix of {@code text} that fits with an ellipsis, or the text itself when it fits. */
  public static String cut(UiDraw draw, String text, int maxWidth, UiFont font, boolean strong) {
    if (draw.textWidth(text, font, strong) <= maxWidth) {
      return text;
    }
    int ellipsis = draw.textWidth(ELLIPSIS, font, strong);
    if (maxWidth <= ellipsis) {
      return "";
    }
    int low = 0;
    int high = text.length();
    while (low < high) {
      int middle = (low + high + 1) >>> 1;
      if (draw.textWidth(text.substring(0, middle), font, strong) + ellipsis <= maxWidth) {
        low = middle;
      } else {
        high = middle - 1;
      }
    }
    return low == 0 ? "" : text.substring(0, low).stripTrailing() + ELLIPSIS;
  }

  private void grow(int size) {
    int next = Math.max(size, inputs.length * 2);
    inputs = java.util.Arrays.copyOf(inputs, next);
    outputs = java.util.Arrays.copyOf(outputs, next);
    widths = java.util.Arrays.copyOf(widths, next);
    fonts = java.util.Arrays.copyOf(fonts, next);
  }
}
