package art.arcane.react.client.screen.menu;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.protocol.ScreenClickKind;
import art.arcane.react.client.screen.controls.MenuModel;
import art.arcane.react.client.screen.operate.ConfirmBox;
import art.arcane.react.client.screen.operate.Fitter;
import art.arcane.react.client.screen.operate.Hits;
import art.arcane.react.client.screen.operate.Paint;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import art.arcane.react.client.ui.UiState;
import art.arcane.react.client.ui.kit.Frame;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A server menu drawn as a designed native screen. The menu's view picks the layout ({@link MenuViews}); every button
 * names the action it takes and sends it as the tile click the server expects, typed values go back as input, and the
 * screen swaps in each new server screen of the same menu in place.
 */
public final class MenuScreen implements UiScreen {
  /** The sampler subscription owner for values shown on a menu. */
  static final String FEED_OWNER = "menu";
  static final int MARGIN = 16;
  static final int HOTBAR_RESERVE = 42;
  static final int CODE_FIELD = 12;
  static final int CODE_ASK = 13;
  static final int CODE_OP = 100;
  static final int CODE_VIEW = 1000;

  /** An action that asks before it runs: {@code op} on {@code tile} after {@code title} is confirmed. */
  record Ask(MenuModel.Tile tile, String op, String title, String action) {
  }

  /** Sends a menu's clicks and typed values to the server. */
  public interface Sender {
    void click(MenuModel model, int slot, ScreenClickKind kind);

    void input(MenuModel model, int slot, String text);
  }

  private final Sender sender;
  private final Runnable dismissed;
  private final RenderContext context = new RenderContext();
  private final Frame frame = new Frame(Lang.get("react.client.console.title"), FrameRole.CONSOLE);
  private final Hits hits = new Hits();
  private final ConfirmBox confirm = new ConfirmBox();
  private final Fitter crumbFit = new Fitter();
  private final Fitter confirmFit = new Fitter();
  private final List<String> opNames = new ArrayList<>();
  private final List<Crumb> crumbs = new ArrayList<>();
  private final List<Draft> fields = new ArrayList<>();
  private final List<Ask> asks = new ArrayList<>();
  private final Map<String, Live> live = new HashMap<>();
  private final Map<String, MenuView> views = new HashMap<>();
  private MenuModel model;
  private MenuView view;
  private Draft editing;
  private MenuModel.Tile confirmTile;
  private String confirmOp;
  private int width;
  private int height;
  private int contentX;
  private int contentY;
  private int contentW;
  private int contentH;
  private int focusCode = Hits.NONE;
  private int focusArg;
  private boolean focusVisible;
  private int pendingNav;
  private long openedAtMs = Long.MIN_VALUE;
  private boolean layoutDirty = true;
  private boolean silent;

  /** {@code dismissed} runs when the player closes the screen, not when the server replaces or closes it. */
  public MenuScreen(MenuModel model, Sender sender, Runnable dismissed) {
    this.sender = sender;
    this.dismissed = dismissed;
    show(model);
  }

  public MenuModel model() {
    return model;
  }

  public int screenId() {
    return model.screenId;
  }

  /** The view on display, by its server name. */
  public String view() {
    return model.view;
  }

  /** Swaps in the server's next screen of this menu without reopening. */
  public void show(MenuModel next) {
    boolean sameView = model != null && model.view.equals(next.view);
    model = next;
    MenuView nextView = views.computeIfAbsent(next.view, MenuViews::create);
    if (!sameView) {
      focusCode = Hits.NONE;
      editing = null;
      confirm.close();
    }
    view = nextView;
    view.model(this, next, sameView);
    buildCrumbs();
    ReactClient.feed().subscribe(FEED_OWNER, view.samplers());
    if (openedAtMs != Long.MIN_VALUE && !sameView) {
      frame.open(Motion.now());
    } else if (openedAtMs != Long.MIN_VALUE) {
      frame.pulse(Motion.now());
    }
  }

  /** Closes for a server close or a replacement screen; no {@code ScreenClosed} goes out. */
  public void closeSilently() {
    silent = true;
  }

