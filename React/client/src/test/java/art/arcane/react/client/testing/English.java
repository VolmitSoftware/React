package art.arcane.react.client.testing;

import art.arcane.react.client.Lang;

import java.util.Map;

/** Installs the bundled English strings, since another test may have left a platform translator in place. */
public final class English {
  private English() {
  }

  public static void install() {
    Map<String, String> strings = Lang.bundledStrings();
    Lang.install((String key, Object[] args) -> {
      String pattern = strings.getOrDefault(key, key);
      return args.length == 0 ? pattern : String.format(pattern, args);
    });
  }
}
