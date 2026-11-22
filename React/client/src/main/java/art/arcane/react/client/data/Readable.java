package art.arcane.react.client.data;

import art.arcane.react.client.Lang;

import java.util.Locale;
import java.util.Set;

/**
 * Readable names and units for every surface, so no screen prints a raw sampler id or a chat-bar tag. Labels come from
 * {@code react.client.metric.<id>} in the {@code names} lang part, else from the server's name cleaned. Call it when
 * data arrives, never per frame.
 */
public final class Readable {
  private static final String PREFIX = "react.client.metric.";
  /** Name words that are units; they leave the label because the unit prints beside the value. */
  private static final Set<String> UNIT_WORDS = Set.of("ms", "millis", "percent", "pct", "mb", "gb", "kb", "bytes",
      "hz");
  /** Chat-bar tags the server appends to display suffixes. */
  private static final Set<String> TAGS = Set.of("CHK", "TOPC", "RBURST", "RBURST/m");

  private Readable() {
  }

  /** The label for sampler {@code id}: its lang entry, else {@code serverName} (or the id) cleaned. */
  public static String label(String id, String serverName) {
    String key = PREFIX + id;
    String named = Lang.get(key);
    if (named != null && !named.equals(key)) {
      return named;
    }
    return clean(serverName == null || serverName.isBlank() ? id : serverName);
  }

  /** The unit shown beside a value: the catalog unit when the server names one, else the suffix without tags. */
  public static String unit(String id, String suffix, String unit) {
    String shown = Units.shown(suffix, unit);
    if (shown == null || shown.isEmpty()) {
      return "";
    }
    StringBuilder out = new StringBuilder();
    for (String word : shown.trim().split("\\s+")) {
      if (TAGS.contains(word) || word.equalsIgnoreCase("p95") || word.equalsIgnoreCase("p99")) {
        continue;
      }
      if (out.length() > 0) {
        out.append(' ');
      }
      out.append(word);
    }
    return out.toString();
  }

  /** {@code number} in the server's sampler format. */
  public static String value(String id, double number) {
    return Format.number(number);
  }

  /**
   * {@code raw} split on case changes, hyphens, underscores and dots, in sentence case, with unit words removed:
   * {@code tickTimeMs} and {@code tick-time-ms} both read {@code Tick time}.
   */
  public static String clean(String raw) {
    if (raw == null || raw.isBlank()) {
      return "";
    }
    StringBuilder words = new StringBuilder();
    StringBuilder word = new StringBuilder();
    char previous = 0;
    for (int index = 0; index < raw.length(); index++) {
      char character = raw.charAt(index);
      boolean separator = character == '-' || character == '_' || character == '.' || character == ' ';
      boolean boundary = Character.isUpperCase(character) && previous != 0 && Character.isLowerCase(previous);
      if (separator || boundary) {
        flush(words, word);
      }
      if (!separator) {
        word.append(character);
      }
      previous = character;
    }
    flush(words, word);
    if (words.length() == 0) {
      return raw;
    }
    return Character.toUpperCase(words.charAt(0)) + words.substring(1);
  }

  private static void flush(StringBuilder words, StringBuilder word) {
    if (word.length() == 0) {
      return;
    }
    String text = word.toString();
    word.setLength(0);
    String lower = text.toLowerCase(Locale.ROOT);
    if (UNIT_WORDS.contains(lower)) {
      return;
    }
    if (words.length() > 0) {
      words.append(' ');
    }
    boolean acronym = text.length() > 1 && text.equals(text.toUpperCase(Locale.ROOT)) && !lower.matches("p\\d+");
    words.append(acronym ? text : lower);
  }
}
