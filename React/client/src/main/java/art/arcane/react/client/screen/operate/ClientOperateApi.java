package art.arcane.react.client.screen.operate;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.protocol.RequestMethod;

import java.util.HashMap;
import java.util.Map;

/** {@link OperateApi} over the session's {@code ApiClient}. */
final class ClientOperateApi implements OperateApi {
  private final Map<String, HandleResource<?>> resources = new HashMap<>();

  @Override
  @SuppressWarnings("unchecked")
  public <T> Resource<T> get(String path, Class<T> type, long maxAgeMs) {
    HandleResource<T> resource = (HandleResource<T>) resources.get(path);
    if (resource == null || resource.handle.type() != type) {
      resource = new HandleResource<>(ReactClient.api().get(path, type, maxAgeMs));
      resources.put(path, resource);
    } else if (resource.handle.state() != ApiHandle.State.LOADING && resource.handle.ageMs() > maxAgeMs) {
      resource.handle = ReactClient.api().get(path, type, maxAgeMs);
    }
    return resource;
  }

  @Override
  public <T> Resource<T> send(RequestMethod method, String path, Object body, Class<T> type) {
    return new HandleResource<>(ReactClient.api().send(method, path, body, type));
  }

  private static final class HandleResource<T> implements Resource<T> {
    private ApiHandle<T> handle;

    private HandleResource(ApiHandle<T> handle) {
      this.handle = handle;
    }

    @Override
    public ApiHandle.State state() {
      return handle.state();
    }

    @Override
    public T value() {
      return handle.value();
    }

    @Override
    public int status() {
      return handle.status();
    }

    @Override
    public void invalidate() {
      handle.invalidate();
    }
  }
}
