package art.arcane.react.client.screen.operate;

import art.arcane.react.client.ui.Tokens;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Value formatting for the operate tabs. Call it when data arrives, never per frame. */
final class Format {
  private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT);

  private Format() {
  }

  static String percent(double value) {
    if (!Double.isFinite(value)) {
      return Tokens.MISSING;
    }
    return String.format(Locale.ROOT, value >= 10.0D ? "%.1f%%" : "%.2f%%", value);
  }

  static String count(long value) {
    return String.format(Locale.ROOT, "%,d", value);
  }

  static String duration(long millis) {
    long seconds = Math.max(0L, millis / 1000L);
    if (seconds < 60L) {
      return seconds + "s";
    }
    if (seconds < 3600L) {
      return seconds / 60L + "m " + seconds % 60L + "s";
    }
    return seconds / 3600L + "h " + seconds / 60L % 60L + "m";
  }

  static String bytes(long value) {
    if (value < 1024L) {
      return value + " B";
    }
    if (value < 1024L * 1024L) {
      return String.format(Locale.ROOT, "%.1f KB", value / 1024.0D);
    }
    return String.format(Locale.ROOT, "%.1f MB", value / (1024.0D * 1024.0D));
  }

  static String stamp(long epochMs, ZoneId zone) {
    return STAMP.format(Instant.ofEpochMilli(epochMs).atZone(zone));
  }

  /** {@code a.b.c.Type.method} as {@code Type.method}; frames the server already shortened pass through. */
  static String method(String frame) {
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
