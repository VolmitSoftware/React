package art.arcane.react.client.ui;

/** The chrome of one {@link Style}. Every method draws in GUI units with colours from {@code theme} and {@link Tokens}. */
public interface Skin {
  /**
   * A frame's background and accent edge. {@code reveal} runs 0..1 while the accent draws on; {@code pulse} runs 0..1
   * while a data pulse travels it, and is negative when none is.
   */
  void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, float pulse);

  default void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role) {
    frame(draw, x, y, w, h, theme, role, 1.0F, -1.0F);
  }

  void header(UiDraw draw, int x, int y, int w, int h, Theme theme, String title);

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

  /**
   * One tab. {@code hover} and {@code selected} run 0..1 so changes can ease; {@code label} may be empty for a
   * glyph-only tab.
   */
  void tab(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, float hover, float selected,
      boolean disabled, UiFont font);

  /** The line under a row of tabs. */
  void tabRule(UiDraw draw, int x0, int x1, int y, Theme theme);

  default void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state) {
    button(draw, x, y, w, h, theme, label, glyph, state, state == UiState.HOVER ? 1.0F : 0.0F, false);
  }

  /** A button; {@code primary} marks the screen's main action, {@code hover} runs 0..1. */
  void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state,
      float hover, boolean primary);

  /** A value tile; {@code statusArgb} is 0 or one of the status colours of {@link Tokens}. */
  void tile(UiDraw draw, int x, int y, int w, int h, Theme theme, int statusArgb);

  void divider(UiDraw draw, int x0, int x1, int y, Theme theme);

  /** GUI units between tabs. */
  default int tabGap() {
    return 0;
  }

  /** True when tabs share the row's width; false when each takes its label's width. */
  default boolean tabsFill() {
    return true;
  }

  /** The font for a stat value at the given tile height. */
  default UiFont valueFont(int tileHeight) {
    return tileHeight >= 34 ? UiFont.HERO : UiFont.TITLE;
  }
}
