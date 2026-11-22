package art.arcane.react.client.ui.skin;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

/** Centred glyph-and-label content shared by the skins. */
public final class SkinText {
  static final int GLYPH = 8;
  static final int GAP = 4;

  private SkinText() {
  }

  public static void centered(UiDraw draw, int x, int y, int w, int h, String label, Glyph glyph, int argb, UiFont font,
      boolean strong) {
    boolean hasLabel = label != null && !label.isEmpty();
    int textWidth = hasLabel ? draw.textWidth(label, font, strong) : 0;
    int glyphWidth = glyph == null ? 0 : GLYPH + (hasLabel ? GAP : 0);
    int left = x + (w - textWidth - glyphWidth) / 2;
    if (glyph != null) {
      draw.glyph(glyph, left, y + (h - GLYPH) / 2, GLYPH, argb);
    }
    if (hasLabel) {
      draw.text(label, left + glyphWidth, Chrome.middle(draw, y, h, font), argb, font, strong);
    }
  }
}
