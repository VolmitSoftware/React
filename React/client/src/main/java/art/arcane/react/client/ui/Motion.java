package art.arcane.react.client.ui;

import java.util.function.LongSupplier;

/** Time-based animation. Never count frames. */
public final class Motion {
  private static final LongSupplier SYSTEM = () -> System.nanoTime() / 1_000_000L;
  private static volatile LongSupplier clock = SYSTEM;
  private static volatile boolean reduced;

  private Motion() {
  }

  public static long now() {
    return clock.getAsLong();
  }

  /** Replaces the clock, for tests and offscreen shots; null restores the system clock. */
  public static void clock(LongSupplier source) {
    clock = source == null ? SYSTEM : source;
  }

  /** True when the player asked for reduced motion: animations jump to their end state. */
  public static boolean reduced() {
    return reduced;
  }

  public static void reduced(boolean value) {
    reduced = value;
  }

  /** Linear progress 0..1 of an animation that started at {@code startMs}. */
  public static float progress(long startMs, long durationMs) {
    if (reduced || durationMs <= 0L) {
      return 1.0F;
    }
    long elapsed = now() - startMs;
    if (elapsed <= 0L) {
      return 0.0F;
    }
    return elapsed >= durationMs ? 1.0F : (float) elapsed / (float) durationMs;
  }

  /** Per-channel blend from {@code from} at 0 to {@code to} at 1. */
  public static int mix(int from, int to, float t) {
    float clamped = Math.max(0.0F, Math.min(1.0F, t));
    int result = 0;
    for (int shift = 0; shift < 32; shift += 8) {
      int a = (from >>> shift) & 0xFF;
      int b = (to >>> shift) & 0xFF;
      result |= (Math.round(a + (b - a) * clamped) & 0xFF) << shift;
    }
    return result;
  }

  public static final class Ease {
    private Ease() {
    }

    public static float outCubic(float t) {
      float inverse = 1.0F - t;
      return 1.0F - inverse * inverse * inverse;
    }

    public static float inOutCubic(float t) {
      if (t < 0.5F) {
        return 4.0F * t * t * t;
      }
      float inverse = -2.0F * t + 2.0F;
      return 1.0F - inverse * inverse * inverse / 2.0F;
    }
  }
}
