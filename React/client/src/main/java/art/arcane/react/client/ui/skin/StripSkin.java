package art.arcane.react.client.ui.skin;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiState;

/**
 * A solid panel under a two pixel top edge, a filled title block, segmented tabs and dense tables. Only a bad status
 * tints a tile; other statuses colour the value alone.
 */
public final class StripSkin implements Skin {
  static final int BLOCK_PAD = 6;
  private static final int PULSE_LENGTH = 28;

  @Override
  public void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, float pulse) {
    draw.fill(x, y, x + w, y + h, Chrome.fade(theme.panel(), Math.min(1.0F, reveal * 1.5F)));
    if (role == FrameRole.TOOLTIP) {
      Chrome.outline(draw, x, y, w, h, theme.dim());
      return;
    }
    int t = Chrome.emphasis(draw);
    Chrome.lineH(draw, x, x + Math.round(w * reveal), y, t, theme.line());
    if (pulse >= 0.0F && pulse < 1.0F && w > PULSE_LENGTH) {
      int start = x + Math.round((w - PULSE_LENGTH) * pulse);
      Chrome.lineH(draw, start, start + PULSE_LENGTH, y, t, Chrome.fade(theme.text(), 1.0F - pulse));
    }
  }

  @Override
  public void header(UiDraw draw, int x, int y, int w, int h, Theme theme, String title) {
    if (title.isEmpty()) {
      return;
    }
    int width = draw.textWidth(title, UiFont.CAPTION, true) + 2 * BLOCK_PAD;
    draw.fill(x, y, x + width, y + h, theme.line());
    draw.text(title, x + BLOCK_PAD, Chrome.middle(draw, y, h, UiFont.CAPTION), Tokens.INK, UiFont.CAPTION, true);
  }

  @Override
  public void tab(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, float hover,
      float selected, boolean disabled, UiFont font) {
    float tint = Tokens.STATUS_TINT * selected + 0.06F * hover * (1.0F - selected);
    if (tint > 0.0F) {
      draw.fill(x, y, x + w, y + h, Tokens.alpha(theme.lineRgb(), tint));
    }
    Chrome.lineLeftOf(draw, x + w, y, y + h, 1, theme.dim());
    int ink = disabled ? Chrome.fade(theme.sub(), 0.5F)
        : Motion.mix(Motion.mix(theme.sub(), theme.text(), hover), theme.line(), selected);
    SkinText.centered(draw, x, y, w, h, label, glyph, ink, font, true);
  }

  @Override
  public void tabRule(UiDraw draw, int x0, int x1, int y, Theme theme) {
    Chrome.lineAbove(draw, x0, x1, y, 1, theme.dim());
  }

  @Override
  public void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state,
      float hover, boolean primary) {
    if (state == UiState.DISABLED) {
      Chrome.outline(draw, x, y, w, h, theme.faint());
      SkinText.centered(draw, x, y, w, h, label, glyph, Chrome.fade(theme.sub(), 0.5F), UiFont.BODY, true);
      return;
    }
    boolean pressed = state == UiState.PRESSED;
    if (primary || state == UiState.SELECTED) {
      int fill = pressed ? Motion.mix(theme.line(), Tokens.INK, 0.25F) : Motion.mix(theme.line(), theme.text(), 0.3F * hover);
      draw.fill(x, y, x + w, y + h, fill);
      SkinText.centered(draw, x, y, w, h, label, glyph, Tokens.INK, UiFont.BODY, true);
      return;
    }
    if (pressed || hover > 0.0F) {
      draw.fill(x, y, x + w, y + h, pressed ? theme.dim() : Chrome.fade(theme.faint(), hover));
    }
    Chrome.outline(draw, x, y, w, h, Motion.mix(theme.dim(), theme.line(), hover));
    SkinText.centered(draw, x, y, w, h, label, glyph, theme.text(), UiFont.BODY, true);
  }

  @Override
  public void tile(UiDraw draw, int x, int y, int w, int h, Theme theme, int statusArgb) {
    if (statusArgb == Tokens.BAD) {
      draw.fill(x, y, x + w, y + h, Tokens.alpha(statusArgb, Tokens.STATUS_TINT));
    }
    Chrome.lineLeftOf(draw, x + w, y, y + h, 1, theme.dim());
  }

  @Override
  public void divider(UiDraw draw, int x0, int x1, int y, Theme theme) {
    draw.hairlineH(x0, x1, y, theme.dim());
  }

  @Override
  public UiFont valueFont(int tileHeight) {
    return UiFont.TITLE;
  }
}
