package art.arcane.react.client.screen.load.call;

import art.arcane.react.api.web.profiler.ProfileDtos;
import art.arcane.react.api.web.profiler.SnapshotStore;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.ClientOperateApi;
import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.qa.Qa;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.PaletteEntry;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.screen.load.LoadDimension;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Facts;
import art.arcane.react.client.ui.kit.FlameRows;
import art.arcane.react.client.ui.kit.FocusChain;
import art.arcane.react.client.ui.kit.FootStrip;
import art.arcane.react.client.ui.kit.Inspector;
import art.arcane.react.client.ui.kit.Pane;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.Segments;
import art.arcane.react.client.ui.kit.Sheet;
import art.arcane.react.client.ui.kit.Skeleton;
import art.arcane.react.client.ui.kit.Slip;
import art.arcane.react.client.ui.kit.TextFit;
import art.arcane.react.client.ui.kit.Toggle;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * LOAD's CALL dimension: the profiler's capture controls in the context bar, the CAPTURES list (Live and the saved
 * profile captures) in NAV, one list of the profile in STAGE switched between HOT, TREE, OWNERS and THREADS, and the
 * flame graph with the hovered frame's facts in the INSPECTOR. List and flame share one selection. An {@code owner}
 * route argument narrows the profile to that owner and adds it to the breadcrumb.
 */
public final class CallDimension implements LoadDimension {
  static final String OWNER = "owner";
  /** The parameter old tabs used to hand the profiler an owner. */
  static final String ARGUMENT = "arg";
  static final String VIEW_MEMORY = "call.view";
  private static final int FACT_ROWS = 4;
  private static final int DETAIL_H = Tokens.GRID + Tokens.ROW + FACT_ROWS * Tokens.ROW_FACT;
  private static final ProfileView.View[] WIDE_VIEWS = {ProfileView.View.HOT, ProfileView.View.TREE,
      ProfileView.View.OWNERS, ProfileView.View.THREADS};
  private static final ProfileView.View[] NARROW_VIEWS = ProfileView.View.values();

  private final TraceWords words = new TraceWords();
  private final ProfileView model = new ProfileView();
  private final Profiler profiler;
  private final Supplier<ClientRole> fixedRole;
  private final CaptureControls controls;
  private final Pane nav = new Pane(PaneRole.NAV, true);
  private final CaptureList captures;
  private final Button save;
  private final Button export;
  private final Button delete;
  private final Pane stage = new Pane(PaneRole.STAGE, false);
  private final Segments segments;
  private final ProfileTools tools;
  private final CallList list;
  private final FlameRows stageFlame = new FlameRows();
  private final Button retry;
  private final FootStrip strip = new FootStrip();
  private final Inspector<Detail> inspector = new Inspector<>(false);
  private final FlameRows flame = new FlameRows();
  private final Button unfocus;
  private final Facts facts = new Facts();
  private final Sheet sheet = new Sheet();
  private final FocusChain chain = new FocusChain();
  private final TextFit fit = new TextFit();
  private final List<String> wideLabels = new ArrayList<>();
  private final List<String> narrowLabels = new ArrayList<>();
  private PlaceHost host;
  private Route route = Route.of("load", "call");
  private List<Crumb> crumbs = List.of();
  private String captureId;
  private Columns columns;
  private int toolsX;
  private int toolsY;
  private int toolsW;
  private int toolsH;
  private boolean fallback;
  private boolean wide = true;
  private int depth;
  private int flameAreaY;
  private int flameAreaH;
  private int titleY;
  private OperateApi.Resource<?> stageSource;
  private OperateApi.Resource<?> failing;
  private Detail shownDetail;
  private String titleText = "";
  private int countShown = -1;
  private boolean open;
  private boolean operateShown;
  private final Detail.Sink factSink = (String label, String value) -> {
    facts.add(label, value);
    strip.add(label, value);
  };

  public CallDimension() {
    this(new ClientOperateApi(), null, (String text) -> ReactClient.host().clipboard(text));
  }

