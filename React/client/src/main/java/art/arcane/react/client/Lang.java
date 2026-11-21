package art.arcane.react.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Client strings by key. In game the platform's translations answer; offscreen, the bundled {@code en_us.json}.
 * Placeholders are {@code %s} as in the game's lang files.
 */
public final class Lang {
  private static final String RESOURCE = "/assets/react/lang/en_us.json";
  private static volatile Translator translator;

  private Lang() {
  }

  public static String get(String key, Object... args) {
    Translator current = translator;
    if (current == null) {
      current = bundled();
      translator = current;
    }
    return current.translate(key, args);
  }

  /** Installs the platform's translations; a key it cannot resolve yet (before the game loads languages) falls back to the bundled strings. */
  public static void install(Translator value) {
    Translator platform = Objects.requireNonNull(value, "translator");
    Translator fallback = bundled();
    translator = (String key, Object[] args) -> {
      String translated = platform.translate(key, args);
      return translated == null || translated.equals(key) ? fallback.translate(key, args) : translated;
    };
  }

  /** The bundled English strings, parsed from the merged lang file. */
  public static Map<String, String> bundledStrings() {
    try (InputStream stream = Lang.class.getResourceAsStream(RESOURCE)) {
      if (stream == null) {
        return Collections.emptyMap();
      }
      return parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
    } catch (IOException exception) {
      return Collections.emptyMap();
    }
  }

  private static Translator bundled() {
    Map<String, String> strings = bundledStrings();
    return (String key, Object[] args) -> {
      String pattern = strings.getOrDefault(key, key);
      return args.length == 0 ? pattern : String.format(pattern, args);
    };
  }

  /** Parses a flat JSON object of string values. */
  static Map<String, String> parse(String json) {
    Map<String, String> values = new HashMap<>();
    int[] cursor = {skip(json, 0)};
    expect(json, cursor, '{');
    if (peek(json, cursor) == '}') {
      return values;
    }
    while (true) {
      String key = string(json, cursor);
      expect(json, cursor, ':');
      values.put(key, string(json, cursor));
      char next = peek(json, cursor);
      cursor[0]++;
      if (next == '}') {
        return values;
      }
      if (next != ',') {
        throw new IllegalArgumentException("expected , or } at " + (cursor[0] - 1));
      }
    }
  }

  private static String string(String json, int[] cursor) {
    expect(json, cursor, '"');
    StringBuilder out = new StringBuilder();
    int index = cursor[0];
    while (true) {
      char c = json.charAt(index++);
      if (c == '"') {
        break;
      }
      if (c != '\\') {
        out.append(c);
        continue;
      }
      char escape = json.charAt(index++);
      switch (escape) {
        case 'n':
          out.append('\n');
          break;
        case 't':
          out.append('\t');
          break;
        case 'r':
          out.append('\r');
          break;
        case 'b':
          out.append('\b');
          break;
        case 'f':
          out.append('\f');
          break;
        case 'u':
          out.append((char) Integer.parseInt(json.substring(index, index + 4), 16));
          index += 4;
          break;
        default:
          out.append(escape);
          break;
      }
    }
    cursor[0] = index;
    return out.toString();
  }

  private static void expect(String json, int[] cursor, char c) {
    if (peek(json, cursor) != c) {
      throw new IllegalArgumentException("expected " + c + " at " + cursor[0]);
    }
    cursor[0]++;
  }

  private static char peek(String json, int[] cursor) {
    cursor[0] = skip(json, cursor[0]);
    if (cursor[0] >= json.length()) {
      throw new IllegalArgumentException("unexpected end");
    }
    return json.charAt(cursor[0]);
  }

  private static int skip(String json, int index) {
    int position = index;
    while (position < json.length() && Character.isWhitespace(json.charAt(position))) {
      position++;
    }
    return position;
  }

  @FunctionalInterface
  public interface Translator {
    String translate(String key, Object[] args);
  }
}
