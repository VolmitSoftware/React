package art.arcane.react.client.screen.observe;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleNavigator;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Icon;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import art.arcane.react.client.ui.kit.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The shared body of the observe tabs: bounds on the 12-column grid, the tab's stream subscription while it is open,
 * and the label, value and icon rows they draw.
 */
abstract class ObserveTab implements ConsoleTab {
  static final int ICON = 10;
  static final int ROW = Tokens.ROW;

  protected final Sources sources;
  private final List<Component> held = new ArrayList<>();
  private final String id;
  private final Glyph glyph;
  protected ConsoleNavigator navigator = (String tabId, String argument) -> {
  };
  protected int x;
  protected int y;
  protected int w;
  protected int h;

  ObserveTab(Sources sources, String id, Glyph glyph) {
    this.sources = sources;
    this.id = id;
    this.glyph = glyph;
  }

  @Override
  public final String id() {
    return id;
  }

  @Override
  public final String titleKey() {
    return "react.client.tab." + id;
  }

  @Override
  public final Glyph glyph() {
    return glyph;
  }

  @Override
  public ClientRole minRole() {
    return ClientRole.VIEWER;
  }

  @Override
  public void navigator(ConsoleNavigator value) {
    navigator = value;
  }

  @Override
  public final void bounds(int x, int y, int w, int h) {
    this.x = x;
    this.y = y;
    this.w = w;
    this.h = h;
    layout();
  }

  @Override
  public void opened() {
    sources.feed().subscribe(owner(), samplers());
  }

  @Override
  public void closed() {
    sources.feed().subscribe(owner(), Set.of());
    for (Component component : held) {
      component.close();
    }
  }

  /** Registers a kit component whose surfaces the tab gives back when it closes. */
  protected final <C extends Component> C held(C component) {
    held.add(component);
    return component;
  }

  /** The stream samplers the tab reads while open. */
  protected Set<String> samplers() {
    return Set.of();
  }

  /** Called after every bounds change. */
  protected void layout() {
  }

  protected final String owner() {
    return "console." + id;
  }

  protected final HudFeed feed() {
    return sources.feed();
  }

  /** Left edge of grid column {@code column} (0..11). */
  protected final int columnX(int column) {
    return x + column * (columnUnit() + Tokens.GUTTER);
  }

  /** Width of {@code span} columns with the gutters between them. */
  protected final int columnW(int span) {
    return span * columnUnit() + (span - 1) * Tokens.GUTTER;
  }

  private int columnUnit() {
    return Math.max(1, (w - (Tokens.COLUMNS - 1) * Tokens.GUTTER) / Tokens.COLUMNS);
  }

  static String label(String key) {
    return Lang.get(key);
  }

  /** The translation of {@code prefix + value} in lower case, or {@code value} itself when there is none. */
  static String known(String prefix, String value) {
    String key = prefix + value.toLowerCase(Locale.ROOT);
    String text = Lang.get(key);
    return key.equals(text) ? value : text;
  }

  /** A caption label, already upper-cased by the caller. */
  static String caption(String key) {
    return Lang.get(key).toUpperCase(Locale.ROOT);
  }

  static void caption(UiDraw draw, String text, int x, int y, Theme theme) {
    draw.text(text, x, y, theme.sub(), UiFont.CAPTION);
  }

  /** A value with its unit after it, right-aligned to {@code right}; a missing value draws faint. */
  static void valueRight(UiDraw draw, String display, String suffix, int right, int y, int status, Theme theme,
      UiFont font) {
    boolean missing = Tokens.MISSING.equals(display);
    UiFont unitFont = smaller(font);
    int suffixW = suffix.isEmpty() ? 0 : draw.textWidth(suffix, unitFont) + 2;
    int valueW = draw.textWidth(display, font, true);
    int valueX = right - suffixW - valueW;
    draw.text(display, valueX, y, missing ? theme.faint() : status != 0 ? status : theme.text(), font, true);
    if (suffixW > 0) {
      draw.text(suffix, right - suffixW + 2, y + draw.lineHeight(font) - draw.lineHeight(unitFont), theme.sub(),
          unitFont);
    }
  }

  /** One size down without {@code UiFont.smaller()}, which copies the enum's values on every call. */
  static UiFont smaller(UiFont font) {
    switch (font) {
      case HERO:
        return UiFont.TITLE;
      case TITLE:
        return UiFont.BODY;
      default:
        return UiFont.CAPTION;
    }
  }

  /** One list row: icon, label, then the value and unit at the right edge. */
  static void iconRow(UiDraw draw, Icon icon, String text, String display, String suffix, int status, int x, int y,
      int w, Theme theme) {
    draw.icon(icon, x, y + (ROW - ICON) / 2, ICON, theme.sub());
    draw.text(text, x + ICON + 5, y + (ROW - draw.lineHeight(UiFont.BODY)) / 2, theme.text(), UiFont.BODY);
    valueRight(draw, display, suffix, x + w, y + (ROW - draw.lineHeight(UiFont.BODY)) / 2, status, theme,
        UiFont.BODY);
  }

  /** A section caption with a hairline under it, {@code ROW} tall. */
  static void section(UiDraw draw, String text, int x, int y, int w, Skin skin, Theme theme) {
    caption(draw, text, x, y + 2, theme);
    skin.divider(draw, x, x + w, y + ROW - 2, theme);
  }

  static boolean inside(double px, double py, int x, int y, int w, int h) {
    return px >= x && py >= y && px < x + w && py < y + h;
  }
}
