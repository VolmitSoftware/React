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

  void tab(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state);

  void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state);

  /** A value tile; {@code statusArgb} is 0 or one of the status colours of {@link Tokens}. */
  void tile(UiDraw draw, int x, int y, int w, int h, Theme theme, int statusArgb);

  void divider(UiDraw draw, int x0, int x1, int y, Theme theme);
}
