package art.arcane.react.client.screen.health;

import art.arcane.react.client.data.FloatRing;

/**
 * One chart row's points on a time axis. Live: the stream history ring, newest sample at the right edge, one sample per
 * stream period. Range: values from {@code /metrics/range} with gaps as NaN, placed by their timestamps.
 */
final class Series {
  private static final float[] NONE = new float[0];
  private FloatRing ring;
  private long periodMs = 1L;
  private float[] values = NONE;
  private long fromMs;
  private long stepMs = 1L;
  private long toMs;
  private long revision;

  void live(FloatRing history, long period) {
    ring = history;
    periodMs = Math.max(1L, period);
    values = NONE;
    revision++;
  }

  /** Copies {@code raw}; null entries become gaps. Called when a range answer lands. */
  void range(Double[] raw, long from, long step, long to) {
    ring = null;
    values = new float[raw == null ? 0 : raw.length];
    for (int index = 0; index < values.length; index++) {
      Double value = raw[index];
      values[index] = value == null ? Float.NaN : value.floatValue();
    }
    fromMs = from;
    stepMs = Math.max(1L, step);
    toMs = to;
    revision++;
  }

  void clear() {
    ring = null;
    values = NONE;
    revision++;
  }

  boolean isLive() {
    return ring != null;
  }

  int size() {
    return ring != null ? ring.size() : values.length;
  }

  float get(int index) {
    return ring != null ? ring.get(index) : values[index];
  }

  /** Moves whenever the points change, live or fetched. */
  long revision() {
    return ring != null ? revision * 1_000_003L + ring.revision() : revision;
  }

  /** Where sample {@code index} sits across a window of {@code spanMs}: 1 at the right edge, below 0 outside. */
  double position(int index, long spanMs) {
    long age = ring != null ? (ring.size() - 1L - index) * periodMs : toMs - (fromMs + index * stepMs);
    return 1.0 - (double) age / Math.max(1L, spanMs);
  }

  /** The sample nearest {@code position} (as {@link #position}), or -1 when the series has none there. */
  int index(double position, long spanMs) {
    int size = size();
    if (size == 0) {
      return -1;
    }
    double age = (1.0 - position) * spanMs;
    long index = ring != null ? size - 1L - Math.round(age / periodMs)
        : Math.round((toMs - age - fromMs) / (double) stepMs);
    return index < 0 || index >= size ? -1 : (int) index;
  }

  /** The smallest finite value, NaN when there is none. */
  float min() {
    float low = Float.NaN;
    for (int index = 0; index < size(); index++) {
      float value = get(index);
      if (!Float.isNaN(value) && (Float.isNaN(low) || value < low)) {
        low = value;
      }
    }
    return low;
  }

  /** The largest finite value, NaN when there is none. */
  float max() {
    float high = Float.NaN;
    for (int index = 0; index < size(); index++) {
      float value = get(index);
      if (!Float.isNaN(value) && (Float.isNaN(high) || value > high)) {
        high = value;
      }
    }
    return high;
  }

  /** The mean of the finite values, NaN when there is none. */
  float average() {
    double sum = 0.0;
    int count = 0;
    for (int index = 0; index < size(); index++) {
      float value = get(index);
      if (!Float.isNaN(value)) {
        sum += value;
        count++;
      }
    }
    return count == 0 ? Float.NaN : (float) (sum / count);
  }

  /** The newest finite value, NaN when there is none. */
  float latest() {
    for (int index = size() - 1; index >= 0; index--) {
      float value = get(index);
      if (!Float.isNaN(value)) {
        return value;
      }
    }
    return Float.NaN;
  }
}
