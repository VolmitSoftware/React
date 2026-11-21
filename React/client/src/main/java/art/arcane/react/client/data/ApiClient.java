package art.arcane.react.client.data;

import art.arcane.react.client.protocol.RequestMethod;

/** The web API over {@code Request} and {@code Response} frames, cached per path. */
public final class ApiClient {
  /** Registers frame listeners; called once from {@code ReactClient.init}. */
  public void install() {
  }

  public void tick(long nowMs) {
  }

  /** A handle that refetches {@code path} once its value is older than {@code maxAgeMs}. */
  public <T> ApiHandle<T> get(String path, Class<T> type, long maxAgeMs) {
    return new ApiHandle<>(path, type);
  }

  /** A one-shot request; {@code body} is serialized to JSON, null for none. */
  public <T> ApiHandle<T> send(RequestMethod method, String path, Object body, Class<T> type) {
    return new ApiHandle<>(path, type);
  }
}
