package art.arcane.react.client.ui;

import art.arcane.react.client.ui.skin.SkinText;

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
    SkinText.centered(draw, x, y, w, h, label, glyph,
        disabled ? theme.sub() : Motion.mix(theme.sub(), theme.text(), Math.max(hover, selected)), font,
        selected > 0.5F);
  }

  default void tabRule(UiDraw draw, int x0, int x1, int y, Theme theme) {
    draw.hairlineH(x0, x1, y, theme.dim());
  }

  default void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state) {
    button(draw, x, y, w, h, theme, label, glyph, state, state == UiState.HOVER ? 1.0F : 0.0F, false);
  }

  default void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state,
      float hover, boolean primary) {
    boolean disabled = state == UiState.DISABLED;
    button(draw, x, y, w, h, theme, primary ? ButtonWeight.PRIMARY : ButtonWeight.NORMAL, hover,
        state == UiState.PRESSED ? 1.0F : 0.0F, disabled ? ControlState.DISABLED : ControlState.NORMAL);
    SkinText.centered(draw, x, y, w, h, label, glyph, disabled ? theme.sub() : primary ? theme.line() : theme.text(),
        UiFont.BODY, true);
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
}