  /** {@code role} null reads the role from the console's session. */
  CallDimension(OperateApi api, Supplier<ClientRole> role, Consumer<String> clipboard) {
    fixedRole = role;
    profiler = new Profiler(api, this::role, this::slip, clipboard, words);
    profiler.onDeleted(this::deleted);
    controls = new CaptureControls(profiler, words, this::askReset);
    captures = new CaptureList(profiler, words, this::pickCapture);
    save = new Button(words.save, null, profiler::save);
    export = new Button(words.export, null, this::exportCapture);
    delete = new Button(words.delete, null, this::askDelete);
    for (ProfileView.View view : WIDE_VIEWS) {
      wideLabels.add(words.views[view.ordinal()]);
    }
    for (ProfileView.View view : NARROW_VIEWS) {
      narrowLabels.add(words.views[view.ordinal()]);
    }
    segments = new Segments(wideLabels, this::pickView);
    tools = new ProfileTools(model, profiler, words, this::clearOwner);
    list = new CallList(model, words, this::filterOwner);
    retry = new Button(words.retry, Glyph.RESET, this::retryFailing);
    unfocus = new Button("", Glyph.BACK, () -> model.focusFlame(-1));
    unfocus.weight(ButtonWeight.QUIET);
    stageFlame.bars(0, model.flame());
    flame.bars(0, model.flame());
    stageFlame.onSelect(this::pickBar);
    flame.onSelect(this::pickBar);
    inspector.title(words.flame);
    facts.reserve(FACT_ROWS);
    model.view(ProfileView.View.TREE);
    Qa.register("profiler-cycle", (String[] args) -> new ProfilerCycle(this, args.length == 0 ? 3
        : Integer.parseInt(args[0])));
    Qa.register("trace-captures", (String[] args) -> new CaptureCycle(this, args));
  }

  private ClientRole role() {
    if (fixedRole != null) {
      return fixedRole.get();
    }
    return host == null ? ClientRole.VIEWER : host.session().role();
  }

  private Slip slip() {
    return host == null ? new Slip() : host.slip();
  }

  @Override
  public String id() {
    return "call";
  }

  @Override
  public String titleKey() {
    return "react.client.trace.dimension";
  }

  @Override
  public void attach(PlaceHost value) {
    host = value;
    ProfileView.View remembered = ProfileView.View.of(value.memory().selection(VIEW_MEMORY));
    if (remembered != null) {
      model.view(remembered);
    }
  }

  @Override
  public void opened() {
    open = true;
  }

  @Override
  public void closed() {
    open = false;
    sheet.dismiss();
    chain.blur();
  }

  @Override
  public void dispose() {
    closed();
  }

  @Override
  public void navigate(Route next) {
    String segment = next.segment(2);
    String capture = segment == null || "snapshots".equals(segment) ? null : segment;
    String owner = next.param(OWNER) != null ? next.param(OWNER) : next.param(ARGUMENT);
    if (!same(capture, captureId)) {
      captureId = capture;
      model.clear();
      inspector.clear();
      shownDetail = null;
    }
    if (!same(owner, model.owner())) {
      if (owner != null) {
        model.view(ProfileView.View.HOT);
      }
      model.owner(owner);
    }
    captures.selected(captureId);
    Route base = captureId == null ? Route.of("load", "call") : Route.of("load", "call", captureId);
    route = owner == null ? base : base.with(OWNER, owner);
    List<Crumb> trail = new ArrayList<>();
    trail.add(new Crumb(captureId == null ? words.live : captureLabel(captureId), base));
    if (owner != null) {
      trail.add(new Crumb(model.ownerName(owner), route));
      tools.owner(model.ownerName(owner));
    }
    crumbs = List.copyOf(trail);
    syncSegments();
  }

  private String captureLabel(String id) {
    SnapshotStore.Meta meta = captures.meta(id);
    return meta == null ? id : Profiler.label(meta);
  }

  @Override
  public Route route() {
    return route;
  }

  @Override
  public List<Crumb> crumbs() {
    return crumbs;
  }

  String captureId() {
    return captureId;
  }

  Profiler profiler() {
    return profiler;
  }

  ProfileView model() {
    return model;
  }

  CaptureControls controls() {
    return controls;
  }

  CaptureList captures() {
    return captures;
  }

  CallList list() {
    return list;
  }

  FlameRows flame() {
    return wide ? flame : stageFlame;
  }

  Sheet sheet() {
    return sheet;
  }

  Button saveButton() {
    return save;
  }

  Button exportButton() {
    return export;
  }

  Button deleteButton() {
    return delete;
  }

  Segments segments() {
    return segments;
  }

  Toggle threadsToggle() {
    return tools.threads();
  }

