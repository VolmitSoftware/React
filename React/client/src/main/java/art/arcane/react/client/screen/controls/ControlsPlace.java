package art.arcane.react.client.screen.controls;

import art.arcane.react.api.web.dto.ActionDescriptorDto;
import art.arcane.react.api.web.dto.ConfigNodeDto;
import art.arcane.react.api.web.dto.ConfigSectionDto;
import art.arcane.react.api.web.dto.ControlItemDto;
import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.Access;
import art.arcane.react.client.data.ClientOperateApi;
import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.hud.HudConfig;
import art.arcane.react.client.hud.HudLayout;
import art.arcane.react.client.hud.HudRenderer;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.qa.Qa;
import art.arcane.react.client.qa.QaTask;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.PaletteEntry;
import art.arcane.react.client.screen.PaletteSink;
import art.arcane.react.client.screen.Place;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.Pane;
import art.arcane.react.client.ui.kit.Sheet;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * CONTROLS: change the server and this client. The navigator holds the whole tree (feature categories with their
 * on-counts, tweaks, actions, the server's config, presets and language, and the client's look, HUD, monitor groups
 * and language); the stage holds the chosen node's items and the inspector the shown item. Server sections read the
 * API when the role allows it and the server's settings menu otherwise; monitor groups and language always use the
 * server's menus. One apply rule everywhere: a switch acts at once, a value commits on Enter or blur, Ctrl+Z sends
 * the previous value back.
 */
public final class ControlsPlace implements Place {
  static final String FEATURES = "features";
  static final String TWEAKS = "tweaks";
  static final String ACTIONS = "actions";
  static final String SERVER = "server";
  static final String CLIENT = "client";
  private static final Columns.Split SPLIT = Columns.Split.NAV_STAGE_INSPECTOR;

  private final OperateApi api;
  private final Supplier<HudRenderer> renderer;
  private final ApiControlSource features;
  private final ApiControlSource tweaks;
  private final ApiControlSource config;
  private final MenuControlSource menuSource;
  private final Pane nav = new Pane(PaneRole.NAV, false);
  private final Pane stage = new Pane(PaneRole.STAGE, false);
  private final Pane stageFooted = new Pane(PaneRole.STAGE, true);
  private final Pane inspector = new Pane(PaneRole.INSPECTOR, false);
  private final Pane inspectorFooted = new Pane(PaneRole.INSPECTOR, true);
  private final Rows tree;
  private final Sheet sheet = new Sheet();
  private final Map<String, ControlView> views = new HashMap<>();
  private final List<Tracked> tracked = new ArrayList<>();
  private final List<Tracked> finished = new ArrayList<>();
  private final Host host = new Host();
  private final ScreenClient.Console console = new ScreenClient.Console() {
    @Override
    public void go(Route route) {
      shell.go(route);
    }

    @Override
    public Route route() {
      return shown ? ControlsPlace.this.route() : Route.EMPTY;
    }
  };
  private PlaceHost shell;
  private Columns columns;
  private String node = "features";
  private ControlView view;
  private String viewKey;
  private List<Crumb> crumbs = List.of();
  private Route lastRoute = Route.of("controls");
  private int focus;
  private boolean keyboard;
  private boolean shown;
  private long treeSignature = Long.MIN_VALUE;

  public ControlsPlace() {
    this(new ClientOperateApi(), ReactClient::hud);
  }

  public ControlsPlace(OperateApi api, Supplier<HudRenderer> renderer) {
    this.api = api;
    this.renderer = renderer;
    this.features = new ApiControlSource(api, ApiControlSource.Kind.FEATURES);
    this.tweaks = new ApiControlSource(api, ApiControlSource.Kind.TWEAKS);
    this.config = new ApiControlSource(api, ApiControlSource.Kind.CONFIG);
    this.menuSource = new MenuControlSource(ScreenClient.get().session());
    this.tree = new Rows(new Rows.Listener() {
      @Override
      public void preview(String id) {
      }

      @Override
      public void commit(String id) {
        if (id != null) {
          String[] parts = id.split("/", 2);
          go(parts.length == 1 ? Route.of("controls", parts[0]) : Route.of("controls", parts[0], parts[1]));
          focus = 1;
        }
      }

      @Override
      public void flip(String id, boolean on) {
      }
    });
  }

