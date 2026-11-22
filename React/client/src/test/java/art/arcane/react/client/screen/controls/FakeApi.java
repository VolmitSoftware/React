package art.arcane.react.client.screen.controls;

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

/** Captured payloads by path; sends answer at once or wait for {@link #release} while {@link #hold} is set. */
final class FakeApi implements OperateApi {
  static final ObjectMapper JSON = new ObjectMapper();

  record Call(RequestMethod method, String path, Object body) {
  }

  private final Map<String, String> gets = new HashMap<>();
  private final Map<String, Integer> statuses = new HashMap<>();
  private final Map<String, Resource<?>> cached = new HashMap<>();
  private final List<Call> calls = new ArrayList<>();
  private final List<Held<?>> held = new ArrayList<>();
  private boolean hold;

  /** Every captured CONTROLS payload. */
  static FakeApi server() {
    return new FakeApi().get(ControlBodies.FEATURES, "features.json").get(ControlBodies.TWEAKS, "tweaks.json")
        .get(ControlBodies.ACTIONS, "actions.json").get(ControlBodies.CONFIG, "config.json");
  }

  FakeApi get(String path, String file) {
    gets.put(path, file);
    cached.remove(path);
    return this;
  }

  /** Sends to {@code path} answer {@code status}; anything else answers 200 with no body. */
  FakeApi status(String path, int status) {
    statuses.put(path, status);
    return this;
  }

  FakeApi hold(boolean value) {
    hold = value;
    return this;
  }

  /** Answers every held send. */
  void release() {
    for (Held<?> each : held) {
      each.answer();
    }
    held.clear();
  }

  List<Call> calls() {
    return calls;
  }

  @Override
  @SuppressWarnings("unchecked")
  public <T> Resource<T> get(String path, Class<T> type, long maxAgeMs) {
    Resource<?> resource = cached.get(path);
    if (resource == null) {
      String file = gets.get(path);
      Held<T> fresh = new Held<>(file == null ? 404 : 200, file == null ? null : read(file, type));
      fresh.answer();
      cached.put(path, fresh);
      return fresh;
    }
    return (Resource<T>) resource;
  }

  @Override
  public <T> Resource<T> send(RequestMethod method, String path, Object body, Class<T> type) {
    calls.add(new Call(method, path, body));
    Held<T> resource = new Held<>(statuses.getOrDefault(path, 200), null);
    if (hold) {
      held.add(resource);
    } else {
      resource.answer();
    }
    return resource;
  }

  static <T> T read(String file, Class<T> type) {
    try (InputStream stream = FakeApi.class.getResourceAsStream("/operate/" + file)) {
      if (stream == null) {
        throw new IllegalArgumentException("missing fixture " + file);
      }
      return JSON.readValue(stream, type);
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  private final class Held<T> implements Resource<T> {
    private final int code;
    private final T body;
    private ApiHandle.State state = ApiHandle.State.LOADING;

    private Held(int code, T body) {
      this.code = code;
      this.body = body;
    }

    private void answer() {
      state = code >= 400 ? ApiHandle.State.ERROR : ApiHandle.State.READY;
    }

    @Override
    public ApiHandle.State state() {
      return state;
    }

    @Override
    public T value() {
      return state == ApiHandle.State.READY ? body : null;
    }

    @Override
    public int status() {
      return state == ApiHandle.State.LOADING ? 0 : code;
    }

    @Override
    public void invalidate() {
    }
  }
}
