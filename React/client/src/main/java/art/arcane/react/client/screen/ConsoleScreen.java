package art.arcane.react.client.screen;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Style;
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
import art.arcane.react.client.ui.kit.Header;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * The single console frame: header, tabs, and the selected tab. WIRE and STRIP put the tabs in a row under the header
 * (WIRE at label width, STRIP in segments that share the row by label width); SLAB puts them in a rail of tiles down
 * the left.
 */
public final class ConsoleScreen implements UiScreen, ConsoleNavigator {
  static final int MARGIN = 16;
  // The vanilla hotbar, hearts and hunger stay drawn under screens; keep the frame above them.
  static final int HOTBAR_RESERVE = 42;
  static final int TAB_ROW = 16;
  static final int RAIL_W = 86;
  static final int RAIL_ROW = 20;
  static final int GLYPH = 8;
  static final int TIGHT_PAD = 2;
  private static final List<RowFit> ROW_FITS = List.of(new RowFit(UiFont.BODY, Tokens.GRID, false),
      new RowFit(UiFont.BODY, TIGHT_PAD, false), new RowFit(UiFont.CAPTION, Tokens.GRID, false),
      new RowFit(UiFont.CAPTION, TIGHT_PAD, false));

  private final ClientSession session;
  private final List<ConsoleTab> tabs = new ArrayList<>();
  private final List<ConsoleTab> visible = new ArrayList<>();
  private final List<String> titles = new ArrayList<>();
  private final Frame frame;
  private final Header header = new Header("");
  private final RenderContext context = new RenderContext();
  private final String titleText = Lang.get("react.client.console.title");
  private final String offlineText = Lang.get("react.client.console.offline");
  private final String noAccessText = Lang.get("react.client.console.no_access");
  private int[] tabX = new int[0];
  private int[] tabY = new int[0];
  private int[] tabW = new int[0];
  private int[] tabH = new int[0];
  private UiFont tabFont = UiFont.BODY;
  private boolean iconsOnly;
  private int width;
  private int height;
  private int contentX;
  private int contentY;
  private int contentW;
  private int contentH;
  private ConsoleTab selected;
  private ClientRole shownRole;
  private ClientSession.State shownState;
  private Style laidOutStyle;
  private boolean layoutDirty = true;
  private long tabChangedAtMs = Long.MIN_VALUE;
  private long openedAtMs = Long.MIN_VALUE;
  private String pendingTab;
  private String pendingArgument;

  public ConsoleScreen() {
    this(ReactClient.session(), ConsoleTabs.ALL);
  }

  public ConsoleScreen(ClientSession session, List<Supplier<ConsoleTab>> factories) {
    this.session = session;
    this.frame = new Frame(titleText, FrameRole.CONSOLE);
    for (Supplier<ConsoleTab> factory : factories) {
      ConsoleTab tab = factory.get();
      tab.navigator(this);
      tabs.add(tab);
    }
  }

  public static void open() {
    ReactClient.host().open(new ConsoleScreen());
  }

  /** Opens the console on tab {@code tabId}, focused on {@code argument} when it is not null. */
  public static void openTab(String tabId, String argument) {
    ConsoleScreen screen = new ConsoleScreen();
    screen.pendingTab = tabId;
    screen.pendingArgument = argument;
    ReactClient.host().open(screen);
  }

  /** The tabs the player's role sees, in order. */
  public List<ConsoleTab> visibleTabs() {
    return visible;
  }

  public ConsoleTab selected() {
    return selected;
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
    syncSession(nowMs);
    context.set(mouseX, mouseY, nowMs);
    if (layoutDirty || laidOutStyle != context.style()) {
      layout(draw, context.style());
    }
    Theme theme = context.theme();
    Skin skin = context.skin();
    frame.render(draw, context);
    header.render(draw, context);
    renderTabs(draw, skin, theme, mouseX, mouseY);
    float rise = 1.0F - Motion.Ease.outCubic(Motion.progress(Math.max(openedAtMs, tabChangedAtMs), Tokens.TAB_MS));
    draw.pushScissor(contentX, contentY, contentX + contentW, contentY + contentH);
    draw.pushPose();
    draw.translate(0.0F, Math.round(rise * 4.0F));
    if (session.state() != ClientSession.State.READY) {
      renderSessionState(draw, theme, nowMs);
    } else if (!session.has(ClientCapabilities.API) || selected == null) {
      centered(draw, Glyph.LOCK, noAccessText, theme);
    } else {
      selected.render(draw, context);
    }
    draw.popPose();
    draw.popScissor();
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (header.mouse(event)) {
      return true;
    }
    if (event.action() == UiMouseEvent.Action.PRESS && event.button() == UiKeys.MOUSE_LEFT) {
      for (int index = 0; index < visible.size() && index < tabX.length; index++) {
        if (inside(event.x(), event.y(), tabX[index], tabY[index], tabW[index], tabH[index])) {
          select(visible.get(index));
          return true;
        }
      }
    }
    return selected != null && session.state() == ClientSession.State.READY && selected.mouse(event);
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return selected != null && session.state() == ClientSession.State.READY && selected.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (selected != null && session.state() == ClientSession.State.READY && selected.key(event)) {
      return true;
    }
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    if (event.key() == UiKeys.ESCAPE) {
      ReactClient.host().close();
      return true;
    }
    if (event.key() == UiKeys.TAB && event.control() && !visible.isEmpty()) {
      int index = visible.indexOf(selected);
      int step = event.shift() ? -1 : 1;
      select(visible.get(Math.floorMod(index + step, visible.size())));
      return true;
    }
    return false;
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return selected != null && session.state() == ClientSession.State.READY && selected.character(codePoint, modifiers);
  }

