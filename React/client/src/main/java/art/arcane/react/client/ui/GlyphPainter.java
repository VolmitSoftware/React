package art.arcane.react.client.ui;

/** Draws {@link Glyph}s with {@link UiDraw} primitives. */
public final class GlyphPainter {
  private GlyphPainter() {
  }

  public static void paint(UiDraw draw, Glyph glyph, int x, int y, int size, int argb) {
    draw.hairlineH(x, x + size, y, argb);
    draw.hairlineH(x, x + size, y + size - 1, argb);
    draw.hairlineV(x, y, y + size, argb);
    draw.hairlineV(x + size - 1, y, y + size, argb);
  }
}