  Inspector<Detail> inspector() {
    return inspector;
  }

  Facts facts() {
    return facts;
  }

  boolean fallback() {
    return fallback;
  }

  PlaceHost host() {
    return host;
  }

  @Override
  public void layout(Columns grid, int x, int y, int w, int h) {
    columns = grid;
    toolsX = x;
    toolsY = y;
    toolsW = w;
    toolsH = h;
    relayout();
  }

  private void relayout() {
    if (columns == null) {
      return;
    }
    boolean operate = profiler.operate();
    controls.layout(operate);
    int top = columns.y();
    int height = columns.h();
    fallback = !controls.fits(toolsW);
    if (fallback) {
      controls.bounds(columns.x(), top, columns.w(), Tokens.CONTEXT);
      top += Tokens.CONTEXT + Tokens.GRID;
      height = Math.max(0, height - Tokens.CONTEXT - Tokens.GRID);
    } else {
      controls.bounds(toolsX, toolsY, toolsW, toolsH);
    }
    controls.layout(operate);
    Columns.Split split = Columns.Split.NAV_STAGE_INSPECTOR;
    columns.depth(columns.width() == Columns.Width.COMPACT ? depth : 0);
    boolean wasWide = wide;
    wide = columns.visible(split, 2);
    if (wide != wasWide) {
      syncSegments();
    }
    layoutNav(split, top, height);
    layoutStage(split, top, height);
    layoutInspector(split, top, height);
    sheet.bounds(columns.x(), columns.y(), columns.w(), columns.h());
    chain.clear();
    for (Component member : new Component[] {controls.slower(), controls.faster(), controls.run(), controls.reset(),
        captures, save, export, delete, segments, tools.threads(), tools.chip(), tools.less(), tools.more(), list, stageFlame, flame,
        unfocus}) {
      if (member.w() > 0) {
        chain.add(member);
      }
    }
  }

  private void layoutNav(Columns.Split split, int top, int height) {
    if (!columns.visible(split, 0)) {
      hide(nav, captures, save, export, delete);
      return;
    }
    nav.bounds(columns.paneX(split, 0), top, columns.paneW(split, 0), height);
    nav.title(words.captures);
    captures.bounds(nav.bodyX(), nav.bodyY(), nav.bodyW(), Math.max(0, nav.bodyH() - Tokens.ROW_FACT));
    int buttonW = (nav.w() - 4 * Tokens.GRID) / 3;
    int buttonY = nav.footY() + (Tokens.ROW_CONTROL - Tokens.TARGET) / 2;
    save.bounds(nav.x() + Tokens.GRID, buttonY, buttonW, Tokens.TARGET);
    export.bounds(nav.x() + 2 * Tokens.GRID + buttonW, buttonY, buttonW, Tokens.TARGET);
    delete.bounds(nav.x() + 3 * Tokens.GRID + 2 * buttonW, buttonY, nav.w() - 4 * Tokens.GRID - 2 * buttonW,
        Tokens.TARGET);
  }

  private void layoutStage(Columns.Split split, int top, int height) {
    if (!columns.visible(split, 1)) {
      hide(stage, segments, tools, tools.threads(), tools.chip(), tools.less(), tools.more(), list, stageFlame, strip,
          retry);
      return;
    }
    stage.bounds(columns.paneX(split, 1), top, columns.paneW(split, 1), height);
    segments.bounds(stage.x() + Tokens.GRID, stage.y(), Math.max(0, stage.w() - 2 * Tokens.GRID), Tokens.PANE_HEAD);
    int toolY = stage.bodyY();
    tools.bounds(stage.x(), toolY, stage.w(), Tokens.ROW_CONTROL);
    int listY = toolY + Tokens.ROW_CONTROL;
    int bottom = stage.y() + stage.h();
    boolean stripShown = !wide;
    int listH = Math.max(0, bottom - listY - (stripShown ? FootStrip.HEIGHT + Tokens.GRID : 0));
    list.bounds(stage.x(), listY, stage.w(), listH);
    stageFlame.bounds(stage.x() + Tokens.GRID, listY + Tokens.ROW_FACT, Math.max(0, stage.w() - 2 * Tokens.GRID),
        Math.max(0, listH - Tokens.ROW_FACT));
    if (stripShown) {
      strip.bounds(stage.x(), bottom - FootStrip.HEIGHT, stage.w(), FootStrip.HEIGHT);
    } else {
      strip.bounds(0, 0, 0, 0);
    }
    int retryW = Reserve.text(words.retry) + 20;
    retry.bounds(stage.x() + Tokens.GRID, listY + Tokens.ROW_FACT + Tokens.ROW, retryW, Tokens.TARGET);
  }