  @Override
  public void init(int width, int height) {
    this.width = width;
    this.height = height;
    layoutDirty = true;
    if (openedAtMs == Long.MIN_VALUE) {
      openedAtMs = Motion.now();
      frame.open(openedAtMs);
    }
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
    context.set(mouseX, mouseY, nowMs);
    if (layoutDirty) {
      layout();
    }
    hits.clear();
    fields.clear();
    asks.clear();
    frame.render(draw, context);
    renderCrumbs(draw);
    frame.beginContent(draw);
    draw.pushScissor(contentX, contentY - 2, contentX + contentW, contentY + contentH + 2);
    view.render(this, draw, context, contentX, contentY, contentW, contentH);
    draw.popScissor();
    frame.endContent(draw, context);
    confirm.render(draw, context, hits, contentX, contentY, contentW, contentH, confirmFit);
    resolveNav();
    if (focusVisible && !confirm.isOpen()) {
      int hit = hits.indexOf(focusCode, focusArg);
      if (hit != Hits.NONE) {
        int[] rect = rect(hit);
        Chrome.focusRing(draw, rect[0], rect[1], rect[2] - rect[0], rect[3] - rect[1], context.theme());
      }
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() != UiMouseEvent.Action.PRESS) {
      return false;
    }
    if (frame.mouse(event)) {
      return true;
    }
    focusVisible = false;
    int hit = hits.find(event.x(), event.y());
    if (hit == Hits.NONE) {
      blur();
      return false;
    }
    if (event.button() != UiKeys.MOUSE_LEFT) {
      return true;
    }
    activate(hit);
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return !confirm.isOpen() && view.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    if (confirm.isOpen()) {
      int answer = confirm.key(event);
      if (answer != 0) {
        dispatch(answer, 0);
      }
      return true;
    }
    if (editing != null && editKey(event)) {
      return true;
    }
    switch (event.key()) {
      case UiKeys.ESCAPE:
        ReactClient.host().close();
        return true;
      case UiKeys.BACKSPACE:
        back();
        return true;
      case UiKeys.TAB:
        cycle(event.shift() ? -1 : 1);
        return true;
      case UiKeys.UP:
        move(0, -1);
        return true;
      case UiKeys.DOWN:
        move(0, 1);
        return true;
      case UiKeys.LEFT:
        move(-1, 0);
        return true;
      case UiKeys.RIGHT:
        move(1, 0);
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
      case UiKeys.SPACE: {
        int hit = hits.indexOf(focusCode, focusArg);
        if (hit != Hits.NONE) {
          activate(hit);
        }
        return true;
      }
      default:
        return false;
    }
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    if (editing == null || confirm.isOpen()) {
      return false;
    }
    editing.append(codePoint);
    return true;
  }

  @Override
  public void closed() {
    ReactClient.feed().subscribe(FEED_OWNER, Set.of());
    frame.close();
    if (!silent) {
      silent = true;
      dismissed.run();
    }
  }

  /** The screen and one line per tile: {@code key role label [ops] data}, for logs. */
  public List<String> summary() {
    List<String> out = new ArrayList<>();
    out.add("#" + model.screenId + " " + model.view + " " + model.title + " " + model.data);
    for (MenuModel.Tile tile : model.tiles) {
      String data = tile.data().toString();
      out.add(tile.key() + " " + tile.role() + " " + tile.label() + " " + tile.ops().keySet() + " "
          + (data.length() > 200 ? data.substring(0, 200) : data));
    }
    return out;
  }

