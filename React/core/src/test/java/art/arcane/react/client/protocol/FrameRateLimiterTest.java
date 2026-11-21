package art.arcane.react.client.protocol;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FrameRateLimiterTest {
  @Test
  void admitsFortyFramesPerSecond() {
    FrameRateLimiter limiter = new FrameRateLimiter();
    for (int index = 0; index < FrameLimits.MAX_FRAMES_PER_SECOND; index++) {
      assertEquals(FrameRateLimiter.Verdict.ACCEPT, limiter.admit(1000L + index, 10));
    }
    assertEquals(FrameRateLimiter.Verdict.DROP, limiter.admit(1500L, 10));
    assertEquals(FrameRateLimiter.Verdict.ACCEPT, limiter.admit(2001L, 10));
  }

  @Test
  void oversizedPayloadIsAViolation() {
    FrameRateLimiter limiter = new FrameRateLimiter();
    assertEquals(FrameRateLimiter.Verdict.ACCEPT, limiter.admit(0L, FrameLimits.MAX_C2S_PAYLOAD_BYTES));
    assertEquals(FrameRateLimiter.Verdict.DROP, limiter.admit(0L, FrameLimits.MAX_C2S_PAYLOAD_BYTES + 1));
  }

  @Test
  void threeViolationsInTenSecondsReset() {
    FrameRateLimiter limiter = new FrameRateLimiter();
    assertEquals(FrameRateLimiter.Verdict.DROP, limiter.violation(0L, "a"));
    assertEquals(FrameRateLimiter.Verdict.DROP, limiter.violation(4000L, "b"));
    assertEquals(FrameRateLimiter.Verdict.RESET, limiter.violation(9000L, "c"));
    FrameRateLimiter spread = new FrameRateLimiter();
    assertEquals(FrameRateLimiter.Verdict.DROP, spread.violation(0L, "a"));
    assertEquals(FrameRateLimiter.Verdict.DROP, spread.violation(6000L, "b"));
    assertEquals(FrameRateLimiter.Verdict.DROP, spread.violation(12_000L, "c"));
    assertEquals("3 client protocol violations, last: c", spread.summary());
  }
}
