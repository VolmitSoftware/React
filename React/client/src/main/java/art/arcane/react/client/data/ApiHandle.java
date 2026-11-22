package art.arcane.react.client.data;

import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.ui.Motion;

import java.util.function.LongSupplier;

/** One cached API resource. Poll it from render; it never blocks. */
public final class ApiHandle<T> {
  /** {@link #status()} when the server never answered in time or the session ended mid-request. */
  public static final int STATUS_UNREACHABLE = 0;

  private final String path;
  private final Class<T> type;
  private final RequestMethod method;
  private final byte[] body;
  private final long maxAgeMs;
  private final LongSupplier clock;
  private volatile State state = State.IDLE;
  private volatile T value;
  private volatile int status;
  private volatile String error = "";
  private volatile long loadedAtMs = Long.MIN_VALUE;
  private volatile long usedAtMs = Long.MIN_VALUE;
  private volatile long revision;
  private volatile boolean stale = true;
  int requestId;
  long sentAtMs;
  private long retryAtMs = Long.MIN_VALUE;

  public ApiHandle(String path, Class<T> type) {
    this(path, type, RequestMethod.GET, new byte[0], Long.MAX_VALUE, Motion::now);
  }

  ApiHandle(String path, Class<T> type, RequestMethod method, byte[] body, long maxAgeMs, LongSupplier clock) {
    this.path = path;
    this.type = type;
    this.method = method;
    this.body = body;
    this.maxAgeMs = maxAgeMs;
    this.clock = clock;
  }

  public String path() {
    return path;
  }

  public Class<T> type() {
    return type;
  }

  public State state() {
    usedAtMs = clock.getAsLong();
    return state;
  }

  /** The last good value, or null before one arrived. */
  public T value() {
    usedAtMs = clock.getAsLong();
    return value;
  }

  /** The HTTP status of the last answer, 0 before one arrived. */
  public int status() {
    return status;
  }

  /** The server's message for the last failed answer, empty otherwise. */
  public String error() {
    return error;
  }

  /** Moves every time a new value lands, so callers can rebuild derived text only then. */
  public long revision() {
    return revision;
  }

  public long ageMs() {
    return loadedAtMs == Long.MIN_VALUE ? Long.MAX_VALUE : clock.getAsLong() - loadedAtMs;
  }

  /** Marks the value stale so the next poll refetches it. */
  public void invalidate() {
    stale = true;
  }

  RequestMethod method() {
    return method;
  }

  byte[] body() {
    return body;
  }

  long maxAgeMs() {
    return maxAgeMs;
  }

  long usedAtMs() {
    return usedAtMs;
  }

  boolean inFlight() {
    return requestId != 0;
  }

  /** True when a poller should fetch it now. */
  boolean due(long nowMs) {
    if (requestId != 0 || nowMs < retryAtMs) {
      return false;
    }
    if (stale) {
      return true;
    }
    return loadedAtMs == Long.MIN_VALUE || nowMs - loadedAtMs >= maxAgeMs;
  }

  void sent(int id, long nowMs) {
    requestId = id;
    sentAtMs = nowMs;
    stale = false;
    if (value == null && state != State.ERROR) {
      state = State.LOADING;
    }
  }

  void loaded(T next, int httpStatus, long nowMs) {
    value = next;
    status = httpStatus;
    error = "";
    loadedAtMs = nowMs;
    requestId = 0;
    revision++;
    state = State.READY;
  }

  /** The server was busy; ask again once {@code retryAt} passes, keeping whatever value is held. */
  void busy(long retryAt) {
    requestId = 0;
    stale = true;
    retryAtMs = retryAt;
  }

  void failed(int httpStatus, String message, long nowMs) {
    status = httpStatus;
    error = message == null ? "" : message;
    loadedAtMs = nowMs;
    requestId = 0;
    state = State.ERROR;
  }

  /** Forgets everything, as after a server switch. */
  void clear() {
    value = null;
    status = 0;
    error = "";
    loadedAtMs = Long.MIN_VALUE;
    requestId = 0;
    stale = true;
    retryAtMs = Long.MIN_VALUE;
    revision++;
    state = State.IDLE;
  }

  public enum State {
    IDLE,
    LOADING,
    READY,
    ERROR
  }
}
