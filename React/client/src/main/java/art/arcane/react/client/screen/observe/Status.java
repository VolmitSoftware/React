package art.arcane.react.client.screen.observe;

import art.arcane.react.client.ui.Tokens;

/** Status colours from what the server reports; the client sets no thresholds of its own. */
final class Status {
  private Status() {
  }

  /** A world's {@code pressureMode}: NORMAL, PRESSURE or PANIC. */
  static int pressureMode(String mode) {
    if (mode == null) {
      return 0;
    }
    switch (mode) {
      case "NORMAL":
        return Tokens.GOOD;
      case "PRESSURE":
        return Tokens.WARN;
      case "PANIC":
        return Tokens.BAD;
      default:
        return 0;
    }
  }

  /** Tick time against the server's per-world budget and panic thresholds; 0 when either is unknown. */
  static int tickMs(double ms, double budgetMs, double panicMs) {
    if (Double.isNaN(ms) || !(budgetMs > 0.0) || !(panicMs > 0.0)) {
      return 0;
    }
    if (ms >= panicMs) {
      return Tokens.BAD;
    }
    return ms >= budgetMs ? Tokens.WARN : Tokens.GOOD;
  }

  /** Incident mode: NORMAL or ACTIVE. */
  static int incidentState(String state) {
    if ("NORMAL".equals(state)) {
      return Tokens.GOOD;
    }
    return "ACTIVE".equals(state) ? Tokens.BAD : 0;
  }

  static int severity(String severity) {
    if ("CRITICAL".equals(severity)) {
      return Tokens.BAD;
    }
    return "WARNING".equals(severity) ? Tokens.WARN : 0;
  }

  /** An incident contributor's pressure, 0 below its minimum and 1 at its maximum. */
  static int pressure(double pressure) {
    if (pressure >= 1.0) {
      return Tokens.BAD;
    }
    return pressure > 0.0 ? Tokens.WARN : 0;
  }
}
