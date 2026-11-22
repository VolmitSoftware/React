package art.arcane.react.client.screen;

import java.util.function.Supplier;

/**
 * One palette row: its kind, a stable id, the name searched and shown, a live value or state at the right (null for
 * none), what Enter does, and what Right does (null when Right does nothing).
 */
public record PaletteEntry(Kind kind, String id, String name, Supplier<String> value, Runnable enter, Runnable right) {
  /** The kinds of section 5.5 of the console spec, in their caption order. */
  public enum Kind {
    PLACE,
    FEATURE,
    TWEAK,
    CONFIG,
    ACTION,
    METRIC,
    OWNER,
    WORLD,
    MAP,
    LAYOUT,
    THEME,
    SKIN,
    COMMAND
  }
}
