package art.arcane.react.client.screen.operate;

import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.protocol.RequestMethod;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Serves captured server payloads by path and records every request, standing in for {@code ApiClient}. */
final class FakeOperateApi implements OperateApi {
  static final ObjectMapper JSON = new ObjectMapper();

  private final Map<String, String> gets = new HashMap<>();
  private final Map<String, Reply> sends = new HashMap<>();
  private final Map<String, FakeResource<?>> resources = new HashMap<>();
  private final List<Call> calls = new ArrayList<>();
  private final List<String> fetched = new ArrayList<>();

  /** GET {@code path} answers fixture {@code file}; replaces earlier answers and drops cached values. */
  FakeOperateApi get(String path, String file) {
    gets.put(path, file);
    resources.remove(path);
    return this;
  }

  /** {@code method path} answers {@code status} with fixture {@code file}, or no body when null. */
  FakeOperateApi send(RequestMethod method, String path, int status, String file) {
    sends.put(method + " " + path, new Reply(status, file));
    return this;
  }

  List<Call> calls() {
    return calls;
  }

  /** Paths in the order their values were loaded. */
  List<String> fetched() {
    return fetched;
  }

  @Override
  @SuppressWarnings("unchecked")
  public <T> Resource<T> get(String path, Class<T> type, long maxAgeMs) {
    FakeResource<T> resource = (FakeResource<T>) resources.get(path);
    if (resource != null && resource.type == type && !resource.stale) {
      return resource;
    }
    String file = gets.get(path);
    FakeResource<T> fresh = new FakeResource<>(type);
    if (file != null) {
      fresh.ready(200, read(file, type));
      fetched.add(path);
    }
    resources.put(path, fresh);
    return fresh;
  }

  @Override
  public <T> Resource<T> send(RequestMethod method, String path, Object body, Class<T> type) {
    calls.add(new Call(method, path, body));
    Reply reply = sends.get(method + " " + path);
    FakeResource<T> resource = new FakeResource<>(type);
    if (reply == null) {
      resource.error(404);
    } else if (reply.status >= 400) {
      resource.error(reply.status);
    } else {
      resource.ready(reply.status, reply.file == null ? null : read(reply.file, type));
    }
    return resource;
  }

  static <T> T read(String file, Class<T> type) {
    try (InputStream stream = FakeOperateApi.class.getResourceAsStream("/operate/" + file)) {
      if (stream == null) {
        throw new IllegalArgumentException("missing fixture " + file);
      }
      return JSON.readValue(stream, type);
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  record Call(RequestMethod method, String path, Object body) {
    @SuppressWarnings("unchecked")
    Map<String, Object> map() {
      return (Map<String, Object>) body;
    }
  }

  private record Reply(int status, String file) {
  }

  private static final class FakeResource<T> implements Resource<T> {
    private final Class<T> type;
    private ApiHandle.State state = ApiHandle.State.LOADING;
    private T value;
    private int status;
    private boolean stale;

    private FakeResource(Class<T> type) {
      this.type = type;
    }

    private void ready(int code, T body) {
      state = ApiHandle.State.READY;
      status = code;
      value = body;
    }

    private void error(int code) {
      state = ApiHandle.State.ERROR;
      status = code;
    }

    @Override
    public ApiHandle.State state() {
      return state;
    }

    @Override
    public T value() {
      return value;
    }

    @Override
    public int status() {
      return status;
    }

    @Override
    public void invalidate() {
      stale = true;
    }
  }
}
