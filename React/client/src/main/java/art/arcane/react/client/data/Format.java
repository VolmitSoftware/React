package art.arcane.react.client.data;

import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;

/** Text fitting and value formatting for every surface. Format when data arrives, never per frame. */
public final class Format {
  private static final String ELLIPSIS = "...";
  private static final Pattern GENERATED_LEAD = Pattern.compile("^Configuration for [^.:]+[.:]\\s*");
  private static final String STOCK_FEATURE_LINE =
      "This feature continuously monitors server behavior and applies guardrails during runtime.";
  private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT);
  private static final String[] BINARY_UNITS = {"B", "KB", "MB", "GB", "TB"};

  private Format() {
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
      return Tokens.MISSING;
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

  /** A fraction in 0..1 as a percentage with one decimal. */
  public static String fraction(double fraction) {
    return String.format(Locale.ROOT, "%.1f%%", fraction * 100.0);
  }

  /** A value already in percent: one decimal from 10, two below. */
  public static String percent(double value) {
    if (!Double.isFinite(value)) {
      return Tokens.MISSING;
    }
    return String.format(Locale.ROOT, value >= 10.0D ? "%.1f%%" : "%.2f%%", value);
  }

  /** Bytes in the largest binary unit that keeps the value at or above one. */
  public static String bytes(long bytes) {
    if (bytes < 0L) {
      return Tokens.MISSING;
    }
    double value = bytes;
    int unit = 0;
    while (value >= 1024.0 && unit < BINARY_UNITS.length - 1) {
      value /= 1024.0;
      unit++;
    }
    return (unit == 0 ? Long.toString(bytes) : number(value)) + " " + BINARY_UNITS[unit];
  }

  /** A file size up to megabytes with one decimal. */
  public static String size(long value) {
    if (value < 1024L) {
      return value + " B";
    }
    if (value < 1024L * 1024L) {
      return String.format(Locale.ROOT, "%.1f KB", value / 1024.0D);
    }
    return String.format(Locale.ROOT, "%.1f MB", value / (1024.0D * 1024.0D));
  }

  /** Whole seconds as {@code 3d 4h}, {@code 4h 12m} or {@code 12m 5s}. */
  public static String durationSeconds(long seconds) {
    if (seconds < 0L) {
      return Tokens.MISSING;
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

  /** Milliseconds as {@code 42s}, {@code 3m 12s} or {@code 2h 5m}. */
  public static String durationMillis(long millis) {
    long seconds = Math.max(0L, millis / 1000L);
    if (seconds < 60L) {
      return seconds + "s";
    }
    if (seconds < 3600L) {
      return seconds / 60L + "m " + seconds % 60L + "s";
    }
    return seconds / 3600L + "h " + seconds / 60L % 60L + "m";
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

  /**
   * A server description without the generated lead ("Configuration for the X feature.") or the stock feature line;
   * empty when nothing else is left.
   */
  public static String description(String text) {
    if (text == null) {
      return "";
    }
    String rest = GENERATED_LEAD.matcher(text.strip()).replaceFirst("");
    rest = rest.replace(STOCK_FEATURE_LINE, "").strip();
    if (rest.isEmpty()) {
      return "";
    }
    return Character.toUpperCase(rest.charAt(0)) + rest.substring(1);
  }

  public static String stamp(long epochMs, ZoneId zone) {
    return STAMP.format(Instant.ofEpochMilli(epochMs).atZone(zone));
  }

  /** {@code a.b.c.Type.method} as {@code Type.method}; frames the server already shortened pass through. */
  public static String method(String frame) {
    if (frame == null) {
      return Tokens.MISSING;
    }
    int paren = frame.indexOf('(');
    String head = paren < 0 ? frame : frame.substring(0, paren);
    int last = head.lastIndexOf('.');
    if (last <= 0) {
      return frame;
    }
    int type = head.lastIndexOf('.', last - 1);
    return type < 0 ? frame : frame.substring(type + 1);
  }
}
