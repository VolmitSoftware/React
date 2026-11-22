package art.arcane.react.client.screen;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import art.arcane.react.client.ui.kit.Breadcrumbs;
import art.arcane.react.client.ui.kit.Columns;
import art.arcane.react.client.ui.kit.FocusChain;
import art.arcane.react.client.ui.kit.Skeleton;
import art.arcane.react.client.ui.kit.Slip;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The console shell: a fixed frame with the top bar (title, place names, role, theme chip), the context bar
 * (breadcrumb, the place's tools), the content grid and the status line (server, request feedback). It hosts the four
 * places and remembers, for the session, the route it closed on. The game HUD hides while it is open.
 */
public final class ConsoleScreen implements UiScreen {
  public static final Route HOME = Route.of("health");
  private static final int PLACE_PAD = 8;
  private static final int GLYPH = 8;
  private static final int CHIP = 8;
  private static final Map<String, Memory> MEMORIES = new HashMap<>();
  private static Route last = HOME;

  private final ClientSession session;
  private final List<Place> places = new ArrayList<>();
  private final List<Host> hosts = new ArrayList<>();
  private final List<String> titles = new ArrayList<>();
  private final RenderContext context = new RenderContext();
  private final Columns columns = new Columns();
  private final Breadcrumbs crumbs = new Breadcrumbs(this::crumbPicked);
  private final Slip slip = new Slip();
  private final FocusChain focus = new FocusChain();
  private final String titleText = Lang.get("react.client.console.title");
  private final String offlineText = Lang.get("react.client.console.offline");
  private final String noAccessText = Lang.get("react.client.console.no_access");
  private final List<Crumb> shownCrumbs = new ArrayList<>();
  private final List<Crumb> placeCrumbs = new ArrayList<>();
  private Place crumbsOf;
  private Route pending;
  private Place current;
  private ClientRole shownRole;
  private ClientSession.State shownState;
  private String roleText = "";
  private String statusText = "";
  private String themeText = "";
  private Theme chipTheme;
  private int width;
  private int height;
  private int frameX;
  private int frameY;
  private int frameW;
  private int frameH;
  private int[] placeX = new int[0];
  private int[] placeW = new int[0];
  private int chipX;
  private int chipW;
  private int toolsX;
  private int toolsY;
  private int toolsW;
  private boolean layoutDirty = true;
  private long openedAtMs = Long.MIN_VALUE;
  private long placeChangedAtMs = Long.MIN_VALUE;

  public ConsoleScreen() {
    this(ReactClient.session(), Places.ALL, last);
  }

  public ConsoleScreen(ClientSession session, List<Supplier<Place>> factories, Route route) {
    this.session = session;
    for (Supplier<Place> factory : factories) {
      Place place = factory.get();
      Host host = new Host(place);
      places.add(place);
      hosts.add(host);
      titles.add(Lang.get(place.titleKey()));
      place.attach(host);
    }
    pending = route == null || route.isEmpty() ? HOME : route;
  }

  /** Opens the console on the route it last closed on, HEALTH the first time. */
  public static void open() {
    ReactClient.host().open(new ConsoleScreen());
  }

  public static void open(Route route) {
    ReactClient.host().open(new ConsoleScreen(ReactClient.session(), Places.ALL, route));
  }

  /** Opens the console on its last route with the palette open. */
  public static void openPalette() {
    ConsoleScreen screen = new ConsoleScreen();
    ReactClient.host().open(screen);
    screen.palette("");
  }

  /** Opens MAPS in pick mode for a HUD map widget; the request's callbacks report the outcome. */
  public static void pickMap(MapPickRequest request) {
    MapPickRequest.pending(request);
    open(Route.of("maps").with("pick", "1"));
  }

  /** The route the next {@link #open()} shows. */
  public static Route lastRoute() {
    return last;
  }

  public List<Place> places() {
    return places;
  }

  /** The place on display, or null before the session allows one. */
  public Place current() {
    return current;
  }

  /** The current route; the pending one until a place shows. */
  public Route route() {
    return current == null ? pending : current.route();
  }

  public Slip slip() {
    return slip;
  }

  /** Goes to {@code route}: switches place when its first segment names another. */
  public void go(Route route) {
    if (route == null || route.isEmpty()) {
      return;
    }
    Place target = place(route.place());
    if (target == null || !visible(target) || session.state() != ClientSession.State.READY) {
      pending = route;
      return;
    }
    pending = null;
    if (target != current) {
      if (current != null) {
        current.closed();
      }
      current = target;
      placeChangedAtMs = Motion.now();
      layoutPlace();
      current.opened();
    }
    current.navigate(route);
    memory(current).route(current.route());
    refreshCrumbs();
  }

  /** Opens the palette with {@code text} typed; false while no palette exists. */
  public boolean palette(String text) {
    return false;
  }

  @Override
  public boolean hidesGameHud() {
    return true;
  }

  @Override
  public void init(int width, int height) {
    this.width = width;
    this.height = height;
    layoutDirty = true;
    if (openedAtMs == Long.MIN_VALUE) {
      openedAtMs = Motion.now();
    }
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
    context.set(mouseX, mouseY, nowMs);
    syncSession();
    if (layoutDirty) {
      layout(draw);
    }
    if (current != null) {
      refreshCrumbs();
    }
    Theme theme = context.theme();
    Skin skin = context.skin();
    float open = Motion.Ease.outCubic(Motion.progress(openedAtMs, Tokens.OPEN_MS));
    draw.fill(0, 0, width, height, Chrome.fade(Tokens.SCRIM, open));
    skin.frame(draw, frameX, frameY, frameW, frameH, theme, FrameRole.CONSOLE, open, 0);
    renderTopBar(draw, skin, theme, mouseX, mouseY);
    crumbs.render(draw, context);
    int contentY = frameY + Tokens.TOPBAR + Tokens.CONTEXT;
    int contentH = frameH - Tokens.TOPBAR - Tokens.CONTEXT - Tokens.STATUS;
    skin.divider(draw, frameX, contentY, frameX + frameW, contentY, theme);
    skin.divider(draw, frameX, contentY + contentH, frameX + frameW, contentY + contentH, theme);
    float rise = 1.0F - Motion.Ease.outCubic(Motion.progress(Math.max(openedAtMs, placeChangedAtMs), Tokens.PLACE_MS));
    draw.pushScissor(frameX + 1, frameY + Tokens.TOPBAR, frameX + frameW - 1, contentY + contentH);
    draw.pushPose();
    draw.translate(0.0F, Math.round(rise * 4.0F));
    if (session.state() == ClientSession.State.OFFERED) {
      Skeleton.sweep(draw, columns.x(), contentY, columns.w(), theme, nowMs);
    } else if (session.state() != ClientSession.State.READY) {
      centered(draw, Glyph.CLOSE, offlineText, theme, contentY, contentH);
    } else if (!session.has(ClientCapabilities.API) || current == null) {
      centered(draw, Glyph.LOCK, noAccessText, theme, contentY, contentH);
    } else {
      current.render(draw, context);
    }
    draw.popPose();
    draw.popScissor();
    int statusY = contentY + contentH;
    draw.text(statusText, frameX + Tokens.PAD, Chrome.middle(draw, statusY, Tokens.STATUS, UiFont.CAPTION),
        theme.sub(), UiFont.CAPTION);
    slip.render(draw, context);
  }

  private void renderTopBar(UiDraw draw, Skin skin, Theme theme, int mouseX, int mouseY) {
    int textY = Chrome.middle(draw, frameY, Tokens.TOPBAR, UiFont.BODY);
    draw.text(titleText, frameX + Tokens.PAD, textY, theme.text(), UiFont.BODY, true);
    for (int index = 0; index < places.size() && index < placeX.length; index++) {
      Place place = places.get(index);
      boolean locked = !visible(place);
      boolean selected = place == current;
      boolean over = !locked && inside(mouseX, mouseY, placeX[index], frameY, placeW[index], Tokens.TOPBAR);
      skin.place(draw, placeX[index], frameY, placeW[index], Tokens.TOPBAR, theme, over ? 1.0F : 0.0F,
          selected ? 1.0F : 0.0F, locked);
      int ink = locked ? theme.dim() : selected || over ? theme.text() : theme.sub();
      int labelX = placeX[index] + PLACE_PAD;
      if (locked) {
        draw.glyph(Glyph.LOCK, labelX, frameY + (Tokens.TOPBAR - GLYPH) / 2, GLYPH, ink);
        labelX += GLYPH + Tokens.GRID;
      }
      draw.text(titles.get(index), labelX, textY, ink, UiFont.BODY, selected);
    }
    Theme look = Tokens.current().theme();
    if (look != chipTheme) {
      chipTheme = look;
      themeText = Lang.get("react.client.theme." + look.id()).toUpperCase(Locale.ROOT);
      layoutChip(draw);
    }
    int chipTop = frameY + (Tokens.TOPBAR - CHIP) / 2;
    draw.fill(chipX, chipTop, chipX + CHIP, chipTop + CHIP, theme.line());
    draw.text(themeText, chipX + CHIP + Tokens.GRID, Chrome.middle(draw, frameY, Tokens.TOPBAR, UiFont.CAPTION),
        theme.sub(), UiFont.CAPTION);
    int roleW = draw.textWidth(roleText, UiFont.CAPTION);
    draw.text(roleText, chipX - Tokens.PAD - roleW, Chrome.middle(draw, frameY, Tokens.TOPBAR, UiFont.CAPTION),
        theme.sub(), UiFont.CAPTION);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() == UiMouseEvent.Action.PRESS && event.button() == UiKeys.MOUSE_LEFT
        && event.y() >= frameY && event.y() < frameY + Tokens.TOPBAR) {
      for (int index = 0; index < places.size() && index < placeX.length; index++) {
        if (inside(event.x(), event.y(), placeX[index], frameY, placeW[index], Tokens.TOPBAR)) {
          enter(places.get(index));
          return true;
        }
      }
      if (inside(event.x(), event.y(), chipX, frameY, chipW, Tokens.TOPBAR)) {
        Tokens.cycleTheme();
        return true;
      }
      return true;
    }
    if (crumbs.mouse(event)) {
      return true;
    }
    return ready() && current.mouse(event);
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return ready() && current.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (ready() && current.key(event)) {
      return true;
    }
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    int key = event.key();
    if (key == UiKeys.ESCAPE || key == UiKeys.BACKSPACE) {
      back();
      return true;
    }
    if (key == UiKeys.TAB && event.control()) {
      step(event.shift() ? -1 : 1);
      return true;
    }
    return false;
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    if (ready() && current.character(codePoint, modifiers)) {
      return true;
    }
    int index = codePoint - '1';
    if (index >= 0 && index < places.size()) {
      enter(places.get(index));
      return true;
    }
    return false;
  }

  @Override
  public void closed() {
    if (current != null) {
      last = current.route();
      current.closed();
    } else if (pending != null) {
      last = pending;
    }
    for (Place place : places) {
      place.dispose();
    }
  }

  /** Escape: the place goes up a level itself, else the route loses a segment, else the console closes. */
  public void back() {
    if (ready() && current.back()) {
      refreshCrumbs();
      return;
    }
    if (current != null && current.route().depth() > 1) {
      go(current.route().parent());
      return;
    }
    ReactClient.host().close();
  }

  private void enter(Place place) {
    if (!visible(place) || session.state() != ClientSession.State.READY) {
      return;
    }
    Route remembered = memory(place).route();
    go(remembered.isEmpty() ? Route.of(place.id()) : remembered);
  }

  private void step(int direction) {
    if (current == null) {
      return;
    }
    int start = places.indexOf(current);
    for (int offset = 1; offset <= places.size(); offset++) {
      Place next = places.get(Math.floorMod(start + offset * direction, places.size()));
      if (visible(next)) {
        enter(next);
        return;
      }
    }
  }

  private boolean ready() {
    return current != null && session.state() == ClientSession.State.READY;
  }

  private boolean visible(Place place) {
    return session.role().atLeast(place.minRole());
  }

  private Place place(String id) {
    for (Place place : places) {
      if (place.id().equals(id)) {
        return place;
      }
    }
    return null;
  }

  private Memory memory(Place place) {
    return MEMORIES.computeIfAbsent(place.id(), (String id) -> new Memory());
  }

  private void syncSession() {
    ClientRole role = session.role();
    ClientSession.State state = session.state();
    if (role == shownRole && state == shownState) {
      return;
    }
    shownRole = role;
    shownState = state;
    boolean ready = state == ClientSession.State.READY;
    roleText = ready ? Lang.get("react.client.console.role." + role.name().toLowerCase(Locale.ROOT))
        .toUpperCase(Locale.ROOT) : "";
    statusText = ready ? session.serverName() + "  " + session.platform() : "";
    layoutDirty = true;
    if (current != null && (!ready || !visible(current))) {
      pending = current.route();
      current.closed();
      current = null;
    }
    if (ready && current == null) {
      Route target = pending == null ? HOME : pending;
      Place wanted = place(target.place());
      if (wanted == null || !visible(wanted)) {
        target = firstVisible();
      }
      if (target != null) {
        go(target);
      }
    }
  }

  private Route firstVisible() {
    for (Place place : places) {
      if (visible(place)) {
        return Route.of(place.id());
      }
    }
    return null;
  }

  private void layout(UiDraw draw) {
    layoutDirty = false;
    frameW = Math.max(0, Math.min(width - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_W));
    frameH = Math.max(0, Math.min(height - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_H));
    frameX = (width - frameW) / 2;
    frameY = (height - frameH) / 2;
    int count = places.size();
    placeX = new int[count];
    placeW = new int[count];
    int cursor = frameX + Tokens.PAD + draw.textWidth(titleText, UiFont.BODY, true) + 2 * Tokens.PAD;
    for (int index = 0; index < count; index++) {
      placeX[index] = cursor;
      placeW[index] = draw.textWidth(titles.get(index), UiFont.BODY, true) + 2 * PLACE_PAD + GLYPH + Tokens.GRID;
      cursor += placeW[index];
    }
    layoutChip(draw);
    int contextY = frameY + Tokens.TOPBAR;
    toolsW = frameW / 2;
    toolsX = frameX + frameW - Tokens.PAD - toolsW;
    toolsY = contextY;
    crumbs.bounds(frameX + Tokens.PAD, contextY, toolsX - frameX - 2 * Tokens.PAD, Tokens.CONTEXT);
    int contentY = contextY + Tokens.CONTEXT;
    int contentH = frameH - Tokens.TOPBAR - Tokens.CONTEXT - Tokens.STATUS;
    columns.bounds(frameX + Tokens.PAD, contentY + Tokens.GRID, frameW - 2 * Tokens.PAD,
        Math.max(0, contentH - 2 * Tokens.GRID), frameW);
    slip.bounds(frameX + frameW / 2, contentY + contentH, frameW / 2 - Tokens.PAD, Tokens.STATUS);
    layoutPlace();
  }

  private void layoutChip(UiDraw draw) {
    chipW = CHIP + Tokens.GRID + draw.textWidth(themeText, UiFont.CAPTION);
    chipX = frameX + frameW - Tokens.PAD - Math.max(chipW, Tokens.TARGET);
  }

  private void layoutPlace() {
    if (current != null) {
      current.layout(columns, toolsX, toolsY, toolsW, Tokens.CONTEXT);
    }
  }

  private void refreshCrumbs() {
    if (current == null) {
      return;
    }
    List<Crumb> next = current.crumbs();
    if (current == crumbsOf && next.equals(placeCrumbs)) {
      return;
    }
    crumbsOf = current;
    placeCrumbs.clear();
    placeCrumbs.addAll(next);
    shownCrumbs.clear();
    shownCrumbs.add(new Crumb(titles.get(places.indexOf(current)).toUpperCase(Locale.ROOT), Route.of(current.id())));
    shownCrumbs.addAll(next);
    List<String> labels = new ArrayList<>();
    for (Crumb crumb : shownCrumbs) {
      labels.add(crumb.label());
    }
    crumbs.crumbs(labels);
  }

  private void crumbPicked(int index) {
    if (index >= 0 && index < shownCrumbs.size() - 1) {
      go(shownCrumbs.get(index).route());
    }
  }

  private void centered(UiDraw draw, Glyph glyph, String text, Theme theme, int top, int h) {
    int textW = draw.textWidth(text, UiFont.BODY);
    int rowW = GLYPH + 6 + textW;
    int x = frameX + (frameW - rowW) / 2;
    int y = top + (h - draw.lineHeight(UiFont.BODY)) / 2;
    draw.glyph(glyph, x, y, GLYPH, theme.sub());
    draw.text(text, x + GLYPH + 6, y, theme.sub(), UiFont.BODY);
  }

  private static boolean inside(double px, double py, int x, int y, int w, int h) {
    return px >= x && py >= y && px < x + w && py < y + h;
  }

  /** The shell as one place sees it. */
  private final class Host implements PlaceHost {
    private final Place place;

    private Host(Place place) {
      this.place = place;
    }

    @Override
    public void go(Route route) {
      ConsoleScreen.this.go(route);
    }

    @Override
    public void palette(String kindFilter, Consumer<PaletteEntry> onPick) {
    }

    @Override
    public Slip slip() {
      return slip;
    }

    @Override
    public FocusChain focus() {
      return focus;
    }

    @Override
    public Memory memory() {
      return ConsoleScreen.this.memory(place);
    }

    @Override
    public ClientSession session() {
      return session;
    }

    @Override
    public void closeConsole() {
      ReactClient.host().close();
    }
  }
}