  @Override
  public void closed() {
    if (selected != null) {
      selected.closed();
    }
    for (ConsoleTab tab : tabs) {
      tab.dispose();
    }
    frame.close();
    header.close();
  }

  @Override
  public void open(String tabId, String argument) {
    for (ConsoleTab tab : visible) {
      if (tab.id().equals(tabId)) {
        select(tab);
        if (argument != null) {
          tab.focus(argument);
        }
        return;
      }
    }
  }

  /** Selects the visible tab {@code tab}; the previous one closes and the new one opens. */
  public void select(ConsoleTab tab) {
    if (tab == selected || !visible.contains(tab)) {
      return;
    }
    if (selected != null) {
      selected.closed();
    }
    selected = tab;
    tabChangedAtMs = Motion.now();
    layoutDirty |= iconsOnly;
    tab.bounds(contentX, contentY, contentW, contentH);
    tab.opened();
  }

  private void syncSession(long nowMs) {
    ClientRole role = session.role();
    ClientSession.State state = session.state();
    if (role == shownRole && state == shownState) {
      return;
    }
    if (state == ClientSession.State.READY && shownState != ClientSession.State.READY) {
      frame.pulse(nowMs);
    }
    shownRole = role;
    shownState = state;
    header.title(state == ClientSession.State.READY ? session.serverName() : "");
    header.value(state == ClientSession.State.READY
        ? Lang.get("react.client.console.role." + role.name().toLowerCase(Locale.ROOT)) : "");
    ConsoleTab keep = selected;
    visible.clear();
    titles.clear();
    for (ConsoleTab tab : tabs) {
      if (role.atLeast(tab.minRole())) {
        visible.add(tab);
        titles.add(Lang.get(tab.titleKey()));
      }
    }
    layoutDirty = true;
    if (keep != null && !visible.contains(keep)) {
      keep.closed();
      selected = null;
    }
    if (pendingTab != null && state == ClientSession.State.READY) {
      String tabId = pendingTab;
      pendingTab = null;
      open(tabId, pendingArgument);
      pendingArgument = null;
    }
    if (selected == null && !visible.isEmpty()) {
      select(visible.get(0));
    }
  }

  private void layout(UiDraw draw, Style style) {
    laidOutStyle = style;
    layoutDirty = false;
    int frameW = Math.max(120, Math.min(Tokens.CONSOLE_MAX_W, width - 2 * MARGIN));
    int usable = height - MARGIN - Math.max(MARGIN, HOTBAR_RESERVE);
    int frameH = Math.max(80, Math.min(Tokens.CONSOLE_MAX_H, usable));
    int frameX = (width - frameW) / 2;
    int frameY = MARGIN + Math.max(0, (usable - frameH) / 2);
    frame.bounds(frameX, frameY, frameW, frameH);
    int titleW = draw.textWidth(titleText, UiFont.TITLE, true);
    int headerX = frameX + Tokens.PAD + titleW + Tokens.GUTTER;
    header.bounds(headerX, frameY, frameX + frameW - Tokens.PAD - headerX, Tokens.HEADER);
    int count = visible.size();
    tabX = new int[count];
    tabY = new int[count];
    tabW = new int[count];
    tabH = new int[count];
    int innerX = frame.contentX();
    int innerW = frame.contentW();
    int top = frame.contentY();
    if (style == Style.SLAB) {
      for (int index = 0; index < count; index++) {
        tabX[index] = innerX;
        tabY[index] = top + index * (RAIL_ROW + 2);
        tabW[index] = RAIL_W;
        tabH[index] = RAIL_ROW;
      }
      contentX = innerX + RAIL_W + Tokens.GUTTER;
      contentY = top;
      contentW = Math.max(0, innerW - RAIL_W - Tokens.GUTTER);
    } else {
      layoutRow(draw, style, innerX, top, innerW);
      contentX = innerX;
      contentY = top + TAB_ROW + Tokens.GUTTER;
      contentW = innerW;
    }
    contentH = Math.max(0, frameY + frameH - Tokens.PAD - contentY);
    if (selected != null) {
      selected.bounds(contentX, contentY, contentW, contentH);
    }
  }

