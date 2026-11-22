package art.arcane.react.client.screen.load.call;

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

/** Serves captured profiler and snapshot payloads by path and records every request, standing in for the server. */
final class TraceApi implements OperateApi {
  static final ObjectMapper JSON = new ObjectMapper();
  static final String TREE = "/api/v1/profiler/tree?minPercent=0.5&maxDepth=64";
  static final String HOT = "/api/v1/profiler/hot?limit=50";
  static final String CAPTURE = "mwqlxlx9-17aca4";

  private final Map<String, String> gets = new HashMap<>();
  private final Map<String, Reply> sends = new HashMap<>();
  private final Map<String, FakeResource<?>> resources = new HashMap<>();
  private final List<Call> calls = new ArrayList<>();
  private final List<String> fetched = new ArrayList<>();
  private final List<FakeResource<?>> held = new ArrayList<>();
  private boolean hold;

  /** A server with an idle profiler that holds samples, and one saved capture. */
  static TraceApi server() {
    return new TraceApi()
        .get("/api/v1/profiler", "profiler-stop.json")
        .get("/api/v1/profiler/owners", "profiler-owners.json")
        .get(HOT, "profiler-hot.json")
        .get(HOT + "&owner=React", "profiler-hot-owner.json")
        .get(TREE, "profiler-tree.json")
        .get(TREE + "&owner=React", "profiler-tree-owner.json")
        .get("/api/v1/profiler/threads", "profiler-threads.json")
        .get("/api/v1/snapshots?kind=profile", "snapshots-profiles.json")
        .get("/api/v1/snapshots/" + CAPTURE, "snapshot-profile.json")
        .send(RequestMethod.POST, "/api/v1/profiler", 200, "profiler-start.json")
        .send(RequestMethod.POST, "/api/v1/snapshots", 200, "snapshot-create-profile.json")
        .send(RequestMethod.DELETE, "/api/v1/snapshots/" + CAPTURE, 200, "snapshot-delete.json")
        .send(RequestMethod.GET, "/api/v1/snapshots/" + CAPTURE, 200, "snapshot-profile.json");
  }

  /** GET {@code path} answers fixture {@code file}; replaces earlier answers and drops cached values. */
  TraceApi get(String path, String file) {
    gets.put(path, file);
    resources.remove(path);
    return this;
  }

  /** GET {@code path} fails with {@code status}. */
  TraceApi fail(String path, int status) {
    gets.put(path, "!" + status);
    resources.remove(path);
    return this;
  }

  /** {@code method path} answers {@code status} with fixture {@code file}, or no body when null. */
  TraceApi send(RequestMethod method, String path, int status, String file) {
    sends.put(method + " " + path, new Reply(status, file));
    return this;
  }

  /** Leaves sent requests loading until {@link #release}. */
  TraceApi hold() {
    hold = true;
    return this;
  }

  void release() {
    hold = false;
    held.clear();
  }

  List<Call> calls() {
    return calls;
  }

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
    if (file != null && file.startsWith("!")) {
      fresh.error(Integer.parseInt(file.substring(1)));
    } else if (file != null) {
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
    if (hold) {
      held.add(resource);
      resource.pending = reply;
    } else {
      resource.answer(reply);
    }
    return resource;
  }

  /** Answers every held request. */
  void answer() {
    for (FakeResource<?> resource : held) {
      resource.answer(resource.pending);
    }
    held.clear();
  }

  static <T> T read(String file, Class<T> type) {
    try (InputStream stream = TraceApi.class.getResourceAsStream("/trace/" + file)) {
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
    private Reply pending;

    private FakeResource(Class<T> type) {
      this.type = type;
    }

    private void answer(Reply reply) {
      if (reply == null) {
        error(404);
      } else if (reply.status >= 400) {
        error(reply.status);
      } else {
        ready(reply.status, reply.file == null ? null : read(reply.file, type));
      }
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
