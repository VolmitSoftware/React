package art.arcane.react.client.screen.health;

/**
 * The chart window: the last five minutes come from the live stream's history, the longer ones from the server's
 * metric history at {@code /metrics/range}.
 */
enum HealthWindow {
  FIVE_MINUTES("5m", 300_000L, 0L),
  HOUR("1h", 3_600_000L, 30_000L),
  SIX_HOURS("6h", 21_600_000L, 60_000L),
  DAY("24h", 86_400_000L, 120_000L);

  private final String id;
  private final long spanMs;
  private final long maxAgeMs;

  HealthWindow(String id, long spanMs, long maxAgeMs) {
    this.id = id;
    this.spanMs = spanMs;
    this.maxAgeMs = maxAgeMs;
  }

  /** The id used in routes, session memory and the range request. */
  String id() {
    return id;
  }

  long spanMs() {
    return spanMs;
  }

  /** How long a fetched range stays fresh. */
  long maxAgeMs() {
    return maxAgeMs;
  }

  /** True when the window reads the live stream rather than stored history. */
  boolean live() {
    return this == FIVE_MINUTES;
  }

  /** The window named {@code id}, or {@link #FIVE_MINUTES} for anything else. */
  static HealthWindow of(String id) {
    for (HealthWindow window : values()) {
      if (window.id.equals(id)) {
        return window;
      }
    }
    return FIVE_MINUTES;
  }

  /** The next shorter ({@code step} -1) or longer (+1) window, held at the ends. */
  HealthWindow step(int step) {
    HealthWindow[] all = values();
    return all[Math.max(0, Math.min(all.length - 1, ordinal() + step))];
  }
}
