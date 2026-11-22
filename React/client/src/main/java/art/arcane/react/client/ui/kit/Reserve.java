package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.UiFont;

/**
 * Widths for slots that hold changing text, the same in every skin: the widest of the three font families for a
 * worst-case sample. A rectangle never derives from the width of live text.
 */
public final class Reserve {
  private Reserve() {
  }

  /** One fixed character cell of {@code font}, wide enough for any digit or letter of the three families. */
  public static int cell(UiFont font) {
    return (font.size() * 2 + 2) / 3;
  }

  public static int digits(int count) {
    return digits(count, UiFont.BODY);
  }

  public static int digits(int count, UiFont font) {
    return Math.max(0, count) * cell(font);
  }

  public static int text(String sample) {
    return text(sample, UiFont.BODY);
  }

  public static int text(String sample, UiFont font) {
    return sample == null ? 0 : sample.length() * cell(font);
  }
}