  private void layoutInspector(Columns.Split split, int top, int height) {
    if (!wide) {
      hide(inspector, flame, unfocus, facts);
      return;
    }
    inspector.bounds(columns.paneX(split, 2), top, columns.paneW(split, 2), height);
    unfocus.bounds(inspector.x() + inspector.w() - Tokens.TARGET, inspector.y(), Tokens.TARGET, Tokens.TARGET);
    flameAreaY = inspector.bodyY();
    flameAreaH = Math.max(0, inspector.bodyH() - DETAIL_H);
    flame.bounds(inspector.x() + Tokens.GRID, flameAreaY, Math.max(0, inspector.w() - 2 * Tokens.GRID), flameAreaH);
    titleY = flameAreaY + flameAreaH + Tokens.GRID;
    facts.bounds(inspector.x(), titleY + Tokens.ROW, inspector.w(), FACT_ROWS * Tokens.ROW_FACT);
  }

  private static void hide(Component... members) {
    for (Component member : members) {
      member.bounds(0, 0, 0, 0);
    }
  }

  private void syncSegments() {
    ProfileView.View[] views = wide ? WIDE_VIEWS : NARROW_VIEWS;
    if (wide && model.view() == ProfileView.View.FLAME) {
      model.view(ProfileView.View.TREE);
    }
    segments.labels(wide ? wideLabels : narrowLabels);
    for (int index = 0; index < views.length; index++) {
      if (views[index] == model.view()) {
        segments.selected(index);
      }
    }
  }

  private void pickView(int index) {
    ProfileView.View[] views = wide ? WIDE_VIEWS : NARROW_VIEWS;
    if (index >= 0 && index < views.length) {
      model.view(views[index]);
      if (host != null) {
        host.memory().selection(VIEW_MEMORY, views[index].id);
      }
    }
  }

  private void pickCapture(String id) {
    if (columns != null && columns.width() == Columns.Width.COMPACT) {
      depth = 1;
      relayout();
    }
    go(id, model.owner());
  }

  private void filterOwner(String owner) {
    model.view(ProfileView.View.HOT);
    syncSegments();
    go(captureId, owner);
  }

  private void clearOwner() {
    go(captureId, null);
  }

  private void go(String capture, String owner) {
    Route base = capture == null ? Route.of("load", "call") : Route.of("load", "call", capture);
    Route target = owner == null ? base : base.with(OWNER, owner);
    if (host != null) {
      host.go(target);
    } else {
      navigate(target);
    }
  }

  private void pickBar(int bar) {
    if (bar < 0) {
      return;
    }
    model.selectBar(bar);
    if (model.view() == ProfileView.View.TREE) {
      int row = model.selected(ProfileView.View.TREE);
      if (row >= 0) {
        list.body().reveal(row * Tokens.ROW, (row + 1) * Tokens.ROW);
      }
    }
  }

  private void deleted(String id) {
    if (id != null && id.equals(captureId)) {
      go(null, model.owner());
    }
  }

  private void exportCapture() {
    if (captureId != null) {
      profiler.export(captureId, captureLabel(captureId));
    }
  }

  private void askReset() {
    if (profiler.canControl()) {
      sheet.open(words.resetTitle, words.resetBody(profiler.samplesText()), words.reset, ButtonWeight.DESTRUCTIVE,
          profiler::reset);
    }
  }

  private void askDelete() {
    if (profiler.canDelete(captureId)) {
      String id = captureId;
      String label = captureLabel(id);
      sheet.open(words.deleteTitle, label, words.delete, ButtonWeight.DESTRUCTIVE, () -> profiler.delete(id, label));
    }
  }

  private void retryFailing() {
    if (failing != null) {
      failing.invalidate();
    }
  }

