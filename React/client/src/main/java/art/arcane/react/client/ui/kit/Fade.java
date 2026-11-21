package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Motion;

/** A value that eases toward 0 or 1 over a fixed time, for hover, press and selection states. */
public final class Fade {
  private final long durationMs;
  private float value;
  private long lastMs = Long.MIN_VALUE;

  public Fade(long durationMs) {
    this.durationMs = durationMs;
  }

  /** Moves toward {@code on} by the time since the last call and returns the eased value. */
  public float update(long nowMs, boolean on) {
    float target = on ? 1.0F : 0.0F;
    if (Motion.reduced() || durationMs <= 0L || lastMs == Long.MIN_VALUE) {
      value = target;
    } else {
      float step = Math.max(0L, nowMs - lastMs) / (float) durationMs;
      value = on ? Math.min(1.0F, value + step) : Math.max(0.0F, value - step);
    }
    lastMs = nowMs;
    return Motion.Ease.outCubic(value);
  }

  /** Jumps to the end state. */
  public void set(boolean on) {
    value = on ? 1.0F : 0.0F;
  }

  public float value() {
    return value;
  }
}
