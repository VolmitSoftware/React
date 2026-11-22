package art.arcane.react.client.screen.load.call;

import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.api.web.profiler.SnapshotStore;
import art.arcane.react.client.data.Access;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.kit.Slip;
import com.fasterxml.jackson.databind.JsonNode;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The profiler and its saved captures as the server holds them: polled state, the start, stop and reset requests, and
 * saving, exporting and deleting captures. One request is in flight at a time; its verb and answer go to the slip.
 */
final class Profiler {
  static final int[] INTERVALS = {1, 2, 5, 10, 20, 50, 100, 250, 1000};
  static final int DEFAULT_INTERVAL = 3;
  static final String SERVER_THREADS = "server";
  static final String ALL_THREADS = "all";
  static final long LIVE_MS = 1000L;
  static final long IDLE_MS = 5000L;
  static final long LIST_MS = 5000L;
  static final long FROZEN_MS = Long.MAX_VALUE;
  /** How long a start or stop answer outranks a polled state that still disagrees with it. */
  static final long POSTED_MS = 3000L;

  /** The request in flight. */
  enum Request {
    NONE,
    START,
    STOP,
    RESET,
    SAVE,
    DELETE,
    EXPORT
  }

  private final OperateApi api;
  private final Supplier<ClientRole> role;
  private final Supplier<Slip> slip;
  private final Consumer<String> clipboard;
  private final TraceWords words;
  private Consumer<String> deleted = (String id) -> {
  };
  private int intervalIndex = DEFAULT_INTERVAL;
  private String threads = SERVER_THREADS;
  private boolean synced;
  private ProfileDtos.State state;
  private ProfileDtos.State syncedFrom;
  private ProfileDtos.State posted;
  private TraceBodies.State postedOver;
  private long postedAtMs;
  private OperateApi.Resource<?> pending;
  private Request request = Request.NONE;
  private String requestId;
  private String requestLabel;
  private String samplesText = Tokens.MISSING;
  private String durationText = Tokens.MISSING;
  private String hotPath;
  private String treePath;
  private String pathOwner;
  private double pathMin = Double.NaN;

  Profiler(OperateApi api, Supplier<ClientRole> role, Supplier<Slip> slip, Consumer<String> clipboard,
      TraceWords words) {
    this.api = api;
    this.role = role;
    this.slip = slip;
    this.clipboard = clipboard;
    this.words = words;
  }

  /** Called with a capture's id once the server deleted it. */
  void onDeleted(Consumer<String> listener) {
    deleted = listener;
  }

  /** Lands an answered request and reads the polled state; call once per frame. */
  void tick(long nowMs) {
    finish(nowMs);
    TraceBodies.State polled = stateResource().value();
    state = shown(polled, nowMs);
    sync(state);
  }

  OperateApi.Resource<TraceBodies.State> stateResource() {
    return api.get(TraceBodies.PROFILER, TraceBodies.State.class, LIVE_MS);
  }

  /** The state shown, or null before the first answer. */
  ProfileDtos.State state() {
    return state;
  }

  boolean running() {
    return state != null && state.running();
  }

  long samples() {
    return state == null ? 0L : state.samples();
  }

  String samplesText() {
    return samplesText;
  }

  String durationText() {
    return durationText;
  }

  long maxAge() {
    return running() ? LIVE_MS : IDLE_MS;
  }

  boolean operate() {
    return Access.operate(role.get());
  }

  Request request() {
    return request;
  }

  boolean busy() {
    return pending != null;
  }

  int intervalIndex() {
    return intervalIndex;
  }

  int intervalMs() {
    return INTERVALS[intervalIndex];
  }

  String threads() {
    return threads;
  }

  /** Interval and threads apply to the next start, so they change only while stopped. */
  boolean editable() {
    return operate() && state != null && !state.running();
  }

  void interval(int step) {
    if (editable()) {
      intervalIndex = Math.max(0, Math.min(INTERVALS.length - 1, intervalIndex + step));
    }
  }

