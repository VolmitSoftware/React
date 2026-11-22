package art.arcane.react.client.screen.load;

import art.arcane.react.client.Lang;

import java.util.ArrayList;
import java.util.List;

/**
 * The chart window shared by the OWNER and WORLD dimensions. It applies to charts only; ranked lists print the
 * server's own window. Five minutes reads the live stream's history, an hour asks {@code /metrics/range}.
 */
public enum LoadWindow {
  MINUTES_5("5m", 5L * 60_000L),
  HOUR_1("1h", 60L * 60_000L);

  private final String id;
  private final long spanMs;

  LoadWindow(String id, long spanMs) {
    this.id = id;
    this.spanMs = spanMs;
  }

  public String id() {
    return id;
  }

  public long spanMs() {
    return spanMs;
  }

  /** The labels of the window switch, in order. */
  public static List<String> labels() {
    List<String> labels = new ArrayList<>();
    for (LoadWindow window : values()) {
      labels.add(Lang.get("react.client.load.window." + window.id));
    }
    return labels;
  }

  /** The next shorter ({@code -1}) or longer ({@code 1}) window, held at the ends. */
  public LoadWindow step(int direction) {
    int next = Math.max(0, Math.min(values().length - 1, ordinal() + direction));
    return values()[next];
  }

  /**
   * The window a route argument names: a window id such as {@code 1h}, or the epoch millisecond an incident started,
   * which picks the shortest window that still reaches back to it. Null for anything else.
   */
  public static LoadWindow parse(String value, long nowMs) {
    if (value == null || value.isEmpty()) {
      return null;
    }
    for (LoadWindow window : values()) {
      if (window.id.equalsIgnoreCase(value)) {
        return window;
      }
    }
    long startedAtMs;
    try {
      startedAtMs = Long.parseLong(value);
    } catch (NumberFormatException notNumber) {
      return null;
    }
    long age = Math.max(0L, nowMs - startedAtMs);
    for (LoadWindow window : values()) {
      if (age <= window.spanMs) {
        return window;
      }
    }
    return values()[values().length - 1];
  }

  /** The window the dimensions share, held by {@link LoadPlace}. */
  public static final class Shared {
    private LoadWindow value = MINUTES_5;

    public LoadWindow get() {
      return value;
    }

    public void set(LoadWindow next) {
      if (next != null) {
        value = next;
      }
    }
  }
}
