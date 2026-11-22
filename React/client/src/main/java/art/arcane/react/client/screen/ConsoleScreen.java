package art.arcane.react.client.screen;

import art.arcane.react.client.ClientKeyBind;
import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.data.HudFeed;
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
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The console shell: a fixed frame with the top bar, the context bar (breadcrumb, the place's tools), the content grid
 * and the status line (server, request feedback), the palette over it, and one key model for every place. It hosts
 * the four places and reopens on the route it closed on. The game HUD hides while it is open.
 */
public final class ConsoleScreen implements UiScreen {
  public static final Route HOME = Route.of("health");
  /** The feed owner of the vitals strip's samplers. */
  public static final String FEED_OWNER = "console";
  private static final Set<String> VITALS = Set.of(TopBar.TPS, TopBar.TICK);
  private static final int GLYPH = 8;
  private static final int PALETTE_DROP = 40;
  private static final int SCRIM_OVER = 0x99000000;
  private static final int KEY_K = 75;
  private static volatile ConsoleScreen shown;

  private final ClientSession session;
  private final HudFeed feed;
  private final Router router;
  private final List<Place> places = new ArrayList<>();
  private final List<Host> hosts = new ArrayList<>();
  private final List<String> titles = new ArrayList<>();
  private final RenderContext context = new RenderContext();
  private final Columns columns = new Columns();
  private final TopBar topBar;
  private final Breadcrumbs crumbs = new Breadcrumbs(this::crumbPicked);
  private final Slip slip = new Slip();
  private final PaletteIndex index = new PaletteIndex();
  private final Palette palette;
  private final String offlineText = Lang.get("react.client.console.offline");
  private final String noAccessText = Lang.get("react.client.console.no_access");
  private final List<Crumb> shownCrumbs = new ArrayList<>();
  private final List<Crumb> placeCrumbs = new ArrayList<>();
  private final List<String> crumbLabels = new ArrayList<>();
  private Place crumbsOf;
  private Route pending;
  private Place current;
  private ClientRole shownRole;
  private ClientSession.State shownState;
  private String statusText = "";
  private int width;
  private int height;
  private int frameX;
  private int frameY;
  private int frameW;
  private int frameH;
  private int toolsX;
  private int toolsY;
  private int toolsW;
  private boolean layoutDirty = true;
  /** A key binding acted on the last press, so the character the same press types is not also taken. */
  private boolean swallowChar;
  private long openedAtMs = Long.MIN_VALUE;
  private long placeChangedAtMs = Long.MIN_VALUE;

  public ConsoleScreen() {
    this(ReactClient.session(), ReactClient.feed(), Places.ALL, Router.SESSION.last(), Router.SESSION);
  }

  public ConsoleScreen(ClientSession session, List<Supplier<Place>> factories, Route route) {
    this(session, null, factories, route, Router.SESSION);
  }

  /** {@code feed} supplies the vitals strip (null shows {@code --}); {@code router} holds the session memory. */
  public ConsoleScreen(ClientSession session, HudFeed feed, List<Supplier<Place>> factories, Route route,
      Router router) {
    this.session = session;
    this.feed = feed;
    this.router = router;
    List<Glyph> glyphs = new ArrayList<>();
    for (Supplier<Place> factory : factories) {
      Place place = factory.get();
      Host host = new Host(place);
      places.add(place);
      hosts.add(host);
      titles.add(Lang.get(place.titleKey()));
      glyphs.add(place.glyph());
      place.attach(host);
    }
    topBar = new TopBar(titles, glyphs, (int at) -> enter(places.get(at)), Tokens::cycleTheme);
    topBar.feed(feed);
    palette = new Palette(index, router, this::refillIndex, () -> current == null ? null : current.id());
    pending = route == null || route.isEmpty() ? HOME : route;
  }

  /** Clears the session memory when the player leaves a server; called once from {@code ReactClient.init}. */
  public static void install() {
    ReactClient.onSession((ClientSession session) -> {
      if (session.state() == ClientSession.State.OFFLINE) {
        Router.SESSION.clear();
      }
    });
  }

  /** Opens the console on the route it last closed on, HEALTH the first time. */
  public static void open() {
    ConsoleScreen open = shown;
    if (open == null) {
      ReactClient.host().open(new ConsoleScreen());
    }
  }

  /** Shows {@code route}: in the console on display, else in a newly opened one. */
  public static void open(Route route) {
    ConsoleScreen open = shown;
    if (open != null) {
      open.go(route);
      return;
    }
    ReactClient.host().open(new ConsoleScreen(ReactClient.session(), ReactClient.feed(), Places.ALL, route,
        Router.SESSION));
  }

  /** Opens the palette over the console on display, opening the console on its last route first if needed. */
  public static void openPalette() {
    ConsoleScreen screen = shown;
    if (screen == null) {
      screen = new ConsoleScreen();
      ReactClient.host().open(screen);
    }
    screen.palette("");
  }

  /**
   * Opens the palette narrowed to {@code kind} for a screen outside the console, over the console on its last route.
   * {@code onPick} gets the chosen entry; {@code onCancel} runs when the palette closes without one or cannot open.
   */
  public static void pick(PaletteEntry.Kind kind, Consumer<PaletteEntry> onPick, Runnable onCancel) {
    ConsoleScreen screen = shown;
    if (screen == null) {
      screen = new ConsoleScreen();
      ReactClient.host().open(screen);
    }
    if (screen.session.state() != ClientSession.State.READY) {
      onCancel.run();
      return;
    }
    screen.palette.open("", kind, onPick, onCancel);
  }

  /** Opens MAPS in pick mode for a HUD map widget; the request's callbacks report the outcome. */
  public static void pickMap(MapPickRequest request) {
    MapPickRequest.pending(request);
    open(Route.of("maps").with("pick", "1"));
  }

  /** The route the next {@link #open()} shows. */
  public static Route lastRoute() {
    Route last = Router.SESSION.last();
    return last.isEmpty() ? HOME : last;
  }

  /** The console on display, or null. */
  public static ConsoleScreen displayed() {
    return shown;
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

  public Palette palette() {
    return palette;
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
      topBar.selected(places.indexOf(current));
      layoutPlace();
      current.opened();
    }
    current.navigate(route);
    router.shown(current.route());
    refreshCrumbs();
  }

  /** Opens the palette with {@code text} typed over the whole index; false while no place can show. */
  public boolean palette(String text) {
    return palette(text, null, null);
  }

  private boolean palette(String text, PaletteEntry.Kind kind, Consumer<PaletteEntry> onPick) {
    if (session.state() != ClientSession.State.READY) {
      return false;
    }
    palette.open(text, kind, onPick);
    return true;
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
    shown = this;
    if (openedAtMs == Long.MIN_VALUE) {
      openedAtMs = Motion.now();
      if (feed != null) {
        feed.subscribe(FEED_OWNER, VITALS);
      }
    }
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
    context.set(mouseX, mouseY, nowMs);
    syncSession();
    if (layoutDirty) {
      layout();
    }
    if (current != null) {
      refreshCrumbs();
    }
    Theme theme = context.theme();
    Skin skin = context.skin();
    float open = Motion.Ease.outCubic(Motion.progress(openedAtMs, Tokens.OPEN_MS));
    draw.fill(0, 0, width, height, Chrome.fade(Tokens.SCRIM, open));
    skin.frame(draw, frameX, frameY, frameW, frameH, theme, FrameRole.CONSOLE, open, 0);
    topBar.render(draw, context);
    crumbs.render(draw, context);
    int contentY = frameY + Tokens.TOPBAR + Tokens.CONTEXT;
    int contentH = contentH();
    skin.divider(draw, frameX, frameY + Tokens.TOPBAR, frameX + frameW, frameY + Tokens.TOPBAR, theme);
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
    long restyled = context.restyledAtMs();
    if (restyled != Long.MIN_VALUE) {
      float settled = Motion.Ease.outCubic(Motion.progress(restyled, Tokens.THEME_FADE_MS));
      if (settled < 1.0F) {
        draw.fill(frameX, frameY, frameX + frameW, frameY + frameH, Tokens.alpha(theme.panel(), 1.0F - settled));
      }
    }
    if (palette.isOpen()) {
      float over = Motion.Ease.outCubic(Motion.progress(palette.openedAtMs(), Tokens.POPOVER_MS));
      draw.fill(frameX, frameY + Tokens.TOPBAR, frameX + frameW, frameY + frameH, Chrome.fade(SCRIM_OVER, over));
      palette.render(draw, context);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (palette.isOpen()) {
      return palette.mouse(event);
    }
    if (topBar.mouse(event) || crumbs.mouse(event)) {
      return true;
    }
    if (!ready()) {
      return false;
    }
    host(current).focus.mouse(event);
    return current.mouse(event);
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (palette.isOpen()) {
      return palette.scroll(mouseX, mouseY, amount);
    }
    return ready() && current.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() != UiKeyEvent.Action.RELEASE) {
      swallowChar = false;
    }
    if (palette.isOpen()) {
      return palette.key(event);
    }
    if (ready() && current.key(event)) {
      return true;
    }
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    int key = event.key();
    if (key != UiKeys.UNBOUND && key == ReactClient.boundKey(ClientKeyBind.THEME)) {
      Tokens.cycleTheme();
      swallowChar = true;
      return true;
    }
    if (key != UiKeys.UNBOUND && key == ReactClient.boundKey(ClientKeyBind.PALETTE)) {
      palette("");
      swallowChar = true;
      return true;
    }
    if (key == UiKeys.ESCAPE || key == UiKeys.BACKSPACE) {
      back();
      return true;
    }
    if (key == KEY_K && event.control()) {
      palette("");
      return true;
    }
    if (key == UiKeys.TAB && event.control()) {
      step(event.shift() ? -1 : 1);
      return true;
    }
    return ready() && host(current).focus.key(event);
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    if (swallowChar) {
      swallowChar = false;
      return true;
    }
    if (palette.isOpen()) {
      return palette.character(codePoint, modifiers);
    }
    if (ready() && current.character(codePoint, modifiers)) {
      return true;
    }
    int digit = codePoint - '1';
    if (digit >= 0 && digit < places.size() && digit < 9) {
      enter(places.get(digit));
      return true;
    }
    if (codePoint == '/') {
      return palette("");
    }
    if (Character.isLetter(codePoint)) {
      return palette(new String(Character.toChars(codePoint)));
    }
    return false;
  }

  @Override
  public void closed() {
    if (shown == this) {
      shown = null;
    }
    palette.close();
    if (current != null) {
      router.last(current.route());
      current.closed();
    } else if (pending != null) {
      router.last(pending);
    }
    for (Place place : places) {
      place.dispose();
    }
    topBar.close();
    if (feed != null) {
      feed.subscribe(FEED_OWNER, Set.of());
    }
  }

  /**
   * Escape and Backspace: the palette closes, else the place goes up a level itself (an overlay, a filter, a field),
   * else the route loses its parameters or last segment, else (also when the place keeps its route) the console closes.
   */
  public void back() {
    if (palette.isOpen()) {
      palette.close();
      return;
    }
    if (ready() && current.back()) {
      router.shown(current.route());
      refreshCrumbs();
      return;
    }
    Route up = current == null ? null : Router.up(current.route());
    if (up != null) {
      Route before = current.route();
      go(up);
      if (!current.route().equals(before)) {
        return;
      }
    }
    ReactClient.host().close();
  }

  private void enter(Place place) {
    if (!visible(place) || session.state() != ClientSession.State.READY) {
      return;
    }
    go(router.entry(place.id()));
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

  private Host host(Place place) {
    return hosts.get(places.indexOf(place));
  }

  /** Fills the palette index: one entry per open place, then each place's own entries. */
  private void refillIndex() {
    index.clear();
    PaletteSink shell = index.sink(null);
    for (int at = 0; at < places.size(); at++) {
      Place place = places.get(at);
      if (visible(place)) {
        Route entry = Route.of(place.id());
        shell.add(new PaletteEntry(PaletteEntry.Kind.PLACE, place.id(), titles.get(at), null, () -> go(entry), null));
      }
    }
    for (Place place : places) {
      if (visible(place)) {
        place.index(index.sink(place.id()));
      }
    }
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
    topBar.role(ready ? Lang.get("react.client.console.role." + role.name().toLowerCase(Locale.ROOT)) : "");
    for (int at = 0; at < places.size(); at++) {
      topBar.locked(at, !visible(places.get(at)));
    }
    statusText = ready ? session.serverName() + "  " + session.platform() : "";
    if (!ready) {
      palette.close();
    }
    if (current != null && (!ready || !visible(current))) {
      pending = current.route();
      current.closed();
      current = null;
      topBar.selected(-1);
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

  private int contentH() {
    return Math.max(0, frameH - Tokens.TOPBAR - Tokens.CONTEXT - Tokens.STATUS);
  }

  private void layout() {
    layoutDirty = false;
    frameW = Math.max(0, Math.min(width - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_W));
    frameH = Math.max(0, Math.min(height - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_H));
    frameX = (width - frameW) / 2;
    frameY = (height - frameH) / 2;
    int contextY = frameY + Tokens.TOPBAR;
    int contentY = contextY + Tokens.CONTEXT;
    int contentH = contentH();
    columns.bounds(frameX + Tokens.PAD, contentY + Tokens.GRID, frameW - 2 * Tokens.PAD,
        Math.max(0, contentH - 2 * Tokens.GRID), frameW);
    topBar.compact(columns.width() == Columns.Width.COMPACT);
    topBar.bounds(frameX, frameY, frameW, Tokens.TOPBAR);
    toolsY = contextY;
    slip.bounds(frameX + frameW / 2, contentY + contentH, frameW / 2 - Tokens.PAD, Tokens.STATUS);
    int paletteW = columns.width() == Columns.Width.WIDE ? columns.span(6)
        : columns.width() == Columns.Width.REGULAR ? columns.span(8) : columns.w();
    int drop = columns.width() == Columns.Width.COMPACT ? Tokens.GRID : PALETTE_DROP;
    int paletteY = contextY + drop;
    int room = frameY + frameH - Tokens.STATUS - Tokens.GRID - paletteY - Tokens.ROW_CONTROL;
    int rows = Math.max(1, Math.min(Palette.ROWS, room / Tokens.ROW));
    palette.bounds(frameX + (frameW - paletteW) / 2, paletteY, paletteW, Tokens.ROW_CONTROL + rows * Tokens.ROW);
    layoutPlace();
  }

  private void layoutPlace() {
    int share = current == null ? Tokens.COLUMNS / 2 : Math.max(0, Math.min(Tokens.COLUMNS, current.toolsColumns()));
    toolsW = (frameW - 2 * Tokens.PAD) * share / Tokens.COLUMNS;
    toolsX = frameX + frameW - Tokens.PAD - toolsW;
    crumbs.bounds(frameX + Tokens.PAD, toolsY, Math.max(0, toolsX - frameX - 2 * Tokens.PAD), Tokens.CONTEXT);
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
    crumbLabels.clear();
    for (Crumb crumb : shownCrumbs) {
      crumbLabels.add(crumb.label());
    }
    crumbs.crumbs(crumbLabels);
  }

  private void crumbPicked(int at) {
    if (at >= 0 && at < shownCrumbs.size() - 1) {
      go(shownCrumbs.get(at).route());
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

  /** The shell as one place sees it. */
  private final class Host implements PlaceHost {
    private final Place place;
    private final FocusChain focus = new FocusChain();

    private Host(Place place) {
      this.place = place;
    }

    @Override
    public void go(Route route) {
      ConsoleScreen.this.go(route);
    }

    @Override
    public void palette(String kindFilter, Consumer<PaletteEntry> onPick) {
      PaletteEntry.Kind kind = null;
      if (kindFilter != null && !kindFilter.isBlank()) {
        try {
          kind = PaletteEntry.Kind.valueOf(kindFilter.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
          kind = null;
        }
      }
      ConsoleScreen.this.palette("", kind, onPick);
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
      return router.memory(place.id());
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
