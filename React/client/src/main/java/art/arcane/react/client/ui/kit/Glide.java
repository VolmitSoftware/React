package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Motion;

/**
 * The live scroll of a time series: when a sample lands, the newest point enters from one step past the right edge and
 * slides into place over the measured sample period, so the graph moves smoothly between re-rasters.
 */
final class Glide {
  private static final float DEFAULT_PERIOD_MS = 1000.0F;
  private long revision = Long.MIN_VALUE;
  private long arrivedAtMs = Long.MIN_VALUE;
  private float periodMs;

  /** Records the series revision; true when it moved since the last call. */
  boolean arrive(long nextRevision, long nowMs) {
    if (nextRevision == revision) {
      return false;
    }
    if (revision != Long.MIN_VALUE && arrivedAtMs != Long.MIN_VALUE) {
      float interval = Math.max(16.0F, Math.min(10_000.0F, nowMs - arrivedAtMs));
      periodMs = periodMs == 0.0F ? interval : periodMs * 0.7F + interval * 0.3F;
    }
    revision = nextRevision;
    arrivedAtMs = nowMs;
    return true;
  }

  void reset() {
    revision = Long.MIN_VALUE;
  }

  /** How far the newest point has slid in, 0..1; 1 once settled or with reduced motion. */
  float progress(long nowMs) {
    if (Motion.reduced() || periodMs == 0.0F || arrivedAtMs == Long.MIN_VALUE) {
      return 1.0F;
    }
    float period = periodMs > 0.0F ? periodMs : DEFAULT_PERIOD_MS;
    return Math.max(0.0F, Math.min(1.0F, (nowMs - arrivedAtMs) / period));
  }
}