  /**
   * Presses the on-screen control that runs {@code op} on the tile {@code key}, the way the mouse would, and returns
   * false when no such control is on screen. For a typed value, {@code text} is entered first and submitted.
   */
  public boolean press(String key, String op, String text) {
    MenuModel.Tile tile = model.key(key);
    if (tile == null) {
      return false;
    }
    if (text != null) {
      Draft draft = view.draft(tile);
      if (draft == null) {
        return false;
      }
      draft.set(text);
      return submit(draft);
    }
    int hit = hits.indexOf(opCode(op), tile.index());
    for (int index = 0; hit == Hits.NONE && index < asks.size(); index++) {
      if (asks.get(index).tile() == tile && asks.get(index).op().equals(op)) {
        hit = hits.indexOf(CODE_ASK, index);
      }
    }
    if (hit == Hits.NONE) {
      return false;
    }
    mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, hits.centerX(hit), hits.centerY(hit), UiKeys.MOUSE_LEFT, 0));
    return true;
  }

  /** Presses the view control registered with {@code code} and {@code arg}; false when it is not on screen. */
  public boolean pressView(int code, int arg) {
    int hit = hits.indexOf(CODE_VIEW + code, arg);
    if (hit == Hits.NONE) {
      return false;
    }
    activate(hit);
    return true;
  }

  /** Answers an open confirmation; false when none is open. */
  public boolean answer(boolean ok) {
    if (!confirm.isOpen()) {
      return false;
    }
    dispatch(ok ? ConfirmBox.OK : ConfirmBox.CANCEL, 0);
    return true;
  }

  // Drawing helpers for views.

  /** A button that runs {@code op} on {@code tile}; inert when the tile has no such action. */
  void opButton(UiDraw draw, int x, int y, int w, int h, String label, Glyph glyph, MenuModel.Tile tile, String op,
                boolean primary) {
    boolean enabled = tile != null && tile.has(op);
    UiState state = !enabled ? UiState.DISABLED : Paint.hover(context, x, y, w, h) ? UiState.HOVER : UiState.IDLE;
    context.skin().button(draw, x, y, w, h, context.theme(), label, glyph, state, state == UiState.HOVER ? 1.0F : 0.0F,
        primary);
    if (enabled) {
      hits.add(x, y, w, h, opCode(op), tile.index());
    }
  }

  /** A button that hands {@code code} and {@code arg} to the view. */
  void viewButton(UiDraw draw, int x, int y, int w, int h, String label, Glyph glyph, int code, int arg, boolean selected,
                  boolean primary) {
    UiState state = selected ? UiState.SELECTED : Paint.hover(context, x, y, w, h) ? UiState.HOVER : UiState.IDLE;
    context.skin().button(draw, x, y, w, h, context.theme(), label, glyph, state, state == UiState.HOVER ? 1.0F : 0.0F,
        primary);
    hits.add(x, y, w, h, CODE_VIEW + code, arg);
  }

  /** A clickable area that runs {@code op} on {@code tile}, drawn by the caller. */
  void opArea(int x, int y, int w, int h, MenuModel.Tile tile, String op) {
    if (tile != null && tile.has(op)) {
      hits.add(x, y, w, h, opCode(op), tile.index());
    }
  }

  /** A clickable area, drawn by the caller, that confirms {@code ask} before running it. */
  void askArea(int x, int y, int w, int h, Ask ask) {
    if (ask != null && ask.tile() != null && ask.tile().has(ask.op())) {
      asks.add(ask);
      hits.add(x, y, w, h, CODE_ASK, asks.size() - 1);
    }
  }

  /** The key of the {@code n}th tile with {@code role}, or null. */
  public String keyOf(String role, int n) {
    List<MenuModel.Tile> tiles = model.role(role);
    return n >= 0 && n < tiles.size() ? tiles.get(n).key() : null;
  }

  /** A clickable area handing {@code code} and {@code arg} to the view, drawn by the caller. */
  void viewArea(int x, int y, int w, int h, int code, int arg) {
    hits.add(x, y, w, h, CODE_VIEW + code, arg);
  }

  /** An on/off switch that runs {@code op} on {@code tile}. */
  void toggle(UiDraw draw, int x, int y, boolean on, MenuModel.Tile tile, String op) {
    boolean enabled = tile != null && tile.has(op);
    Paint.toggle(draw, context, hits, x, y, on, enabled, opCode(op), tile == null ? 0 : tile.index());
  }

  /** A single-line input editing {@code draft}; Enter submits it, Escape reverts it. */
  void input(UiDraw draw, int x, int y, int w, int h, Draft draft, String placeholder) {
    Theme theme = context.theme();
    boolean active = editing == draft;
    boolean valid = draft.valid() || draft.text().isEmpty();
    draw.fill(x, y, x + w, y + h, active ? Tokens.alpha(theme.lineRgb(), 0.14F) : theme.faint());
    int edge = !valid ? Tokens.BAD : active ? theme.line() : Paint.hover(context, x, y, w, h) ? theme.sub() : theme.dim();
    draw.hairlineH(x, x + w, y + h - 1, edge);
    if (!valid) {
      Chrome.outline(draw, x, y, w, h, Tokens.BAD);
    }
    int textY = Chrome.middle(draw, y, h, UiFont.BODY);
    String text = draft.text();
    if (text.isEmpty() && !active) {
      draw.text(placeholder, x + 4, textY, Chrome.fade(theme.sub(), 0.7F), UiFont.BODY);
    } else {
      String shown = tail(draw, text, w - 10);
      draw.text(shown, x + 4, textY, draft.dirty() ? theme.line() : theme.text(), UiFont.BODY);
      if (active && (Motion.reduced() || context.nowMs() / 500L % 2L == 0L)) {
        int caret = x + 4 + draw.textWidth(shown, UiFont.BODY) + 1;
        draw.hairlineV(caret, textY, textY + draw.lineHeight(UiFont.BODY), theme.line());
      }
    }
    int index = fields.size();
    fields.add(draft);
    hits.add(x, y, w, h, CODE_FIELD, index);
  }

  /** The live value of a sampler when the stream has it, else {@code fallback}. */
  String value(String samplerId, String fallback) {
    HudFeed.Sample sample = ReactClient.feed().value(samplerId);
    if (!sample.available) {
      return missing(fallback) ? Tokens.MISSING : fallback;
    }
    Live entry = live.computeIfAbsent(samplerId, (String id) -> new Live());
    if (entry.display != sample.display || entry.suffix != sample.suffix) {
      entry.display = sample.display;
      entry.suffix = sample.suffix;
      entry.text = sample.suffix.isEmpty() ? sample.display : sample.display + " " + sample.suffix;
    }
    return entry.text;
  }

  /** Blank, or the server's dash placeholder such as {@code ---}. */
  static boolean missing(String text) {
    if (text == null) {
      return true;
    }
    for (int index = 0; index < text.length(); index++) {
      char c = text.charAt(index);
      if (c != '-' && !Character.isWhitespace(c)) {
        return false;
      }
    }
    return true;
  }

  /** Streams the view's current sampler set, after it changed which values it shows. */
  void resubscribe() {
    ReactClient.feed().subscribe(FEED_OWNER, view.samplers());
  }

  private void ask(Ask ask) {
    confirmTile = ask.tile();
    confirmOp = ask.op();
    confirm.open(ask.title(), "", ask.action(), CODE_OP, 0);
  }

  /** Starts typing into {@code draft}. */
  void edit(Draft draft) {
    editing = draft;
  }

  // Internals.

  private void layout() {
    layoutDirty = false;
    int frameW = Math.max(160, Math.min(Tokens.FRAME_MAX_W, width - 2 * MARGIN));
    int usable = height - MARGIN - Math.max(MARGIN, HOTBAR_RESERVE);
    int frameH = Math.max(100, Math.min(Tokens.FRAME_MAX_H, usable));
    int frameX = (width - frameW) / 2;
    int frameY = MARGIN + Math.max(0, (usable - frameH) / 2);
    frame.bounds(frameX, frameY, frameW, frameH);
    contentX = frame.contentX();
    contentY = frame.contentY() + Tokens.GRID;
    contentW = frame.contentW();
    contentH = Math.max(0, frame.contentH() - Tokens.GRID);
  }

  private void renderCrumbs(UiDraw draw) {
    Theme theme = context.theme();
    int titleW = draw.textWidth(Lang.get("react.client.console.title"), UiFont.TITLE, true);
    int x = frame.x() + Tokens.PAD + titleW + Tokens.GUTTER;
    int right = frame.x() + frame.w() - Tokens.PAD - 24 - Tokens.PAD;
    int y = frame.y();
    int h = Tokens.HEADER;
    MenuModel.Tile back = model.first("back");
    if (back != null && !back.ops().isEmpty()) {
      int size = 12;
      int by = y + (h - size) / 2;
      boolean hover = Paint.hover(context, x, by, size, size);
      if (hover) {
        draw.fill(x, by, x + size, by + size, theme.faint());
      }
      draw.glyph(Glyph.BACK, x + 2, by + 2, 8, hover ? theme.line() : theme.sub());
      String op = back.ops().keySet().iterator().next();
      hits.add(x, by, size, size, opCode(op), back.index());
      x += size + Tokens.GRID;
    }
    int textY = Chrome.middle(draw, y, h, UiFont.BODY);
    String separator = " » ";
    int separatorW = draw.textWidth(separator, UiFont.BODY);
    for (int index = 0; index < crumbs.size(); index++) {
      Crumb crumb = crumbs.get(index);
      boolean last = index == crumbs.size() - 1;
      int room = Math.max(0, right - x);
      String label = crumbFit.fit(draw, crumb.label, last ? room : Math.min(room, 120), UiFont.BODY, last, context.style());
      int labelW = draw.textWidth(label, UiFont.BODY, last);
      boolean clickable = crumb.tile != null && crumb.tile.has(crumb.op);
      boolean hover = clickable && Paint.hover(context, x, y + 3, labelW, h - 6);
      int color = last ? theme.text() : hover ? theme.line() : theme.sub();
      draw.text(label, x, textY, color, UiFont.BODY, last);
      if (clickable) {
        hits.add(x, y + 3, labelW, h - 6, opCode(crumb.op), crumb.tile.index());
        if (hover) {
          draw.hairlineH(x, x + labelW, textY + draw.lineHeight(UiFont.BODY), theme.line());
        }
      }
      x += labelW;
      if (!last) {
        draw.text(separator, x, textY, theme.dim(), UiFont.BODY);
        x += separatorW;
      }
      if (x >= right) {
        break;
      }
    }
  }

  private void buildCrumbs() {
    crumbs.clear();
    String view = model.view;
    if (view.startsWith("monitor.")) {
      String monitor = Lang.get("react.client.menu.monitor");
      String group = model.text("group");
      MenuModel.Tile back = model.first("back");
      switch (view) {
        case "monitor.group":
          crumbs.add(new Crumb(monitor, back, "back-groups"));
          crumbs.add(new Crumb(group, null, null));
          break;
        case "monitor.picker":
          crumbs.add(new Crumb(monitor, null, null));
          crumbs.add(new Crumb(group, back, "back-group"));
          crumbs.add(new Crumb(Lang.get("react.client.menu.picker"), null, null));
          break;
        case "monitor.color":
          crumbs.add(new Crumb(monitor, null, null));
          crumbs.add(new Crumb(group, back, "back-group"));
          crumbs.add(new Crumb(Lang.get("react.client.menu.color"), null, null));
          break;
        default:
          crumbs.add(new Crumb(monitor, null, null));
          break;
      }
      return;
    }
    for (MenuModel.Tile tile : model.role("crumb")) {
      crumbs.add(new Crumb(tile.label(), tile, "open"));
    }
    String label = model.text("label");
    crumbs.add(new Crumb(label.isEmpty() ? model.title : label, null, null));
  }

  private void activate(int hit) {
    int code = hits.code(hit);
    int arg = hits.arg(hit);
    focusCode = code;
    focusArg = arg;
    dispatch(code, arg);
  }

  private void dispatch(int code, int arg) {
    if (code == ConfirmBox.OK) {
      confirm.close();
      if (confirmTile != null) {
        perform(confirmTile, confirmOp);
      }
      confirmTile = null;
      return;
    }
    if (code == ConfirmBox.CANCEL) {
      confirm.close();
      confirmTile = null;
      return;
    }
    if (code == Hits.NONE) {
      return;
    }
    if (code != CODE_FIELD) {
      blur();
    }
    if (code == CODE_ASK) {
      if (arg >= 0 && arg < asks.size()) {
        ask(asks.get(arg));
      }
    } else if (code == CODE_FIELD) {
      if (arg >= 0 && arg < fields.size()) {
        editing = fields.get(arg);
      }
    } else if (code >= CODE_VIEW) {
      view.act(this, code - CODE_VIEW, arg);
    } else if (code >= CODE_OP && code - CODE_OP < opNames.size() && arg >= 0 && arg < model.tiles.size()) {
      perform(model.tiles.get(arg), opNames.get(code - CODE_OP));
    }
  }

  /** Sends the click behind {@code op} on {@code tile}. */
  void perform(MenuModel.Tile tile, String op) {
    if (tile == null || op == null) {
      return;
    }
    ScreenClickKind kind = tile.ops().get(op);
    if (kind != null) {
      sender.click(model, tile.slot(), kind);
    }
  }

  /** Sends {@code text} as the value of {@code tile}. */
  void send(MenuModel.Tile tile, String text) {
    if (tile != null) {
      sender.input(model, tile.slot(), text);
    }
  }

  private void back() {
    MenuModel.Tile back = model.first("back");
    if (back != null && !back.ops().isEmpty()) {
      perform(back, back.ops().keySet().iterator().next());
    }
  }

  private void blur() {
    editing = null;
  }

  private boolean submit(Draft draft) {
    if (!draft.valid()) {
      return false;
    }
    editing = null;
    view.submit(this, draft);
    return true;
  }

  private boolean editKey(UiKeyEvent event) {
    Draft draft = editing;
    switch (event.key()) {
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        submit(draft);
        return true;
      case UiKeys.ESCAPE:
        draft.revert();
        editing = null;
        return true;
      case UiKeys.BACKSPACE:
        draft.backspace();
        return true;
      case UiKeys.UP:
      case UiKeys.DOWN:
        if (draft.kind() == Draft.Kind.INTEGER || draft.kind() == Draft.Kind.DECIMAL) {
          draft.set(draft.stepped(event.key() == UiKeys.UP ? 1 : -1));
          return true;
        }
        return false;
      case UiKeys.TAB:
        editing = null;
        return false;
      case UiKeys.V:
        if (event.control()) {
          String pasted = ReactClient.host().clipboard();
          if (pasted != null) {
            pasted.codePoints().forEach(draft::append);
          }
          return true;
        }
        return true;
      default:
        return true;
    }
  }

  private void cycle(int step) {
    int count = hits.size();
    if (count == 0) {
      return;
    }
    int current = hits.indexOf(focusCode, focusArg);
    int next = current == Hits.NONE ? (step > 0 ? 0 : count - 1) : Math.floorMod(current + step, count);
    focus(next);
  }

  private void move(int dx, int dy) {
    int current = hits.indexOf(focusCode, focusArg);
    if (current == Hits.NONE) {
      for (int index = 0; index < hits.size(); index++) {
        if (hits.centerY(index) >= contentY) {
          focus(index);
          return;
        }
      }
      return;
    }
    int best = best(current, dx, dy);
    if (best != Hits.NONE) {
      focus(best);
    } else if (dy != 0 && view.nudge(dy)) {
      pendingNav = dy;
    }
  }

  /** The nearest control in a direction: first within a cone around it, else anywhere on that side. */
  private int best(int from, int dx, int dy) {
    int inCone = best(from, dx, dy, true);
    return inCone != Hits.NONE ? inCone : best(from, dx, dy, false);
  }

  private int best(int from, int dx, int dy, boolean cone) {
    double cx = hits.centerX(from);
    double cy = hits.centerY(from);
    int best = Hits.NONE;
    double bestScore = Double.MAX_VALUE;
    for (int index = 0; index < hits.size(); index++) {
      if (index == from || hits.code(index) < 0) {
        continue;
      }
      double ex = hits.centerX(index) - cx;
      double ey = hits.centerY(index) - cy;
      double along = dx != 0 ? ex * dx : ey * dy;
      double across = dx != 0 ? Math.abs(ey) : Math.abs(ex);
      if (along <= 2.0 || (cone && across > (dx != 0 ? along * 0.5 : along * 2.0))) {
        continue;
      }
      double score = along + across * 3.0;
      if (score < bestScore) {
        bestScore = score;
        best = index;
      }
    }
    return best;
  }

  private void resolveNav() {
    if (pendingNav == 0) {
      return;
    }
    int direction = pendingNav;
    pendingNav = 0;
    int current = hits.indexOf(focusCode, focusArg);
    if (current != Hits.NONE) {
      int best = best(current, 0, direction);
      if (best != Hits.NONE) {
        focus(best);
      }
    }
  }

  private void focus(int hit) {
    focusCode = hits.code(hit);
    focusArg = hits.arg(hit);
    focusVisible = true;
    view.reveal(hits.centerY(hit));
  }

  private int[] rect(int hit) {
    int cx = (int) Math.round(hits.centerX(hit));
    int cy = (int) Math.round(hits.centerY(hit));
    int[] out = hits.bounds(hit);
    return out == null ? new int[]{cx, cy, cx, cy} : out;
  }

  int opCode(String op) {
    int index = opNames.indexOf(op);
    if (index < 0) {
      opNames.add(op);
      index = opNames.size() - 1;
    }
    return CODE_OP + index;
  }

  private String tail(UiDraw draw, String text, int maxWidth) {
    if (draw.textWidth(text, UiFont.BODY) <= maxWidth) {
      return text;
    }
    int start = 0;
    while (start < text.length() && draw.textWidth(text.substring(start), UiFont.BODY) > maxWidth) {
      start++;
    }
    return text.substring(start);
  }

  private record Crumb(String label, MenuModel.Tile tile, String op) {
  }

  private static final class Live {
    private String display;
    private String suffix;
    private String text;
  }
}
