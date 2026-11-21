package art.arcane.react.client.data;

import art.arcane.react.client.protocol.BodyEncoding;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientProtocol;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.ServerFrame;
import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A server made of payloads captured from a real burner: REST answers by request path from
 * {@code fixtures/<platform>/index.json}, and the recorded metric sequence {@code stream.json} replayed as
 * {@code Catalog} and {@code Hud} frames.
 */
public final class FixtureServer {
  public final ClientSession session = new ClientSession();
  public final ApiClient api;
  public final HudFeed feed;
  private final String platform;
  private final Map<String, Answer> answers = new HashMap<>();
  private final Set<String> silent = new HashSet<>();
  private final Deque<ClientFrame.Request> queue = new ArrayDeque<>();
  private final List<String> requested = new ArrayList<>();
  private final JsonNode stream;
  /** The game ticks the feed every 50 ms whatever the server sends. */
  private static final long CLIENT_TICK_MS = 50L;
  private static final int STREAM_PERIOD_MS = 250;
  private long now = 1_800_000_000_000L;
  private boolean silenceEverything;
  private int streamed;

  private FixtureServer(String platform) {
    this.platform = platform;
    this.api = new ApiClient(this::send, () -> session.has(ClientCapabilities.API),
        () -> now, Runnable::run);
    this.feed = new HudFeed((ClientFrame frame) -> true,
        () -> session.has(ClientCapabilities.HUD), () -> STREAM_PERIOD_MS);
    JsonNode index = json("index.json");
    Iterator<Map.Entry<String, JsonNode>> fields = index.fields();
    while (fields.hasNext()) {
      Map.Entry<String, JsonNode> field = fields.next();
      answers.put(field.getKey(), new Answer(field.getValue().get("status").asInt(), bytes(field.getValue().get("file")
          .asText())));
    }
    stream = json("stream.json");
  }

  /** {@code paper} or {@code neoforge}, accepted with {@code role}. */
  public static FixtureServer load(String platform, ClientRole role) {
    FixtureServer server = new FixtureServer(platform);
    server.accept(role);
    return server;
  }

  public void accept(ClientRole role) {
    String name = json("00-summary.json").path("data").path("serverName").asText();
    String noun = "paper".equals(platform) ? "Plugin" : "Mod";
    session.accept(new ServerFrame.Accept(ClientProtocol.VERSION, role.mask(), name, platform, noun, "2.2.5", role));
    api.sessionChanged();
    feed.sessionChanged();
  }

  public String platform() {
    return platform;
  }

  public long now() {
    return now;
  }

  /** Answers {@code path} with a captured error body from {@code fixtures/errors}. */
  public void fail(String path, int status, String file) {
    answers.put(path, new Answer(status, resource("/fixtures/errors/" + file)));
  }

  /** Never answers {@code path}, so it stays loading. */
  public void silence(String path) {
    silent.add(path);
  }

  /** Never answers anything, so every request stays loading. */
  public void silenceAll() {
    silent.addAll(answers.keySet());
    silenceEverything = true;
  }

  /** Paths requested so far, in order. */
  public List<String> requested() {
    return requested;
  }

  /** Lets requests go out, answers them, and applies the answers. */
  public void settle() {
    for (int round = 0; round < 8; round++) {
      api.tick(now);
      if (queue.isEmpty()) {
        return;
      }
      while (!queue.isEmpty()) {
        ClientFrame.Request request = queue.poll();
        if (silenceEverything || silent.contains(request.path())) {
          continue;
        }
        Answer answer = answers.get(request.path());
        if (answer == null) {
          answer = new Answer(404, resource("/fixtures/errors/error-404.json"));
        }
        api.received(new ServerFrame.Response(request.id(), answer.status, BodyEncoding.RAW, answer.body));
      }
      api.tick(now);
    }
  }

  public void advance(long ms) {
    now += ms;
  }

  /** Replays the next {@code frames} recorded stream frames; the first call sends the catalog and a keyframe. */
  public void stream(int frames) {
    JsonNode ids = stream.get("ids");
    if (streamed == 0) {
      List<ServerFrame.CatalogEntry> entries = new ArrayList<>();
      for (int index = 0; index < ids.size(); index++) {
        JsonNode id = ids.get(index);
        entries.add(new ServerFrame.CatalogEntry(index, id.get("id").asText(), id.get("name").asText(),
            id.get("unit").asText(), 0));
      }
      feed.catalog(new ServerFrame.Catalog(1, entries));
    }
    JsonNode recorded = stream.get("frames");
    for (int count = 0; count < frames && streamed < recorded.size(); count++, streamed++) {
      JsonNode frame = recorded.get(streamed);
      List<ServerFrame.HudEntry> entries = new ArrayList<>();
      for (JsonNode entry : frame.get("e")) {
        entries.add(new ServerFrame.HudEntry(entry.get(0).asInt(), (float) entry.get(1).asDouble(), entry.get(2).asText(),
            entry.get(3).asText(), entry.get(4).asBoolean()));
      }
      long at = frame.get("t").asLong();
      feed.hud(new ServerFrame.Hud(streamed, at, streamed == 0 ? ServerFrame.Hud.KEYFRAME : 0, entries));
      long next = streamed + 1 < recorded.size() ? recorded.get(streamed + 1).get("t").asLong() : at + CLIENT_TICK_MS;
      for (long tick = at; tick < next; tick += CLIENT_TICK_MS) {
        feed.tick(tick);
      }
    }
  }

  /** Every recorded frame. */
  public void streamAll() {
    stream(Integer.MAX_VALUE);
  }

  private boolean send(ClientFrame frame) {
    if (frame instanceof ClientFrame.Request) {
      ClientFrame.Request request = (ClientFrame.Request) frame;
      requested.add(request.path());
      queue.add(request);
    }
    return true;
  }

  private JsonNode json(String file) {
    try {
      return Json.MAPPER.readTree(bytes(file));
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  private byte[] bytes(String file) {
    return resource("/fixtures/" + platform + "/" + file);
  }

  private static byte[] resource(String resource) {
    try (InputStream stream = FixtureServer.class.getResourceAsStream(resource)) {
      if (stream == null) {
        throw new IllegalStateException("missing " + resource);
      }
      return stream.readAllBytes();
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  private record Answer(int status, byte[] body) {
  }
}
