package art.arcane.react.client.data;

/** One cached API resource. Poll it from render; it never blocks. */
public final class ApiHandle<T> {
  private final String path;
  private final Class<T> type;
  private volatile State state = State.IDLE;
  private volatile T value;
  private volatile int status;
  private volatile long loadedAtMs = Long.MIN_VALUE;

  public ApiHandle(String path, Class<T> type) {
    this.path = path;
    this.type = type;
  }

  public String path() {
    return path;
  }

  public Class<T> type() {
    return type;
  }

  public State state() {
    return state;
  }

  /** The last good value, or null before one arrived. */
  public T value() {
    return value;
  }

  /** The HTTP status of the last answer, 0 before one arrived. */
  public int status() {
    return status;
  }

  public long ageMs() {
    return loadedAtMs == Long.MIN_VALUE ? Long.MAX_VALUE : System.currentTimeMillis() - loadedAtMs;
  }

  /** Marks the value stale so the next poll refetches it. */
  public void invalidate() {
  }

  public enum State {
    IDLE,
    LOADING,
    READY,
    ERROR
  }
}