  void allThreads(boolean all) {
    if (editable()) {
      threads = all ? ALL_THREADS : SERVER_THREADS;
    }
  }

  boolean canControl() {
    return operate() && state != null && pending == null;
  }

  boolean canSave() {
    return canControl() && state.samples() > 0L;
  }

  boolean canExport(String captureId) {
    return captureId != null && pending == null;
  }

  boolean canDelete(String captureId) {
    return captureId != null && operate() && pending == null;
  }

  void start() {
    if (!canControl() || state.running()) {
      return;
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("action", "start");
    body.put("intervalMs", INTERVALS[intervalIndex]);
    body.put("threads", threads);
    send(api.send(RequestMethod.POST, TraceBodies.PROFILER, body, TraceBodies.State.class), Request.START, null, null,
        words.starting);
  }

  void stop() {
    if (!canControl() || !state.running()) {
      return;
    }
    send(api.send(RequestMethod.POST, TraceBodies.PROFILER, Map.of("action", "stop"), TraceBodies.State.class),
        Request.STOP, null, null, words.stopping);
  }

  void reset() {
    if (!canControl()) {
      return;
    }
    send(api.send(RequestMethod.POST, TraceBodies.PROFILER, Map.of("action", "reset"), TraceBodies.State.class),
        Request.RESET, null, null, words.resetting);
  }

  void save() {
    if (!canSave()) {
      return;
    }
    send(api.send(RequestMethod.POST, TraceBodies.SNAPSHOTS, Map.of("kind", SnapshotStore.PROFILE),
        TraceBodies.Meta.class), Request.SAVE, null, null, words.saving);
  }

  void delete(String captureId, String label) {
    if (!canDelete(captureId)) {
      return;
    }
    send(api.send(RequestMethod.DELETE, TraceBodies.snapshot(captureId), null, TraceBodies.Meta.class),
        Request.DELETE, captureId, label, words.deleting);
  }

  /** Copies capture {@code captureId}'s document, the JSON its export file holds, to the clipboard. */
  void export(String captureId, String label) {
    if (!canExport(captureId)) {
      return;
    }
    send(api.send(RequestMethod.GET, TraceBodies.snapshot(captureId), null, JsonNode.class), Request.EXPORT,
        captureId, label, words.copying);
  }

  OperateApi.Resource<TraceBodies.Listing> listing() {
    return api.get(TraceBodies.PROFILES, TraceBodies.Listing.class, LIST_MS);
  }

  /** The saved profile captures, newest first as the server lists them, or null before the first answer. */
  List<SnapshotStore.Meta> captures() {
    TraceBodies.Listing listing = listing().value();
    return listing == null || listing.data() == null ? null : listing.data().snapshots();
  }

  OperateApi.Resource<TraceBodies.Document> document(String captureId) {
    return api.get(TraceBodies.snapshot(captureId), TraceBodies.Document.class, FROZEN_MS);
  }

  OperateApi.Resource<TraceBodies.Owners> owners() {
    return api.get(TraceBodies.OWNERS, TraceBodies.Owners.class, maxAge());
  }

  OperateApi.Resource<TraceBodies.Threads> threadsResource() {
    return api.get(TraceBodies.THREADS, TraceBodies.Threads.class, maxAge());
  }

  OperateApi.Resource<TraceBodies.Hot> hot(String owner, double minPercent) {
    paths(owner, minPercent);
    return api.get(hotPath, TraceBodies.Hot.class, maxAge());
  }

  OperateApi.Resource<TraceBodies.Tree> tree(String owner, double minPercent) {
    paths(owner, minPercent);
    return api.get(treePath, TraceBodies.Tree.class, maxAge());
  }

  private void paths(String owner, double min) {
    if (hotPath != null && min == pathMin && (owner == null ? pathOwner == null : owner.equals(pathOwner))) {
      return;
    }
    pathOwner = owner;
    pathMin = min;
    String ownerQuery = owner == null ? "" : "&owner=" + URLEncoder.encode(owner, StandardCharsets.UTF_8);
    hotPath = TraceBodies.PROFILER + "/hot?limit=50" + ownerQuery;
    treePath = TraceBodies.PROFILER + "/tree?minPercent=" + min + "&maxDepth=64" + ownerQuery;
  }

  private void send(OperateApi.Resource<?> resource, Request kind, String id, String label, String verb) {
    pending = resource;
    request = kind;
    requestId = id;
    requestLabel = label;
    slip.get().pending(verb);
  }

  /**
   * The polled state, unless a start or stop answered more recently: a poll sent before the button was pressed can
   * land after it, and showing it would offer the same button again.
   */
  private ProfileDtos.State shown(TraceBodies.State polled, long nowMs) {
    ProfileDtos.State fresh = polled == null ? null : polled.data();
    if (posted == null) {
      return fresh;
    }
    if (polled != postedOver && fresh != null
        && (fresh.running() == posted.running() || nowMs - postedAtMs > POSTED_MS)) {
      posted = null;
      return fresh;
    }
    return posted;
  }

  private void sync(ProfileDtos.State value) {
    if (value == null || value == syncedFrom) {
      return;
    }
    syncedFrom = value;
    samplesText = Format.count(value.samples());
    durationText = Format.durationMillis(value.durationMs());
    if (!synced || value.running()) {
      synced = true;
      threads = ALL_THREADS.equals(value.threads()) ? ALL_THREADS : SERVER_THREADS;
      for (int index = 0; index < INTERVALS.length; index++) {
        if (INTERVALS[index] == value.intervalMs()) {
          intervalIndex = index;
        }
      }
    }
  }

  private void finish(long nowMs) {
    if (pending == null || pending.state() == ApiHandle.State.LOADING || pending.state() == ApiHandle.State.IDLE) {
      return;
    }
    OperateApi.Resource<?> answered = pending;
    Request kind = request;
    pending = null;
    request = Request.NONE;
    if (answered.state() != ApiHandle.State.READY) {
      if (answered.status() == ApiHandle.STATUS_UNREACHABLE) {
        slip.get().notConnected();
      } else {
        slip.get().error(words.status(answered.status()));
      }
      return;
    }
    switch (kind) {
      case START:
      case STOP:
      case RESET:
        Object value = answered.value();
        if (value instanceof TraceBodies.State answer && answer.data() != null) {
          if (kind != Request.RESET) {
            posted = answer.data();
            postedOver = stateResource().value();
            postedAtMs = nowMs;
          }
          state = answer.data();
          sync(state);
        }
        stateResource().invalidate();
        owners().invalidate();
        threadsResource().invalidate();
        if (hotPath != null) {
          api.get(hotPath, TraceBodies.Hot.class, maxAge()).invalidate();
          api.get(treePath, TraceBodies.Tree.class, maxAge()).invalidate();
        }
        slip.get().ok(kind == Request.START ? words.started : kind == Request.STOP ? words.stoppedDone
            : words.resetDone);
        break;
      case SAVE:
        Object meta = answered.value();
        String label = meta instanceof TraceBodies.Meta saved && saved.data() != null ? label(saved.data()) : "";
        listing().invalidate();
        slip.get().ok(words.saved(label));
        break;
      case DELETE:
        listing().invalidate();
        slip.get().ok(words.deleted(requestLabel));
        deleted.accept(requestId);
        break;
      case EXPORT:
        Object document = answered.value();
        if (document instanceof JsonNode root) {
          JsonNode body = root.has("data") ? root.get("data") : root;
          clipboard.accept(body.toString());
          slip.get().ok(words.copied(requestLabel));
        } else {
          slip.get().error(words.status(answered.status()));
        }
        break;
      default:
        break;
    }
  }

  /** A capture's name: its label, else its id. */
  static String label(SnapshotStore.Meta meta) {
    return meta.label() == null || meta.label().isBlank() ? meta.id() : meta.label();
  }
}