  /**
   * Tabs in one row, every one with glyph and label. When they do not fit the padding tightens, then the labels drop to
   * the caption font; only then do all tabs show glyphs alone, with the selected tab still labelled.
   */
  private void layoutRow(UiDraw draw, Style style, int x, int y, int w) {
    int count = visible.size();
    if (count == 0) {
      return;
    }
    RowFit fit = fitRow(draw, titles, w, visible.indexOf(selected));
    tabFont = fit.font();
    iconsOnly = fit.iconsOnly();
    int[] natural = new int[count];
    int total = 0;
    for (int index = 0; index < count; index++) {
      boolean labelled = !iconsOnly || visible.get(index) == selected;
      natural[index] = tabWidth(draw, labelled ? titles.get(index) : null, fit.font(), fit.pad());
      total += natural[index];
    }
    if (style == Style.STRIP) {
      int cursor = x;
      for (int index = 0; index < count; index++) {
        tabX[index] = cursor;
        tabW[index] = index == count - 1 ? x + w - cursor : (int) ((long) natural[index] * w / Math.max(1, total));
        cursor += tabW[index];
      }
    } else {
      int cursor = x;
      int slack = Math.max(0, w - total) / count;
      for (int index = 0; index < count; index++) {
        tabX[index] = cursor;
        tabW[index] = natural[index] + slack;
        cursor += tabW[index];
      }
    }
    for (int index = 0; index < count; index++) {
      tabY[index] = y;
      tabH[index] = TAB_ROW;
    }
  }

  /** The first of body, tight body, caption, tight caption that fits {@code w}; otherwise glyphs with one label. */
  static RowFit fitRow(UiDraw draw, List<String> titles, int w, int selectedIndex) {
    for (RowFit candidate : ROW_FITS) {
      int total = 0;
      for (String title : titles) {
        total += tabWidth(draw, title, candidate.font(), candidate.pad());
      }
      if (total <= w) {
        return candidate;
      }
    }
    UiFont font = UiFont.BODY;
    if (selectedIndex >= 0) {
      int glyphs = (titles.size() - 1) * tabWidth(draw, null, UiFont.BODY, TIGHT_PAD);
      String label = titles.get(selectedIndex);
      font = glyphs + tabWidth(draw, label, UiFont.BODY, TIGHT_PAD) <= w ? UiFont.BODY : UiFont.CAPTION;
    }
    return new RowFit(font, TIGHT_PAD, true);
  }

  private static int tabWidth(UiDraw draw, String label, UiFont font, int pad) {
    return GLYPH + 2 * pad + (label == null ? 0 : 4 + draw.textWidth(label, font, true));
  }

  record RowFit(UiFont font, int pad, boolean iconsOnly) {
  }

  private void renderTabs(UiDraw draw, Skin skin, Theme theme, int mouseX, int mouseY) {
    for (int index = 0; index < visible.size() && index < tabX.length; index++) {
      ConsoleTab tab = visible.get(index);
      UiState state = tab == selected ? UiState.SELECTED
          : inside(mouseX, mouseY, tabX[index], tabY[index], tabW[index], tabH[index]) ? UiState.HOVER : UiState.IDLE;
      String label = iconsOnly && tab != selected ? "" : titles.get(index);
      skin.tab(draw, tabX[index], tabY[index], tabW[index], tabH[index], theme, label, tab.glyph(), state, tabFont);
    }
  }

  private void renderSessionState(UiDraw draw, Theme theme, long nowMs) {
    if (session.state() == ClientSession.State.OFFERED) {
      Loading.pulse(draw, contentX, contentY, contentW, theme, nowMs);
      return;
    }
    centered(draw, Glyph.CLOSE, offlineText, theme);
  }

  private void centered(UiDraw draw, Glyph glyph, String text, Theme theme) {
    int textW = draw.textWidth(text, UiFont.BODY);
    int rowW = GLYPH + 6 + textW;
    int x = contentX + (contentW - rowW) / 2;
    int y = contentY + (contentH - draw.lineHeight(UiFont.BODY)) / 2;
    draw.glyph(glyph, x, y, GLYPH, theme.sub());
    draw.text(text, x + GLYPH + 6, y, theme.sub(), UiFont.BODY);
  }

  private static boolean inside(double px, double py, int x, int y, int w, int h) {
    return px >= x && py >= y && px < x + w && py < y + h;
  }
}
