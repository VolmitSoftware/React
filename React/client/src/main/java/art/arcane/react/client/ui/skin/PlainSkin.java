package art.arcane.react.client.ui.skin;

import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiState;

/** Flat chrome shared by the style skins until each draws its own. */
abstract class PlainSkin implements Skin {
  @Override
  public void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, float pulse) {
    draw.fill(x, y, x + w, y + h, theme.panel());
    draw.hairlineH(x, x + Math.round(w * reveal), y, theme.line());
  }

  @Override
  public void header(UiDraw draw, int x, int y, int w, int h, Theme theme, String title) {
    draw.text(title, x, y + (h - draw.lineHeight(UiFont.CAPTION)) / 2, theme.sub(), UiFont.CAPTION, true);
  }

  @Override
  public void tab(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state) {
    draw.text(label, x, y, state == UiState.SELECTED ? theme.text() : theme.sub(), UiFont.CAPTION);
  }

  @Override
  public void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state) {
    draw.fill(x, y, x + w, y + h, theme.faint());
    draw.text(label, x, y, theme.text(), UiFont.BODY);
  }

  @Override
  public void tile(UiDraw draw, int x, int y, int w, int h, Theme theme, int statusArgb) {
    draw.fill(x, y, x + w, y + h, theme.faint());
  }

  @Override
  public void divider(UiDraw draw, int x0, int x1, int y, Theme theme) {
    draw.hairlineH(x0, x1, y, theme.dim());
  }
}
