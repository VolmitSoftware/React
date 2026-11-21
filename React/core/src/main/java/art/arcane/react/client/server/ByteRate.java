package art.arcane.react.client.server;

/** Bytes per second over the last ten whole seconds, in one-second buckets. Thread-safe. */
final class ByteRate {
  private static final int SECONDS = 10;

  private final long[] buckets = new long[SECONDS];
  private final long[] stamps = new long[SECONDS];

  synchronized void add(long nowMillis, long bytes) {
    long second = nowMillis / 1000L;
    int slot = (int) (second % SECONDS);
    if (stamps[slot] != second) {
      stamps[slot] = second;
      buckets[slot] = 0L;
    }
    buckets[slot] += bytes;
  }

  synchronized long perSecond(long nowMillis) {
    long second = nowMillis / 1000L;
    long total = 0L;
    for (int slot = 0; slot < SECONDS; slot++) {
      if (second - stamps[slot] < SECONDS) {
        total += buckets[slot];
      }
    }
    return total / SECONDS;
  }
}
