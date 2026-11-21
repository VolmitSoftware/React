package art.arcane.react.client.hud;

import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.Tokens;

/** Status colours for samplers that have a server-side meaning of good and bad. */
public final class HudStatus {
  public static final String TPS = "ticks-per-second";
  public static final String MSPT = "tick-time";
  public static final String MEMORY = "memory-used-after-gc";
  public static final String MEMORY_USED = "memory-used";
  public static final String MEMORY_FREE = "memory-free";

  private HudStatus() {
  }

  /** {@link Tokens#GOOD}, {@link Tokens#WARN} or {@link Tokens#BAD}, or 0 when the sampler carries no status. */
  public static int of(String samplerId, HudFeed.Sample sample) {
    if (!sample.available) {
      return 0;
    }
    if (TPS.equals(samplerId)) {
      if (sample.value >= Tokens.TPS_WARN) {
        return Tokens.GOOD;
      }
      return sample.value >= Tokens.TPS_BAD ? Tokens.WARN : Tokens.BAD;
    }
    if (MSPT.equals(samplerId)) {
      return sample.value < Tokens.MSPT_BUDGET ? Tokens.GOOD : Tokens.BAD;
    }
    return 0;
  }

  /** How full a bar for the sampler is, 0..1, or NaN when it has no natural range. */
  public static float fraction(String samplerId, HudFeed.Sample sample, HudData data) {
    if (!sample.available) {
      return Float.NaN;
    }
    if (TPS.equals(samplerId)) {
      return clamp(sample.value / Tokens.TPS_MAX);
    }
    if (MSPT.equals(samplerId)) {
      return clamp(sample.value / Tokens.MSPT_BUDGET);
    }
    if (MEMORY.equals(samplerId) || MEMORY_USED.equals(samplerId)) {
      HudFeed.Sample used = data.sample(MEMORY_USED);
      HudFeed.Sample free = data.sample(MEMORY_FREE);
      if (used.available && free.available && used.value + free.value > 0.0F) {
        return clamp(sample.value / (used.value + free.value));
      }
    }
    return Float.NaN;
  }

  private static float clamp(float value) {
    return Math.max(0.0F, Math.min(1.0F, value));
  }
}