  public static void install() {
    ScreenClient.install();
    Qa.register("controls-sweep", (String[] args) -> ControlsSweep.start("sweep", args));
    Qa.register("pose", (String[] args) -> ControlsSweep.start("pose", args));
    Qa.register("monitor-sweep", (String[] args) -> ControlsSweep.start("monitor", args));
    Qa.register("language-sweep", (String[] args) -> ControlsSweep.start("language", args));
    Qa.register("menu-sweep", (String[] args) -> ControlsSweep.start("menu", args));
    Qa.register("menu-dump", (String[] args) -> {
      dump(ScreenClient.get().session());
      return QaTask.DONE;
    });
    Qa.register("menu-press", (String[] args) -> {
      MenuSession session = ScreenClient.get().session();
      boolean sent = args.length >= 2 && session.click(session.depth(), args[0], args[1]).state()
          != Request.State.ERROR;
      Qa.log((sent ? "ok" : "FAIL") + " menu-press " + String.join(" ", args));
      return QaTask.DONE;
    });
    Qa.register("menu-input", (String[] args) -> {
      MenuSession session = ScreenClient.get().session();
      boolean sent = args.length >= 2 && session.input(session.depth(), args[0],
          String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length))).state() != Request.State.ERROR;
      Qa.log((sent ? "ok" : "FAIL") + " menu-input " + String.join(" ", args));
      return QaTask.DONE;
    });
  }

  /** Logs the session's levels and the server's screen, tile by tile. */
  static void dump(MenuSession session) {
    Qa.log("menu kind=" + session.kind() + " open=" + session.open() + " depth=" + session.depth() + " levels="
        + session.levels());
    MenuModel current = session.current();
    if (current == null) {
      return;
    }
    Qa.log("menu #" + current.screenId + " " + current.view + " " + current.data);
    for (MenuModel.Tile tile : current.tiles) {
      String data = tile.data().toString();
      Qa.log("menu " + tile.key() + " " + tile.role() + " " + tile.label() + " " + tile.ops().keySet() + " "
          + (data.length() > 160 ? data.substring(0, 160) : data));
    }
  }

  // Place.

  @Override
  public String id() {
    return "controls";
  }

  @Override
  public String titleKey() {
    return "react.client.place.controls";
  }

  @Override
  public Glyph glyph() {
    return Glyph.CONFIG;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.VIEWER;
  }

  @Override
  public void attach(PlaceHost value) {
    shell = value;
    ScreenClient.get().attach(console);
  }

  @Override
  public void opened() {
    shown = true;
    if (view != null) {
      view.opened();
    }
  }

  @Override
  public void closed() {
    shown = false;
    if (view != null) {
      view.closed();
    }
    ScreenClient.get().session().close();
  }

  @Override
  public void dispose() {
    ScreenClient.get().detach(console);
    for (ControlView each : views.values()) {
      each.closed();
    }
    views.clear();
  }

  ClientRole role() {
    return shell == null ? ClientRole.VIEWER : shell.session().role();
  }

  private MenuSession session() {
    return ScreenClient.get().session();
  }

  /** The settings menu serves the server sections now. */
  private boolean menuServes() {
    return session().kind() == MenuSession.Kind.SETTINGS && session().level(0) != null && session().open();
  }

  /** The source of the feature categories for this role. */
  ControlSource featureSource() {
    return !Access.operate(role()) && menuServes() ? menuSource : features;
  }

  ApiControlSource features() {
    return features;
  }

  ApiControlSource tweaks() {
    return tweaks;
  }

  ApiControlSource config() {
    return config;
  }

  @Override
  public void navigate(Route target) {
    Route route = target;
    if ("language".equals(target.segment(2)) && "server".equals(target.param("scope"))) {
      route = Route.of("controls", SERVER, "language");
    }
    String section = route.segment(1);
    int restFrom;
    if (section == null) {
      section = FEATURES;
    }
    switch (section) {
      case TWEAKS:
      case ACTIONS:
        node = section;
        restFrom = 2;
        break;
      case SERVER:
      case CLIENT:
      case FEATURES: {
        String leaf = route.segment(2);
        node = leaf == null ? section + "/" + firstLeaf(section) : section + "/" + leaf;
        restFrom = 3;
        break;
      }
      default:
        node = FEATURES + "/" + firstLeaf(FEATURES);
        restFrom = 2;
        break;
    }
    if (node.endsWith("/")) {
      node = node.substring(0, node.length() - 1);
    }
    ControlView next = viewFor(node);
    if (next != view) {
      if (view != null) {
        view.closed();
      }
      view = next;
      view.opened();
    }
    List<String> rest = new ArrayList<>();
    for (int index = restFrom; index < route.depth(); index++) {
      rest.add(route.segment(index));
    }
    view.navigate(rest, route);
    refreshRoute();
  }

  private String firstLeaf(String section) {
    switch (section) {
      case FEATURES: {
        List<ControlSource.Group> groups = featureSource().groups();
        return groups.isEmpty() ? "" : groups.get(0).id();
      }
      case SERVER:
        if (!Access.admin(role()) && menuServes() && !menuSource.links().isEmpty()) {
          return menuSource.links().get(0).id();
        }
        return ApiControlSource.MAIN;
      default:
        return "look";
    }
  }

  /** The view for {@code key}, made once per source it reads. */
  private ControlView viewFor(String key) {
    String signature = key + "|" + signature(key);
    ControlView cached = views.get(signature);
    if (cached != null) {
      return cached;
    }
    ControlView made = make(key);
    views.put(signature, made);
    return made;
  }

  private String signature(String key) {
    if (key.startsWith(FEATURES)) {
      return featureSource() == menuSource ? "menu" : Access.operate(role()) ? "api" : "read";
    }
    if (key.startsWith(SERVER) || key.equals(TWEAKS) || key.equals(ACTIONS)) {
      return (Access.admin(role()) ? "admin" : Access.operate(role()) ? "operator" : "viewer") + (menuServes() ? "+menu"
          : "");
    }
    return "";
  }

  private ControlView make(String key) {
    String leaf = key.indexOf('/') < 0 ? "" : key.substring(key.indexOf('/') + 1);
    if (key.startsWith(FEATURES)) {
      ControlSource source = featureSource();
      return new ItemsView(host, source, leaf, groupLabel(source, leaf),
          source == features && !Access.operate(role()) ? "operator" : null);
    }
    if (key.equals(TWEAKS)) {
      return new ItemsView(host, tweaks, ApiControlSource.ALL, Lang.get("react.client.controls.node.tweaks"),
          Access.operate(role()) ? null : "operator");
    }
    if (key.equals(ACTIONS)) {
      return new ActionsView(host);
    }
    if (key.startsWith(CLIENT + "/")) {
      switch (leaf) {
        case "hud":
          return new HudView(host, renderer.get());
        case "monitor":
          return new MonitorView(host);
        case "language":
          return new LanguageView(host, "self");
        default:
          return new LookView(host, renderer.get());
      }
    }
    switch (leaf) {
      case "presets":
        if (Access.admin(role())) {
          return new PresetsView(host, config, this::refreshAll);
        }
        return menuServes() ? new PresetsView(host, menuSource, this::refreshAll)
            : new LockedView(host, Lang.get("react.client.controls.node.presets"), "admin");
      case "language":
        return new LanguageView(host, "server");
      case "menu":
        return new GenericMenuView(host);
      default:
        if (Access.admin(role())) {
          return new ItemsView(host, config, ApiControlSource.MAIN, Lang.get("react.client.controls.node.main"),
              null);
        }
        if (menuServes()) {
          return new ItemsView(host, menuSource, leaf, groupLabel(menuSource, leaf), null);
        }
        return new LockedView(host, Lang.get("react.client.controls.node.main"), "admin");
    }
  }

  private String groupLabel(ControlSource source, String group) {
    for (ControlSource.Group known : source.groups()) {
      if (known.id().equals(group)) {
        return known.label();
      }
    }
    if (source == menuSource) {
      for (ControlSource.Group link : menuSource.links()) {
        if (link.id().equals(group)) {
          return link.label();
        }
      }
    }
    return group;
  }

  private void refreshAll() {
    features.refresh();
    tweaks.refresh();
    config.refresh();
  }

  /** Follows the view's own state into the route and the breadcrumb. */
  private void refreshRoute() {
    List<String> segments = new ArrayList<>();
    segments.add("controls");
    for (String part : node.split("/")) {
      if (!part.isEmpty()) {
        segments.add(part);
      }
    }
    int nodeDepth = segments.size();
    List<String> rest = view == null ? List.of() : view.rest();
    segments.addAll(rest);
    Route next = Route.of(segments.toArray(new String[0]));
    if (next.equals(lastRoute) && crumbs.size() == crumbCount(nodeDepth, rest)) {
      return;
    }
    lastRoute = next;
    List<Crumb> out = new ArrayList<>();
    String section = segments.size() > 1 ? segments.get(1) : FEATURES;
    out.add(new Crumb(Lang.get("react.client.controls.node." + section), Route.of("controls", section)));
    if (nodeDepth > 2) {
      out.add(new Crumb(view.stageTitle(), next.prefix(nodeDepth)));
    }
    List<String> labels = view.crumbs();
    for (int index = 0; index < labels.size(); index++) {
      out.add(new Crumb(labels.get(index), next.prefix(Math.min(next.depth(), nodeDepth + index + 1))));
    }
    crumbs = out;
  }

  private int crumbCount(int nodeDepth, List<String> rest) {
    return 1 + (nodeDepth > 2 ? 1 : 0) + (view == null ? 0 : view.crumbs().size());
  }

  @Override
  public Route route() {
    if (view != null) {
      refreshRoute();
    }
    return lastRoute;
  }

  @Override
  public List<Crumb> crumbs() {
    route();
    return crumbs;
  }

  @Override
  public void layout(Columns grid, int toolsX, int toolsY, int toolsW, int toolsH) {
    columns = grid;
  }

  // Tree.

  private void buildTree() {
    ControlSource source = featureSource();
    List<ControlSource.Group> groups = source.groups();
    boolean serverMenu = !Access.admin(role()) && menuServes();
    long signature = (source == menuSource ? 1L : 0L) + (serverMenu ? 2L : 0L) + 31L * node.hashCode();
    for (ControlSource.Group group : groups) {
      signature = signature * 31L + group.id().hashCode() * 7L + group.on() * 131L + group.total();
    }
    ActionDescriptorDto[] actions = actionsView() == null ? null : actionsView().actions();
    signature = signature * 31L + tweaks.controls().length * 17L + (actions == null ? -1 : actions.length);
    if (signature == treeSignature) {
      tree.select(node);
      return;
    }
    treeSignature = signature;
    List<Rows.Row> rows = new ArrayList<>();
    int on = 0;
    int total = 0;
    for (ControlSource.Group group : groups) {
      on += Math.max(0, group.on());
      total += Math.max(0, group.total());
    }
    rows.add(Rows.Row.caption("features", Lang.get("react.client.controls.node.features"),
        groups.isEmpty() ? "" : Lang.get("react.client.controls.on_count", on, total)));
    for (ControlSource.Group group : groups) {
      rows.add(Rows.Row.of(FEATURES + "/" + group.id(), group.label(), group.total() < 0 ? ""
          : group.on() + "/" + group.total()).indent(4));
    }
    rows.add(Rows.Row.of(TWEAKS, Lang.get("react.client.controls.node.tweaks"),
        tweaks.controls().length == 0 ? "" : Integer.toString(tweaks.controls().length)));
    rows.add(Rows.Row.of(ACTIONS, Lang.get("react.client.controls.node.actions"),
        actions == null ? "" : Integer.toString(actions.length)));
    rows.add(Rows.Row.caption(SERVER, Lang.get("react.client.controls.node.server"), ""));
    if (serverMenu) {
      for (ControlSource.Group link : menuSource.links()) {
        rows.add(Rows.Row.of(SERVER + "/" + link.id(), link.label(), "").indent(4));
      }
    } else {
      rows.add(Rows.Row.of(SERVER + "/" + ApiControlSource.MAIN, Lang.get("react.client.controls.node.main"), "")
          .indent(4));
    }
    rows.add(Rows.Row.of(SERVER + "/presets", Lang.get("react.client.controls.node.presets"), "").indent(4));
    rows.add(Rows.Row.of(SERVER + "/language", Lang.get("react.client.controls.node.language"), "").indent(4));
    if (node.equals(SERVER + "/menu")) {
      rows.add(Rows.Row.of(SERVER + "/menu", Lang.get("react.client.controls.node.menu"), "").indent(4));
    }
    rows.add(Rows.Row.caption(CLIENT, Lang.get("react.client.controls.node.client"), ""));
    for (String leaf : new String[] {"look", "hud", "monitor", "language"}) {
      rows.add(Rows.Row.of(CLIENT + "/" + leaf, Lang.get("react.client.controls.node." + leaf), "").indent(4));
    }
    tree.rows(rows);
    tree.select(node);
  }

  private ActionsView actionsView() {
    ControlView made = viewFor(ACTIONS);
    return made instanceof ActionsView actions ? actions : null;
  }

  // Layout and drawing.

  private boolean wide() {
    return columns != null && columns.visible(SPLIT, 2);
  }

  /** The pane slots this frame: navigator, stage and inspector rectangles, or null for a hidden one. */
  private void place() {
    if (columns == null) {
      return;
    }
    if (columns.width() == Columns.Width.COMPACT) {
      columns.depth(focus);
    }
    int y = columns.y();
    int h = columns.h();
    Pane stagePane = view != null && view.stageFoot() ? stageFooted : stage;
    Pane inspectorPane = view != null && view.inspectorFoot() ? inspectorFooted : inspector;
    nav.bounds(columns.paneX(SPLIT, 0), y, columns.paneW(SPLIT, 0), h);
    stagePane.bounds(columns.paneX(SPLIT, 1), y, columns.paneW(SPLIT, 1), h);
    if (wide() || columns.width() == Columns.Width.COMPACT) {
      inspectorPane.bounds(columns.paneX(SPLIT, 2), y, columns.paneW(SPLIT, 2), h);
    } else {
      inspectorPane.bounds(stagePane.x(), y, stagePane.w(), h);
    }
    tree.bounds(nav.bodyX(), nav.bodyY(), nav.bodyW(), nav.bodyH());
    sheet.bounds(columns.x(), y, columns.w(), h);
    if (view != null) {
      view.bounds(stagePane, inspectorPane);
    }
  }

  private boolean navShown() {
    return columns != null && nav.w() > 0 && columns.visible(SPLIT, 0);
  }

  private boolean stageShown() {
    if (columns == null || !columns.visible(SPLIT, 1)) {
      return false;
    }
    return wide() || columns.width() == Columns.Width.COMPACT || focus < 2;
  }

  private boolean inspectorShown() {
    if (columns == null) {
      return false;
    }
    return wide() || columns.width() == Columns.Width.COMPACT ? columns.visible(SPLIT, 2) : focus >= 2;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    poll();
    session().tick(Motion.now());
    if (view == null || node.equals(FEATURES) && !featureSource().groups().isEmpty()) {
      go(Route.of("controls", FEATURES));
    }
    buildTree();
    place();
    tree.focus(focus == 0, keyboard);
    if (navShown()) {
      nav.title(Lang.get("react.client.place.controls"));
      nav.render(draw, context);
      tree.render(draw, context);
    }
    Pane stagePane = view.stageFoot() ? stageFooted : stage;
    Pane inspectorPane = view.inspectorFoot() ? inspectorFooted : inspector;
    if (stageShown()) {
      stagePane.title(view.stageTitle());
      stagePane.meta(view.stageMeta());
      stagePane.render(draw, context);
      view.renderStage(draw, context);
    }
    if (inspectorShown()) {
      inspectorPane.title(view.inspectorTitle());
      inspectorPane.meta(view.inspectorMeta());
      inspectorPane.render(draw, context);
      view.renderInspector(draw, context);
    }
    view.renderOverlay(draw, context);
    sheet.render(draw, context);
  }

  private void poll() {
    for (int index = 0; index < tracked.size(); index++) {
      if (tracked.get(index).request.state() != Request.State.PENDING) {
        finished.add(tracked.remove(index));
        index--;
      }
    }
    for (int index = 0; index < finished.size(); index++) {
      Tracked each = finished.get(index);
      if (each.request.state() == Request.State.OK) {
        each.ok.run();
        if (shell != null && tracked.isEmpty()) {
          shell.slip().ok(Lang.get("react.client.controls.done"));
        }
      } else {
        each.failed.run();
        if (shell != null) {
          String message = each.request.message();
          shell.slip().error(message == null || message.isEmpty() ? Lang.get("react.client.controls.refused")
              : message);
        }
      }
    }
    finished.clear();
  }

  // Input.

  private int paneAt(double x, double y) {
    if (navShown() && nav.contains(x, y)) {
      return 0;
    }
    Pane stagePane = view.stageFoot() ? stageFooted : stage;
    Pane inspectorPane = view.inspectorFoot() ? inspectorFooted : inspector;
    if (inspectorShown() && inspectorPane.contains(x, y)) {
      return 2;
    }
    if (stageShown() && stagePane.contains(x, y)) {
      return 1;
    }
    return -1;
  }

  @Override
  public boolean back() {
    if (sheet.isOpen()) {
      sheet.dismiss();
      return true;
    }
    if (view != null && view.back()) {
      refreshRoute();
      return true;
    }
    if (!wide() && focus > 0) {
      focus--;
      return true;
    }
    return false;
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (view == null) {
      return false;
    }
    if (sheet.isOpen()) {
      return sheet.mouse(event);
    }
    if (event.action() == UiMouseEvent.Action.MOVE) {
      keyboard = false;
    }
    if (event.action() == UiMouseEvent.Action.PRESS) {
      int pane = paneAt(event.x(), event.y());
      if (pane >= 0 && !(pane == 0 && !navShown())) {
        focus = pane;
      }
      keyboard = false;
      if (pane == 0) {
        return tree.mouse(event);
      }
    }
    boolean used = view.mouse(event);
    refreshRoute();
    return used;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (view == null || sheet.isOpen()) {
      return sheet.isOpen();
    }
    if (navShown() && nav.contains(mouseX, mouseY)) {
      return tree.scroll(mouseX, mouseY, amount);
    }
    return view.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (view == null) {
      return false;
    }
    if (sheet.isOpen()) {
      if (event.action() != UiKeyEvent.Action.RELEASE && (event.key() == UiKeys.ENTER
          || event.key() == UiKeys.KP_ENTER || event.key() == UiKeys.SPACE)) {
        pressSheet();
        return true;
      }
      return sheet.key(event);
    }
    boolean down = event.action() != UiKeyEvent.Action.RELEASE;
    if (down) {
      keyboard = true;
    }
    if (down && event.control() && event.key() == UiKeys.Z) {
      undo();
      return true;
    }
    if (focus == 0) {
      if (down && (event.key() == UiKeys.RIGHT || event.key() == UiKeys.ENTER) && tree.cursorId() == null) {
        focus = 1;
        return true;
      }
      if (tree.key(event)) {
        return true;
      }
    } else {
      int pane = focus == 2 ? ControlView.PANE_INSPECTOR : ControlView.PANE_STAGE;
      boolean used = view.key(event, pane);
      refreshRoute();
      if (used) {
        if (down && focus == 1 && (event.key() == UiKeys.ENTER || event.key() == UiKeys.KP_ENTER
            || event.key() == UiKeys.RIGHT) && view.deeper()) {
          focus = 2;
        }
        return true;
      }
    }
    if (!down) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.LEFT:
        if (focus > 0) {
          focus--;
          return true;
        }
        return false;
      case UiKeys.RIGHT:
        if (focus < 2) {
          focus++;
          return true;
        }
        return false;
      case UiKeys.TAB:
        if (event.control()) {
          return false;
        }
        focus = Math.floorMod(focus + (event.shift() ? -1 : 1), 3);
        return true;
      default:
        return false;
    }
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return view != null && !sheet.isOpen() && view.character(codePoint, modifiers);
  }

  /** Presses the sheet's focused button the way a click does. */
  void pressSheet() {
    art.arcane.react.client.ui.kit.Button button = sheet.focusedButton();
    if (button == null) {
      return;
    }
    double x = button.x() + button.w() / 2.0;
    double y = button.y() + button.h() / 2.0;
    sheet.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, UiKeys.MOUSE_LEFT, 0));
    sheet.mouse(new UiMouseEvent(UiMouseEvent.Action.RELEASE, x, y, UiKeys.MOUSE_LEFT, 0));
  }

  /** Ctrl+Z: sends the newest commit's previous value back. */
  void undo() {
    String label = host.undo().pop();
    if (label == null && shell != null) {
      shell.slip().info(Lang.get("react.client.controls.undo.none"));
    }
  }

  // Palette.

  @Override
  public void index(PaletteSink sink) {
    String on = Lang.get("react.client.controls.on");
    String off = Lang.get("react.client.controls.off");
    for (ControlItemDto item : features.controls()) {
      sink.add(new PaletteEntry(PaletteEntry.Kind.FEATURE, "feature:" + item.id, item.name == null ? item.id
          : item.name, () -> state(features, item.id) ? on : off, () -> paletteToggle(features, item.id),
          () -> shell.go(Route.of("controls", FEATURES, category(item), item.id))));
    }
    for (ControlItemDto item : tweaks.controls()) {
      sink.add(new PaletteEntry(PaletteEntry.Kind.TWEAK, "tweak:" + item.id, item.name == null ? item.id : item.name,
          () -> state(tweaks, item.id) ? on : off, () -> paletteToggle(tweaks, item.id),
          () -> shell.go(Route.of("controls", TWEAKS, item.id))));
    }
    ActionsView actions = actionsView();
    ActionDescriptorDto[] listed = actions == null ? null : actions.actions();
    if (listed != null) {
      for (ActionDescriptorDto action : listed) {
        Runnable open = () -> shell.go(Route.of("controls", ACTIONS, action.id));
        sink.add(new PaletteEntry(PaletteEntry.Kind.ACTION, "action:" + action.id, ActionsView.name(action), null,
            () -> {
              open.run();
              if (view instanceof ActionsView shownActions) {
                shownActions.run();
              }
            }, open));
      }
    }
    for (ConfigSectionDto section : config.sections()) {
      for (ConfigNodeDto node : section.nodes == null ? new ConfigNodeDto[0] : section.nodes) {
        if (node == null || node.key == null) {
          continue;
        }
        String label = (node.label == null ? node.key : node.label);
        sink.add(new PaletteEntry(PaletteEntry.Kind.CONFIG, "config:" + node.key, label,
            () -> node.value == null ? "" : String.valueOf(node.value), () -> openConfig(section.name, node.key),
            null));
      }
    }
    HudRenderer hud = renderer.get();
    for (Theme theme : Theme.ALL) {
      sink.add(new PaletteEntry(PaletteEntry.Kind.THEME, "theme:" + theme.id(),
          Lang.get("react.client.theme." + theme.id()), null,
          () -> lookTo(hud, new ClientLook(theme, hud.config().look().style())), null));
    }
    for (Style style : Style.values()) {
      sink.add(new PaletteEntry(PaletteEntry.Kind.SKIN, "skin:" + style.id(),
          Lang.get("react.client.style." + style.id()), null,
          () -> lookTo(hud, new ClientLook(hud.config().look().theme(), style)), null));
    }
    for (HudLayout layout : hud.config().layouts()) {
      sink.add(new PaletteEntry(PaletteEntry.Kind.LAYOUT, "layout:" + layout.name(), layout.name(), null, () -> {
        HudConfig before = hud.config();
        hud.apply(before.withActive(layout.name()));
        host.undo().push(layout.name(), () -> hud.apply(before));
      }, null));
    }
    sink.add(new PaletteEntry(PaletteEntry.Kind.COMMAND, "command:edit-hud",
        Lang.get("react.client.controls.hud.edit"), null, () -> {
          shell.closeConsole();
          hud.openEditor();
        }, null));
    sink.add(new PaletteEntry(PaletteEntry.Kind.COMMAND, "command:toggle-hud",
        Lang.get("react.client.controls.hud.visible"), () -> hud.visible() ? on : off, hud::toggle, null));
    sink.add(new PaletteEntry(PaletteEntry.Kind.COMMAND, "command:reduced-motion",
        Lang.get("react.client.controls.look.motion"), () -> hud.config().reducedMotion() ? on : off, () -> {
          HudConfig before = hud.config();
          hud.apply(before.withReducedMotion(!before.reducedMotion()));
          host.undo().push(Lang.get("react.client.controls.look.motion"), () -> hud.apply(before));
        }, null));
  }

  private void lookTo(HudRenderer hud, ClientLook look) {
    HudConfig before = hud.config();
    hud.apply(before.withLook(look));
    host.undo().push(Lang.get("react.client.controls.node.look"), () -> hud.apply(before));
  }

  private static String category(ControlItemDto item) {
    return item.category == null || item.category.isBlank() ? Lang.get("react.client.controls.other") : item.category;
  }

  private static boolean state(ApiControlSource source, String id) {
    for (ControlItemDto item : source.controls()) {
      if (item.id.equals(id)) {
        return item.enabled;
      }
    }
    return false;
  }

  private void paletteToggle(ApiControlSource source, String id) {
    if (!Access.operate(role())) {
      shell.slip().error(ControlView.role("operator"));
      return;
    }
    boolean next = !state(source, id);
    host.track(source.toggle(source.kind() == ApiControlSource.Kind.TWEAKS ? ApiControlSource.ALL : "", id, next),
        Lang.get("react.client.controls.verb.applying"), () -> host.undo().push(id,
            () -> host.track(source.toggle("", id, !next), Lang.get("react.client.controls.verb.applying"), () -> {
            }, () -> {
            })), () -> {
        });
  }

  private void openConfig(String section, String key) {
    shell.go(Route.of("controls", SERVER, ApiControlSource.MAIN, section));
    if (view instanceof ItemsView items) {
      List<Field> fields = items.editors().fields();
      for (int index = 0; index < fields.size(); index++) {
        if (fields.get(index).key().equals(key)) {
          focus = 2;
          items.editors().startEditing(index);
        }
      }
    }
  }

  // Scripted checks.

  @Override
  public String qa(String command, String[] args) {
    return view == null ? null : view.qa(command, args);
  }

  /** The view on display, for scripted checks. */
  ControlView view() {
    return view;
  }

  ControlsHost host() {
    return host;
  }

  Sheet sheet() {
    return sheet;
  }

  /** Goes to {@code route} through the shell, as a player's click would. */
  void go(Route route) {
    if (shell != null) {
      shell.go(route);
    } else {
      navigate(route);
    }
  }

  /** True while no request this place sent waits for its answer. */
  boolean idle() {
    return tracked.isEmpty() && !session().busy();
  }

  private record Tracked(Request request, Runnable ok, Runnable failed) {
  }

  /** The place as its views see it. */
  private final class Host implements ControlsHost {
    @Override
    public PlaceHost shell() {
      return shell;
    }

    @Override
    public OperateApi api() {
      return api;
    }

    @Override
    public MenuSession menu() {
      return session();
    }

    @Override
    public ClientRole role() {
      return ControlsPlace.this.role();
    }

    @Override
    public Undo undo() {
      return Undo.SESSION;
    }

    @Override
    public void go(Route route) {
      ControlsPlace.this.go(route);
    }

    @Override
    public void track(Request request, String verb, Runnable ok, Runnable failed) {
      tracked.add(new Tracked(request, ok, failed));
      if (shell != null && request.state() == Request.State.PENDING) {
        shell.slip().pending(verb);
      }
    }

    @Override
    public void sheet(String title, String body, String action, ButtonWeight weight, Runnable confirmed) {
      sheet.open(title, body, action, weight, confirmed);
    }

    @Override
    public boolean command(String commandWithoutSlash) {
      return ReactClient.host().command(commandWithoutSlash);
    }
  }

  static long now() {
    return Motion.now();
  }

  /** The console's controls place, or null when CONTROLS is not on display. */
  static ControlsPlace shown() {
    return Qa.screen() instanceof ConsoleScreen console && console.current() instanceof ControlsPlace place ? place
        : null;
  }
}
