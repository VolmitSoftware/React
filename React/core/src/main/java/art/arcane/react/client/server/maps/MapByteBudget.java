package art.arcane.react.client.server.maps;

/**
 * A per-player byte allowance refilled at {@code bytesPerSecond}, holding at most one second. A send may overdraw it;
 * the next send waits until the debt is paid back.
 */
final class MapByteBudget {
  private long tokens;
  private long refilledAtMs;

  MapByteBudget(long nowMs, int bytesPerSecond) {
    tokens = Math.max(1, bytesPerSecond);
    refilledAtMs = nowMs;
  }

  synchronized boolean ready(long nowMs, int bytesPerSecond) {
    int rate = Math.max(1, bytesPerSecond);
    long elapsed = Math.max(0L, nowMs - refilledAtMs);
    refilledAtMs = nowMs;
    tokens = Math.min(rate, tokens + (elapsed * rate) / 1000L);
    return tokens > 0L;
  }

  synchronized void spend(int bytes) {
    tokens -= Math.max(0, bytes);
  }
}
