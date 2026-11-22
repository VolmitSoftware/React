package art.arcane.react.client.ui;

/**
 * The chrome of one {@link Style}. A skin receives rectangles and state and paints them; it never measures, offsets or
 * reorders, and it draws no text: components draw their own with {@link Style#font}. Every method draws in GUI units
 * with colours from {@code theme} and {@link Tokens}. Hover, press, selection and switch positions run 0..1 so changes
 * can ease.
 */
public interface Skin {
  /**
   * A frame's background and accent edge. {@code reveal} runs 0..1 while the accent draws on; {@code statusArgb} is 0,
   * or the status colour the accent flashes in after a threshold crossing.
   */
  void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, int statusArgb);

  /** The body of one pane of a split. */
  void pane(UiDraw draw, int x, int y, int w, int h, Theme theme, PaneRole role);

  /** The 16-unit head band of a pane; the caption and count are drawn over it by the pane. */
  void paneHead(UiDraw draw, int x, int y, int w, int h, Theme theme);

  /** A hairline from {@code (x0, y0)} to {@code (x1, y1)}; one of the two axes is constant. */
  void divider(UiDraw draw, int x0, int y0, int x1, int y1, Theme theme);

  /** One place name in the top bar. */
  void place(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, boolean locked);

  void row(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, RowState state);

  void button(UiDraw draw, int x, int y, int w, int h, Theme theme, ButtonWeight weight, float hover, float press,
      ControlState state);

  void field(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, FieldState state);

  /** A switch track and knob in the given rectangle; {@code on} runs 0..1 as the knob travels. */
  void toggle(UiDraw draw, int x, int y, int w, int h, Theme theme, float on, float hover, ControlState state);

  /** Cell {@code index} of {@code count} in a segmented control. */
  void segment(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover, float selected, int index, int count);

  void slider(UiDraw draw, int x, int y, int w, int h, Theme theme, float fraction, float hover, ControlState state);

  /** The thumb of a scroll bar; the rectangle is the drawn thumb, not its hit area. */
  void scrollbar(UiDraw draw, int x, int y, int w, int h, Theme theme, float hover);

  /** The keyboard focus mark around a control's rectangle; the skin draws it 1 unit outside. */
  void focus(UiDraw draw, int x, int y, int w, int h, Theme theme);

  /** A value tile; {@code statusArgb} is 0 or one of the status colours of {@link Tokens}. */
  void tile(UiDraw draw, int x, int y, int w, int h, Theme theme, int statusArgb);

  /** A surface over the console: a sheet, palette, tooltip or popover. The scrim under it is the caller's. */
  void overlay(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role);

  /** True when values draw in the strong weight. */
  boolean strongValues();

  /** True when the hero number draws in the strong weight. */
  boolean heroStrong();

  /** The separator between two panes of a split, from {@code (x, y0)} down to {@code (x, y1)}. */
  default void paneEdge(UiDraw draw, int x, int y0, int y1, Theme theme) {
    divider(draw, x, y0, x, y1, theme);
  }

  /** Text colour of a place name painted by {@link #place}. */
  default int placeInk(Theme theme, float hover, float selected, boolean locked) {
    if (locked) {
      return theme.dim();
    }
    return Motion.mix(theme.sub(), theme.text(), Math.max(hover, selected));
  }

  /** Text and glyph colour of a button painted by {@link #button}. */
  default int buttonInk(Theme theme, ButtonWeight weight, float hover, ControlState state) {
    if (state != ControlState.NORMAL) {
      return theme.sub();
    }
    switch (weight) {
      case PRIMARY:
        return Tokens.INK;
      case DESTRUCTIVE:
        return Tokens.INK;
      case QUIET:
        return Motion.mix(theme.sub(), theme.text(), hover);
      default:
        return theme.text();
    }
  }

  /** Text colour of a segment cell painted by {@link #segment}. */
  default int segmentInk(Theme theme, float hover, float selected) {
    return Motion.mix(Motion.mix(theme.sub(), theme.text(), hover * 0.5F), theme.text(), selected);
  }

  /** Text colour of a pane head's caption and count over {@link #paneHead}. */
  default int headInk(Theme theme) {
    return theme.sub();
  }

  // The defaults below serve the screens from before the console redesign until they are deleted. New code does not
  // call them.

  default void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role) {
    frame(draw, x, y, w, h, theme, role, 1.0F, -1.0F);
  }

  default void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, float pulse) {
    frame(draw, x, y, w, h, theme, role, reveal, 0);
  }

  default void header(UiDraw draw, int x, int y, int w, int h, Theme theme, String title) {
    draw.text(title, x, Chrome.middle(draw, y, h, UiFont.CAPTION), theme.line(), UiFont.CAPTION, true);
  }

  default void tab(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state) {
    tab(draw, x, y, w, h, theme, label, glyph, state, UiFont.BODY);
  }

  default void tab(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state,
      UiFont font) {
    tab(draw, x, y, w, h, theme, label, glyph, state == UiState.HOVER ? 1.0F : 0.0F,
        state == UiState.SELECTED ? 1.0F : 0.0F, state == UiState.DISABLED, font);
  }

  default void tab(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, float hover,
      float selected, boolean disabled) {
    tab(draw, x, y, w, h, theme, label, glyph, hover, selected, disabled, UiFont.BODY);
  }

  default void tab(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, float hover,
      float selected, boolean disabled, UiFont font) {
    place(draw, x, y, w, h, theme, hover, selected, disabled);
    centered(draw, x, y, w, h, label, glyph, placeInk(theme, hover, selected, disabled), font, selected > 0.5F);
  }

  default void tabRule(UiDraw draw, int x0, int x1, int y, Theme theme) {
    draw.hairlineH(x0, x1, y, theme.dim());
  }

  default void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state) {
    button(draw, x, y, w, h, theme, label, glyph, state, state == UiState.HOVER ? 1.0F : 0.0F, false);
  }

  default void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state,
      float hover, boolean primary) {
    ButtonWeight weight = primary || state == UiState.SELECTED ? ButtonWeight.PRIMARY : ButtonWeight.NORMAL;
    ControlState control = state == UiState.DISABLED ? ControlState.DISABLED : ControlState.NORMAL;
    button(draw, x, y, w, h, theme, weight, hover, state == UiState.PRESSED ? 1.0F : 0.0F, control);
    centered(draw, x, y, w, h, label, glyph, buttonInk(theme, weight, hover, control), UiFont.BODY, true);
  }

  default void divider(UiDraw draw, int x0, int x1, int y, Theme theme) {
    divider(draw, x0, y, x1, y, theme);
  }

  default int tabGap() {
    return 0;
  }

  default boolean tabsFill() {
    return true;
  }

  default UiFont valueFont(int tileHeight) {
    return tileHeight >= 34 ? UiFont.HERO : UiFont.TITLE;
  }

  private static void centered(UiDraw draw, int x, int y, int w, int h, String label, Glyph glyph, int argb, UiFont font,
      boolean strong) {
    boolean hasLabel = label != null && !label.isEmpty();
    int textWidth = hasLabel ? draw.textWidth(label, font, strong) : 0;
    int glyphWidth = glyph == null ? 0 : 8 + (hasLabel ? 4 : 0);
    int left = x + (w - textWidth - glyphWidth) / 2;
    if (glyph != null) {
      draw.glyph(glyph, left, y + (h - 8) / 2, 8, argb);
    }
    if (hasLabel) {
      draw.text(label, left + glyphWidth, Chrome.middle(draw, y, h, font), argb, font, strong);
    }
  }
}
