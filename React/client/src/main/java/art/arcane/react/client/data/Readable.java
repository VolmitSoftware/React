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
  /** Runtime families named after an owner, whose server name starts with that owner's own spelling. */
  private static final String[] PROPER_FAMILIES = {"network-in-", "network-out-", "packets-in-", "packets-out-",
      "worldgen-mod-"};

  private Readable() {
  }

  /**
   * The label for sampler {@code id}: its lang entry; else, for the per-owner and per-world families the server makes
   * at runtime, the owner or world name; else {@code serverName} (or the id) cleaned.
   */
  public static String label(String id, String serverName) {
    String key = PREFIX + id;
    String named = Lang.get(key);
    if (named != null && !named.equals(key)) {
      return named;
    }
    String server = serverName == null ? "" : serverName.trim();
    if (!server.isEmpty()) {
      if (id.startsWith("mod-") || id.startsWith("plugin-") && !id.startsWith("plugin-api-")) {
        return server;
      }
      if (id.startsWith("world-tick-")) {
        return Lang.get(PREFIX + "family.world_tick", world(server));
      }
      for (String family : PROPER_FAMILIES) {
        if (id.startsWith(family)) {
          return proper(server);
        }
      }
    }
    return clean(server.isEmpty() ? id : server);
  }

  /**
   * The label for sampler {@code id} in a tight cell: its {@code react.client.metric.short.<id>} entry, else
   * {@code label} unchanged.
   */
  public static String compact(String id, String label) {
    String key = PREFIX + "short." + id;
    String named = Lang.get(key);
    return named != null && !named.equals(key) ? named : label;
  }

  /** A world key such as {@code minecraft:the_nether} as {@code The nether}. */
  public static String world(String key) {
    if (key == null || key.isBlank()) {
      return "";
    }
    int colon = key.indexOf(':');
    String path = (colon >= 0 ? key.substring(colon + 1) : key).replace('_', ' ').replace('/', ' ').trim();
    return path.isEmpty() ? key : Character.toUpperCase(path.charAt(0)) + path.substring(1);
  }

  /**
   * The one unit shown beside a value, from a fixed set ({@code ms}, {@code %}, {@code /s}, {@code /min}, {@code /tick},
   * byte sizes and a few nouns): the catalog unit when it is one of them, else the first unit token of the server's
   * display suffix. Tags such as {@code CHK} or {@code SPIKE/m} never reach the screen; count nouns print nothing
   * because the label already names what is counted.
   */
  public static String unit(String id, String suffix, String unit) {
    String measure = unit == null ? "" : unit.trim();
    if (!measure.isEmpty() && !measure.startsWith("bytes")) {
      String mapped = token(measure, true);
      if (mapped != null) {
        return mapped;
      }
    }
    String shown = measure.isEmpty() || measure.startsWith("bytes") ? suffix : Units.shown(suffix, measure);
    if (shown == null || shown.isBlank()) {
      return "";
    }
    for (String word : shown.trim().split("\\s+")) {
      String mapped = token(word, false);
      if (mapped != null && !mapped.isEmpty()) {
        return mapped;
      }
    }
    return "";
  }

  /**
   * One word of a unit as shown, null when it is not a unit (a tag). {@code catalog} is true for the sampler's catalog
   * unit, where a count noun maps to nothing rather than being skipped.
   */
  static String token(String word, boolean catalog) {
    switch (word) {
      case "ms":
      case "%":
      case "ms/s":
      case "/s":
      case "/min":
      case "/h":
      case "/tick":
      case "us":
      case "ticks":
      case "chunks":
      case "B":
      case "KB":
      case "MB":
      case "GB":
      case "TB":
      case "B/s":
      case "KB/s":
      case "MB/s":
      case "GB/s":
        return word;
      case "/m":
        return catalog ? "/min" : word;
      case "ticks/s":
        return "";
      case "ms/t":
        return "ms";
      case "Bytes":
        return "B";
      case "Bytes/s":
        return "B/s";
      case "calls/tick":
      case "op/tick":
        return "/tick";
      default:
        break;
    }
    if (word.endsWith("/s") && word.length() > 2) {
      return "/s";
    }
    if (word.endsWith("/min") || word.endsWith("/m") && word.length() > 2) {
      return "/min";
    }
    if (word.endsWith("/t") || word.endsWith("/tick")) {
      return "/tick";
    }
    if (word.endsWith("/h") && word.length() > 2) {
      return "/h";
    }
    return catalog && word.chars().allMatch(Character::isLetter) ? "" : null;
  }

  /**
   * {@code number} as the sampler prints it: ticks per second with one decimal, whole numbers (counts) without
   * decimals, anything else in the server's sampler format.
   */
  public static String value(String id, double number) {
    if (Double.isNaN(number) || Double.isInfinite(number)) {
      return Format.number(number);
    }
    if ("ticks-per-second".equals(id)) {
      return String.format(Locale.ROOT, "%.1f", number);
    }
    if (number == Math.rint(number) && Math.abs(number) < 1.0E15) {
      return Format.count((long) number);
    }
    return Format.number(number);
  }

  /** A name whose first word is a proper noun kept as the server wrote it, the rest in lower case. */
  private static String proper(String name) {
    String[] words = name.split("\\s+");
    StringBuilder out = new StringBuilder(words[0]);
    for (int index = 1; index < words.length; index++) {
      String word = words[index];
      out.append(' ').append(word.length() > 1 && word.equals(word.toUpperCase(Locale.ROOT)) ? word
          : word.toLowerCase(Locale.ROOT));
    }
    return out.toString();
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
