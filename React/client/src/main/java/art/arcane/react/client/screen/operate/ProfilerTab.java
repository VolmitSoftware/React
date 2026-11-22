package art.arcane.react.client.screen.operate;

import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.Access;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.ClientOperateApi;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class ProfilerTab implements ConsoleTab {
  static final int START = 1;
  static final int STOP = 2;
  static final int RESET = 3;
  static final int SNAPSHOT = 4;
  static final int INTERVAL_DOWN = 5;
  static final int INTERVAL_UP = 6;
  static final int THREADS = 7;
  static final int[] INTERVALS = {1, 2, 5, 10, 20, 50, 100, 250, 1000};
  static final String SERVER_THREADS = "server";
  static final String ALL_THREADS = "all";
  static final long LIVE_MS = 1000L;
  static final long IDLE_MS = 5000L;
  private static final int BAR_H = 16;
  private static final int VIEW_H = 14;
  private static final long NOTICE_MS = 4000L;
  /** How long a start or stop answer outranks a polled state that still disagrees with it. */
  private static final long POSTED_MS = 3000L;
  private static volatile String requestedOwner;

  private final OperateApi api;
  private final Supplier<ClientRole> role;
  private final ProfileView profile;
  private final Hits hits = new Hits();
  private final ConfirmBox confirm = new ConfirmBox();
  private final Fitter fitter = new Fitter();
  private final String runningLabel = Lang.get("react.client.operate.profiler.running");
  private final String stoppedLabel = Lang.get("react.client.operate.profiler.stopped");
  private final String startLabel = Lang.get("react.client.operate.profiler.start");
  private final String stopLabel = Lang.get("react.client.operate.profiler.stop");
  private final String resetLabel = Lang.get("react.client.operate.profiler.reset");
  private final String snapshotLabel = Lang.get("react.client.operate.profiler.snapshot");
  private final String serverLabel = Lang.get("react.client.operate.profiler.threads.server");
  private final String allLabel = Lang.get("react.client.operate.profiler.threads.all");
  private final String[] intervalLabels = new String[INTERVALS.length];
  private int x;
  private int y;
  private int w;
  private int h;
  private int intervalIndex = 3;
  private String threads = SERVER_THREADS;
  private boolean synced;
  private ProfileDtos.State shownState;
  private String samplesText = Tokens.MISSING;
  private String durationText = Tokens.MISSING;
  private String hotPath;
  private String treePath;
  private String pathOwner;
  private double pathMin = Double.NaN;
  private OperateApi.Resource<?> pending;
  private int pendingCode;
  private ProfileDtos.State posted;
  private Bodies.State postedOver;
  private long postedAtMs;
  private String noticeText;
  private int noticeColor;
  private long noticeUntil;

  public ProfilerTab() {
    this(new ClientOperateApi(), () -> ReactClient.session().role(), ReactClient.session().ownerNoun());
  }

  ProfilerTab(OperateApi api, Supplier<ClientRole> role, String ownerNoun) {
    this.api = api;
    this.role = role;
    this.profile = new ProfileView(ownerNoun, true);
    for (int index = 0; index < INTERVALS.length; index++) {
      intervalLabels[index] = Lang.get("react.client.operate.profiler.interval", INTERVALS[index]);
    }
  }

  /** Narrows the next opened profiler to one owner, as the Owners tab does when a row is picked. */
  public static void showOwner(String ownerId) {
    requestedOwner = ownerId;
  }

  @Override
  public String id() {
    return "profiler";
  }

  @Override
  public String titleKey() {
    return "react.client.tab.profiler";
  }

  @Override
  public Glyph glyph() {
    return Glyph.PROFILER;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.VIEWER;
  }

  @Override
  public void opened() {
    String owner = requestedOwner;
    if (owner != null) {
      requestedOwner = null;
      profile.owner(owner);
      profile.view(ProfileView.View.HOT);
    }
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    this.x = x;
    this.y = y;
    this.w = w;
    this.h = h;
  }

  ProfileView profile() {
    return profile;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    hits.clear();
    opened();
    finishPending(context);
    OperateApi.Resource<Bodies.State> stateResource = api.get(Bodies.PROFILER, Bodies.State.class, LIVE_MS);
    ProfileDtos.State state = shown(stateResource.value(), context.nowMs());
    boolean running = state != null && state.running();
    long maxAge = running ? LIVE_MS : IDLE_MS;
    syncState(state);

    renderStateBar(draw, context, stateResource, state, running);

    profile.renderBar(draw, context, hits, x, y + BAR_H + 4, w, VIEW_H);
    OperateApi.Resource<Bodies.Owners> owners = api.get(Bodies.PROFILER + "/owners", Bodies.Owners.class, maxAge);
    OperateApi.Resource<?> shown = owners;
    ProfileDtos.Hot hot = null;
    ProfileDtos.Tree tree = null;
    paths();
    if (profile.view() == ProfileView.View.OWNERS) {
      OperateApi.Resource<Bodies.Threads> threadsResource = api.get(Bodies.PROFILER + "/threads", Bodies.Threads.class,
          maxAge);
      profile.threads(threadsResource.value() == null ? null : threadsResource.value().data());
    } else if (profile.view() == ProfileView.View.HOT) {
      OperateApi.Resource<Bodies.Hot> hotResource = api.get(hotPath, Bodies.Hot.class, maxAge);
      hot = hotResource.value() == null ? null : hotResource.value().data();
      shown = hotResource;
    } else if (profile.view() != ProfileView.View.OWNERS) {
      OperateApi.Resource<Bodies.Tree> treeResource = api.get(treePath, Bodies.Tree.class, maxAge);
      tree = treeResource.value() == null ? null : treeResource.value().data();
      shown = treeResource;
    }
    profile.data(owners.value() == null ? null : owners.value().data(), hot, tree);
    int bodyY = y + BAR_H + 4 + VIEW_H + 6;
    int bodyH = y + h - bodyY;
    if (Paint.state(draw, context, shown, x, bodyY, w, bodyH)) {
      profile.renderBody(draw, context, hits, x, bodyY, w, bodyH);
    }
    confirm.render(draw, context, hits, x, y, w, h, fitter);
  }

  private void renderStateBar(UiDraw draw, RenderContext context, OperateApi.Resource<Bodies.State> resource,
                              ProfileDtos.State state, boolean running) {
    Theme theme = context.theme();
    int textY = Paint.textY(draw, y, BAR_H, UiFont.BODY);
    if (state == null) {
      if (resource.state() == ApiHandle.State.ERROR) {
        Paint.error(draw, context, resource.status(), x, textY);
      } else {
        draw.text(Tokens.MISSING, x, textY, theme.sub(), UiFont.BODY);
      }
    } else {
      int dot = running ? Tokens.GOOD : theme.sub();
      draw.fill(x, y + BAR_H / 2 - 2, x + 4, y + BAR_H / 2 + 2, dot);
      String label = running ? runningLabel : stoppedLabel;
      draw.text(label, x + 8, Paint.textY(draw, y, BAR_H, UiFont.CAPTION), running ? Tokens.GOOD : theme.sub(),
          UiFont.CAPTION, true);
      int cursor = x + 8 + draw.textWidth(label, UiFont.CAPTION, true) + 10;
      draw.text(samplesText, cursor, textY, theme.text(), UiFont.BODY, true);
      cursor += draw.textWidth(samplesText, UiFont.BODY, true) + 8;
      draw.text(durationText, cursor, textY, theme.sub(), UiFont.BODY);
    }
    boolean operate = Access.operate(role.get());
    boolean known = state != null;
    int right = x + w;
    int snapW = Paint.buttonWidth(draw, snapshotLabel, Glyph.CAMERA);
    right -= snapW;
    Paint.button(draw, context, hits, right, y + 1, snapW, BAR_H - 2, snapshotLabel, Glyph.CAMERA,
        operate && known && state.samples() > 0L && pending == null, false, SNAPSHOT, 0);
    int resetW = Paint.buttonWidth(draw, resetLabel, Glyph.RESET);
    right -= resetW + 3;
    Paint.button(draw, context, hits, right, y + 1, resetW, BAR_H - 2, resetLabel, Glyph.RESET,
        operate && known && pending == null, false, RESET, 0);
    String runLabel = running ? stopLabel : startLabel;
    int runW = Math.max(Paint.buttonWidth(draw, startLabel, Glyph.PLAY), Paint.buttonWidth(draw, stopLabel, Glyph.STOP));
    right -= runW + 3;
    Paint.button(draw, context, hits, right, y + 1, runW, BAR_H - 2, runLabel, running ? Glyph.STOP : Glyph.PLAY,
        operate && known && pending == null, running, running ? STOP : START, 0);
    boolean editable = operate && !running;
    int threadsW = Math.max(Paint.buttonWidth(draw, serverLabel, null), Paint.buttonWidth(draw, allLabel, null));
    right -= threadsW + 6;
    Paint.button(draw, context, hits, right, y + 1, threadsW, BAR_H - 2,
        SERVER_THREADS.equals(threads) ? serverLabel : allLabel, null, editable, false, THREADS, 0);
    int stepW = 12;
    right -= stepW + 3;
    Paint.button(draw, context, hits, right, y + 2, stepW, BAR_H - 4, "", Glyph.PLUS,
        editable && intervalIndex < INTERVALS.length - 1, false, INTERVAL_UP, 0);
    String interval = intervalLabels[intervalIndex];
    int intervalW = draw.textWidth(interval, UiFont.BODY, true);
    right -= intervalW + 4;
    draw.text(interval, right, textY, editable ? theme.text() : theme.sub(), UiFont.BODY, true);
    right -= stepW + 4;
    Paint.button(draw, context, hits, right, y + 2, stepW, BAR_H - 4, "", Glyph.MINUS, editable && intervalIndex > 0,
        false, INTERVAL_DOWN, 0);
    if (noticeText != null && context.nowMs() < noticeUntil) {
      int noticeY = y + BAR_H + 4 + VIEW_H + 6 - draw.lineHeight(UiFont.CAPTION) - 3;
      Paint.rightText(draw, fitter.fit(draw, noticeText, w / 2, UiFont.CAPTION, false, context.style()), x + w,
          noticeY, noticeColor, UiFont.CAPTION, false);
    }
    context.skin().divider(draw, x, x + w, y + BAR_H + 1, theme);
  }

  /**
   * The polled state, unless a start or stop answered more recently: a poll sent before the button was pressed can
   * land after it, and showing it would offer the same button again.
   */
  private ProfileDtos.State shown(Bodies.State polled, long nowMs) {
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

  private void syncState(ProfileDtos.State state) {
    if (state == null || state == shownState) {
      return;
    }
    shownState = state;
    samplesText = Lang.get("react.client.operate.profiler.samples", Format.count(state.samples()));
    durationText = Format.durationMillis(state.durationMs());
    if (!synced || state.running()) {
      synced = true;
      threads = ALL_THREADS.equals(state.threads()) ? ALL_THREADS : SERVER_THREADS;
      for (int index = 0; index < INTERVALS.length; index++) {
        if (INTERVALS[index] == state.intervalMs()) {
          intervalIndex = index;
        }
      }
    }
  }

  private void paths() {
    String owner = profile.owner();
    double min = profile.minPercent();
    if (hotPath != null && min == pathMin && (owner == null ? pathOwner == null : owner.equals(pathOwner))) {
      return;
    }
    pathOwner = owner;
    pathMin = min;
    String ownerQuery = owner == null ? "" : "&owner=" + URLEncoder.encode(owner, StandardCharsets.UTF_8);
    hotPath = Bodies.PROFILER + "/hot?limit=50" + ownerQuery;
    treePath = Bodies.PROFILER + "/tree?minPercent=" + min + "&maxDepth=64" + ownerQuery;
  }

  private void finishPending(RenderContext context) {
    if (pending == null || pending.state() == ApiHandle.State.LOADING || pending.state() == ApiHandle.State.IDLE) {
      return;
    }
    if (pending.state() == ApiHandle.State.READY) {
      if (pendingCode == SNAPSHOT) {
        Object value = pending.value();
        String label = value instanceof Bodies.Meta && ((Bodies.Meta) value).data() != null
            ? ((Bodies.Meta) value).data().summary() : "";
        notice(Lang.get("react.client.operate.profiler.saved", label), context.theme().sub(), context.nowMs());
      } else if (pending.value() instanceof Bodies.State && ((Bodies.State) pending.value()).data() != null) {
        posted = ((Bodies.State) pending.value()).data();
        postedOver = api.get(Bodies.PROFILER, Bodies.State.class, LIVE_MS).value();
        postedAtMs = context.nowMs();
      }
      api.get(Bodies.PROFILER, Bodies.State.class, LIVE_MS).invalidate();
      api.get(Bodies.PROFILER + "/owners", Bodies.Owners.class, LIVE_MS).invalidate();
    } else {
      notice(Paint.statusText(pending.status()), Tokens.BAD, context.nowMs());
    }
    pending = null;
  }

  private void notice(String text, int color, long nowMs) {
    noticeText = text;
    noticeColor = color;
    noticeUntil = nowMs + NOTICE_MS;
  }

  void act(int code, int arg) {
    if (profile.act(code, arg)) {
      return;
    }
    switch (code) {
      case START:
        control("start");
        break;
      case STOP:
        control("stop");
        break;
      case RESET:
        confirm.open(Lang.get("react.client.operate.profiler.reset.confirm"), null, resetLabel, ConfirmBox.OK, RESET);
        break;
      case SNAPSHOT:
        if (Access.operate(role.get())) {
          Map<String, Object> body = new LinkedHashMap<>();
          body.put("kind", "profile");
          submit(api.send(RequestMethod.POST, Bodies.SNAPSHOTS, body, Bodies.Meta.class), SNAPSHOT);
        }
        break;
      case INTERVAL_DOWN:
        intervalIndex = Math.max(0, intervalIndex - 1);
        break;
      case INTERVAL_UP:
        intervalIndex = Math.min(INTERVALS.length - 1, intervalIndex + 1);
        break;
      case THREADS:
        threads = SERVER_THREADS.equals(threads) ? ALL_THREADS : SERVER_THREADS;
        break;
      default:
        break;
    }
  }

  private void control(String action) {
    if (!Access.operate(role.get())) {
      return;
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("action", action);
    if (action.equals("start")) {
      body.put("intervalMs", INTERVALS[intervalIndex]);
      body.put("threads", threads);
    }
    submit(api.send(RequestMethod.POST, Bodies.PROFILER, body, Bodies.State.class), action.equals("start") ? START : STOP);
  }

  private void submit(OperateApi.Resource<?> request, int code) {
    pending = request;
    pendingCode = code;
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT) {
      return confirm.isOpen();
    }
    int hit = hits.find(event.x(), event.y());
    if (confirm.isOpen()) {
      int code = hit == Hits.NONE ? Hits.NONE : hits.code(hit);
      if (code == ConfirmBox.OK) {
        confirmed();
      } else if (code == ConfirmBox.CANCEL) {
        confirm.close();
      }
      return true;
    }
    if (hit == Hits.NONE) {
      return false;
    }
    act(hits.code(hit), hits.arg(hit));
    return true;
  }

  private void confirmed() {
    confirm.close();
    if (confirm.arg() == RESET) {
      control("reset");
    }
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return !confirm.isOpen() && profile.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    int answer = confirm.key(event);
    if (answer == ConfirmBox.OK) {
      confirmed();
      return true;
    }
    if (answer == ConfirmBox.CANCEL) {
      confirm.close();
      return true;
    }
    return confirm.isOpen();
  }

  Hits hits() {
    return hits;
  }
}