  /** Reads the server and moves data into the model; called once per frame before drawing. */
  void prepare(long nowMs) {
    profiler.tick(nowMs);
    captures.sync();
    ProfileView.View view = model.view();
    ProfileView.View data = view == ProfileView.View.FLAME ? ProfileView.View.TREE : view;
    if (captureId == null) {
      String owner = model.owner();
      OperateApi.Resource<TraceBodies.Owners> owners = profiler.owners();
      OperateApi.Resource<TraceBodies.Tree> tree = profiler.tree(owner, model.minPercent());
      OperateApi.Resource<TraceBodies.Hot> hot = data == ProfileView.View.HOT
          ? profiler.hot(owner, model.minPercent()) : null;
      model.data(owners.value() == null ? null : owners.value().data(),
          hot == null || hot.value() == null ? null : hot.value().data(),
          tree.value() == null ? null : tree.value().data());
      stageSource = data == ProfileView.View.HOT ? hot : data == ProfileView.View.OWNERS ? owners : tree;
      if (data == ProfileView.View.THREADS) {
        OperateApi.Resource<TraceBodies.Threads> threadsResource = profiler.threadsResource();
        model.threads(threadsResource.value() == null ? null : threadsResource.value().data());
        stageSource = threadsResource;
      }
    } else {
      OperateApi.Resource<TraceBodies.Document> document = profiler.document(captureId);
      TraceBodies.Capture capture = document.value() == null ? null : document.value().data();
      ProfileDtos.Profile profile = capture == null ? null : capture.data();
      if (profile != null) {
        model.data(profile.owners(), profile.hot(), profile.tree());
        model.threads(profile.threads());
      }
      stageSource = document;
    }
    FlameRows rows = flame();
    model.flameRows(Math.max(1, rows.h() / FlameRows.ROW_H));
    flame.bars(wide ? model.flame().size() : 0, model.flame());
    stageFlame.bars(wide ? 0 : model.flame().size(), model.flame());
    rows.select(model.selected(ProfileView.View.FLAME));
    if (crumbsStale()) {
      go(captureId, model.owner());
    }
    int count = captures.captures();
    if (count != countShown) {
      countShown = count;
      nav.meta(Integer.toString(count));
    }
  }

  /** True when a crumb still shows an id the server has since named. */
  private boolean crumbsStale() {
    if (crumbs.isEmpty()) {
      return false;
    }
    if (captureId != null && crumbs.get(0).label().equals(captureId) && captures.meta(captureId) != null) {
      return true;
    }
    String owner = model.owner();
    return owner != null && crumbs.size() > 1 && !crumbs.get(1).label().equals(model.ownerName(owner));
  }

  private void inspect(RenderContext context) {
    ProfileView.View view = model.view();
    Detail hovered = null;
    if (view != ProfileView.View.FLAME && list.hover() >= 0) {
      hovered = model.detail(view, list.hover());
    } else {
      FlameRows rows = flame();
      int bar = rows.w() > 0 ? rows.barAt(context.mouseX(), context.mouseY()) : -1;
      if (bar >= 0) {
        hovered = model.detail(ProfileView.View.FLAME, bar);
      }
    }
    if (hovered != null) {
      inspector.preview(hovered);
    } else {
      inspector.leave(context.nowMs());
    }
    inspector.commit(model.detail(view, model.selected(view)));
    Detail shown = inspector.shown(context.nowMs());
    if (shown == shownDetail) {
      return;
    }
    shownDetail = shown;
    facts.clear();
    strip.clear();
    titleText = shown == null ? "" : shown.title();
    if (shown != null) {
      shown.facts(factSink, words);
    }
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (columns == null) {
      return;
    }
    if (controls.run().w() == 0 || profiler.operate() != operateShown) {
      operateShown = profiler.operate();
      relayout();
    }
    prepare(context.nowMs());
    Theme theme = context.theme();
    controls.render(draw, context);
    renderNav(draw, context, theme);
    renderStage(draw, context, theme);
    inspect(context);
    renderInspector(draw, context, theme);
    if (!wide && strip.w() > 0) {
      strip.render(draw, context);
    }
    sheet.render(draw, context);
  }

