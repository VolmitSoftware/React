package art.arcane.react.client.screen;

import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.Locale;

/** Text fitting and number formatting for console panels. Format on data arrival, never per frame. */
public final class Text {
  private static final String ELLIPSIS = "...";

  private Text() {
  }

  /** {@code text} cut to fit {@code maxWidth} with an ellipsis; the same instance when it already fits. */
  public static String fit(UiDraw draw, String text, int maxWidth, UiFont font) {
    if (maxWidth <= 0) {
      return "";
    }
    if (draw.textWidth(text, font) <= maxWidth) {
      return text;
    }
    int low = 0;
    int high = text.length();
    while (low < high) {
      int middle = (low + high + 1) >>> 1;
      if (draw.textWidth(text.substring(0, middle) + ELLIPSIS, font) <= maxWidth) {
        low = middle;
      } else {
        high = middle - 1;
      }
    }
    return low == 0 ? "" : text.substring(0, low) + ELLIPSIS;
  }

  /** Two decimals under 10, one under 100, none above; the way the server formats sampler values. */
  public static String number(double value) {
    if (Double.isNaN(value) || Double.isInfinite(value)) {
      return "--";
    }
    double magnitude = Math.abs(value);
    if (magnitude >= 100.0) {
      return String.format(Locale.ROOT, "%,.0f", value);
    }
    if (magnitude >= 10.0) {
      return String.format(Locale.ROOT, "%.1f", value);
    }
    return String.format(Locale.ROOT, "%.2f", value);
  }

  public static String count(long value) {
    return String.format(Locale.ROOT, "%,d", value);
  }

  public static String percent(double fraction) {
    return String.format(Locale.ROOT, "%.1f%%", fraction * 100.0);
  }

  /** Bytes in the largest binary unit that keeps the value at or above one. */
  public static String bytes(long bytes) {
    if (bytes < 0L) {
      return "--";
    }
    String[] units = {"B", "KB", "MB", "GB", "TB"};
    double value = bytes;
    int unit = 0;
    while (value >= 1024.0 && unit < units.length - 1) {
      value /= 1024.0;
      unit++;
    }
    return (unit == 0 ? Long.toString(bytes) : number(value)) + " " + units[unit];
  }

  /** Whole seconds as {@code 3d 4h}, {@code 4h 12m} or {@code 12m 5s}. */
  public static String duration(long seconds) {
    if (seconds < 0L) {
      return "--";
    }
    long days = seconds / 86_400L;
    long hours = seconds % 86_400L / 3_600L;
    long minutes = seconds % 3_600L / 60L;
    if (days > 0L) {
      return days + "d " + hours + "h";
    }
    if (hours > 0L) {
      return hours + "h " + minutes + "m";
    }
    return minutes + "m " + seconds % 60L + "s";
  }

  /** {@code key} as a title: words split on dashes, underscores and spaces, each capitalised. */
  public static String title(String key) {
    StringBuilder out = new StringBuilder(key.length());
    boolean start = true;
    for (int index = 0; index < key.length(); index++) {
      char character = key.charAt(index);
      if (character == '-' || character == '_' || character == ' ') {
        if (out.length() > 0 && !start) {
          out.append(' ');
        }
        start = true;
      } else {
        out.append(start ? Character.toUpperCase(character) : character);
        start = false;
      }
    }
    return out.toString();
  }
}
