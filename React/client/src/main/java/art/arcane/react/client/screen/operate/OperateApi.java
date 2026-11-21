package art.arcane.react.client.screen.operate;

import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.protocol.RequestMethod;

/** The slice of the web API the operate tabs use; {@link ClientOperateApi} serves it in game. */
interface OperateApi {
  /** The resource at {@code path}, refetched once older than {@code maxAgeMs}. Call it every frame; it does not block. */
  <T> Resource<T> get(String path, Class<T> type, long maxAgeMs);

  /** One request; {@code body} is serialized to JSON, null for none. */
  <T> Resource<T> send(RequestMethod method, String path, Object body, Class<T> type);

  interface Resource<T> {
    ApiHandle.State state();

    /** The last good value, or null. */
    T value();

    /** The HTTP status of the last answer, 0 before one. */
    int status();

    void invalidate();
  }
}