  private void renderNav(UiDraw draw, RenderContext context, Theme theme) {
    if (nav.w() == 0) {
      return;
    }
    nav.render(draw, context);
    captures.render(draw, context);
    boolean operate = profiler.operate();
    Profiler.Request request = profiler.request();
    save.state(request == Profiler.Request.SAVE ? ControlState.PENDING
        : profiler.canSave() ? ControlState.NORMAL : ControlState.DISABLED);
    export.state(request == Profiler.Request.EXPORT ? ControlState.PENDING
        : profiler.canExport(captureId) ? ControlState.NORMAL : ControlState.DISABLED);
    delete.state(request == Profiler.Request.DELETE ? ControlState.PENDING
        : profiler.canDelete(captureId) ? ControlState.NORMAL : ControlState.DISABLED);
    String refusal = null;
    if (!operate) {
      refusal = words.needsOperator;
    } else if (profiler.busy()) {
      refusal = null;
    } else if (captureId == null) {
      refusal = profiler.samples() <= 0L ? words.nothingMeasured : words.noCaptureSelected;
    }
    if (refusal != null) {
      int lineY = nav.footY() - Tokens.ROW_FACT;
      draw.text(fit.fit(draw, 0, refusal, nav.w() - 2 * Tokens.GRID, UiFont.CAPTION, false), nav.x() + Tokens.GRID,
          Chrome.middle(draw, lineY, Tokens.ROW_FACT, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    }
    save.render(draw, context);
    export.render(draw, context);
    delete.render(draw, context);
  }

  private void renderStage(UiDraw draw, RenderContext context, Theme theme) {
    if (stage.w() == 0) {
      return;
    }
    stage.render(draw, context);
    segments.render(draw, context);
    tools.source(captureId == null, capturedAllThreads());
    tools.render(draw, context);
    ProfileView.View view = model.view();
    ProfileView.View data = view == ProfileView.View.FLAME ? ProfileView.View.TREE : view;
    failing = null;
    if (!model.loaded(data)) {
      if (stageSource != null && stageSource.state() == ApiHandle.State.ERROR) {
        failing = stageSource;
        draw.text(words.status(stageSource.status()), list.x() + Tokens.GRID,
            Chrome.middle(draw, list.rowsY(), Tokens.ROW, UiFont.BODY), Tokens.BAD, UiFont.BODY);
        retry.render(draw, context);
      } else {
        Skeleton.rows(draw, list.x(), list.rowsY(), list.w(), list.h() - Tokens.ROW_FACT, Tokens.ROW, theme);
        Skeleton.sweep(draw, stage.x(), stage.y() + Tokens.PANE_HEAD - 1, stage.w(), theme, context.nowMs());
      }
      return;
    }
    if (model.size(view) == 0) {
      draw.text(words.nothingMeasured, list.x() + Tokens.GRID,
          Chrome.middle(draw, list.rowsY(), Tokens.ROW, UiFont.BODY), theme.sub(), UiFont.BODY);
      return;
    }
    if (view == ProfileView.View.FLAME) {
      stageFlame.render(draw, context);
    } else {
      list.render(draw, context);
    }
  }

  private boolean capturedAllThreads() {
    if (captureId == null) {
      return false;
    }
    OperateApi.Resource<TraceBodies.Document> document = profiler.document(captureId);
    TraceBodies.Capture capture = document.value() == null ? null : document.value().data();
    return capture != null && capture.data() != null && capture.data().profiler() != null
        && Profiler.ALL_THREADS.equals(capture.data().profiler().threads());
  }

  private void renderInspector(UiDraw draw, RenderContext context, Theme theme) {
    if (!wide || inspector.w() == 0) {
      return;
    }
    inspector.render(draw, context);
    if (model.flame().focused()) {
      unfocus.render(draw, context);
    }
    if (!model.loaded(ProfileView.View.TREE)) {
      Skeleton.rows(draw, flame.x(), flameAreaY, flame.w(), flameAreaH, FlameRows.ROW_H, theme);
    } else {
      flame.render(draw, context);
    }
    context.skin().divider(draw, inspector.x() + Tokens.GRID, titleY - Tokens.GRID / 2,
        inspector.x() + inspector.w() - Tokens.GRID, titleY - Tokens.GRID / 2, theme);
    if (!titleText.isEmpty()) {
      draw.text(fit.fit(draw, 1, titleText, inspector.w() - 2 * Tokens.GRID, UiFont.TITLE, true),
          inspector.x() + Tokens.GRID, Chrome.middle(draw, titleY, Tokens.ROW, UiFont.TITLE), theme.text(),
          UiFont.TITLE, true);
    }
    facts.render(draw, context);
  }

  @Override
  public boolean back() {
    if (sheet.isOpen()) {
      sheet.dismiss();
      return true;
    }
    if (columns != null && columns.width() == Columns.Width.COMPACT && depth > 0) {
      depth = 0;
      relayout();
      return true;
    }
    if (model.owner() != null) {
      clearOwner();
      return true;
    }
    if (captureId != null) {
      go(null, null);
      return true;
    }
    return false;
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (sheet.isOpen()) {
      return sheet.mouse(event);
    }
    chain.mouse(event);
    if (controls.mouse(event) || save.mouse(event) || export.mouse(event) || delete.mouse(event)
        || captures.mouse(event) || segments.mouse(event)) {
      return true;
    }
    if (tools.mouse(event)) {
      return true;
    }
    if (failing != null && retry.mouse(event)) {
      return true;
    }
    if (model.view() != ProfileView.View.FLAME && list.mouse(event)) {
      return true;
    }
    if (model.flame().focused() && unfocus.mouse(event)) {
      return true;
    }
    return flameMouse(flame(), event);
  }

  private boolean flameMouse(FlameRows rows, UiMouseEvent event) {
    if (rows.w() == 0 || event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT
        || !rows.contains(event.x(), event.y())) {
      return false;
    }
    int bar = rows.barAt(event.x(), event.y());
    if (bar >= 0 && bar == rows.selected()) {
      model.focusFlame(bar);
      return true;
    }
    return rows.mouse(event);
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (sheet.isOpen()) {
      return true;
    }
    return captures.scroll(mouseX, mouseY, amount) || list.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (sheet.isOpen()) {
      return sheetKey(event);
    }
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    int key = event.key();
    if (key == UiKeys.ESCAPE || key == UiKeys.BACKSPACE) {
      return false;
    }
    if (columns != null && columns.width() == Columns.Width.COMPACT && depth == 0 && chain.current() == captures
        && (key == UiKeys.RIGHT || key == UiKeys.ENTER || key == UiKeys.KP_ENTER)) {
      depth = 1;
      relayout();
      chain.focus(list, true);
      return true;
    }
    if (chain.current() == null && (key == UiKeys.UP || key == UiKeys.DOWN)) {
      chain.focus(list.w() > 0 ? list : captures, true);
    }
    return chain.key(event);
  }

  /** Enter and Space press the sheet's focused button here, since its own chain loses focus as the sheet closes. */
  private boolean sheetKey(UiKeyEvent event) {
    int key = event.key();
    if (event.action() != UiKeyEvent.Action.RELEASE
        && (key == UiKeys.ENTER || key == UiKeys.KP_ENTER || key == UiKeys.SPACE)) {
      Button focused = sheet.focusedButton();
      if (focused != null) {
        focused.activate();
      }
      return true;
    }
    return sheet.key(event);
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return sheet.isOpen();
  }

  @Override
  public void index(PaletteSink sink) {
    sink.add(new PaletteEntry(PaletteEntry.Kind.COMMAND, "trace.run", words.paletteRun,
        () -> profiler.running() ? words.running : words.stopped,
        () -> {
          if (profiler.running()) {
            profiler.stop();
          } else {
            profiler.start();
          }
        }, null));
    sink.add(new PaletteEntry(PaletteEntry.Kind.COMMAND, "trace.save", words.paletteSave, null, profiler::save,
        null));
    sink.add(new PaletteEntry(PaletteEntry.Kind.COMMAND, "trace.reset", words.paletteReset, null, this::askReset,
        null));
    List<SnapshotStore.Meta> saved = profiler.captures();
    if (saved != null) {
      for (SnapshotStore.Meta meta : saved) {
        String id = meta.id();
        sink.add(new PaletteEntry(PaletteEntry.Kind.PLACE, "trace.capture." + id,
            words.dimension + " > " + Profiler.label(meta), null, () -> go(id, null), null));
      }
    }
  }

  @Override
  public String qa(String command, String[] args) {
    if (!"trace-state".equals(command)) {
      return null;
    }
    ProfileDtos.State state = profiler.state();
    return "ok trace-state route=" + route.format() + " running=" + (state != null && state.running()) + " samples="
        + profiler.samples() + " view=" + model.view().id + " rows=" + model.size(model.view()) + " flame="
        + model.flame().size() + " captures=" + captures.captures() + " fallback=" + fallback;
  }

  boolean isOpen() {
    return open;
  }

  private static boolean same(String a, String b) {
    return a == null ? b == null : a.equals(b);
  }
}
