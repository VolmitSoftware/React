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
 * Translucent tiles with soft corners and a two pixel top edge; light hero numbers. A HUD group leaves the edge to its
 * tiles and shows its own only while opening or pulsing.
 */
public final class SlabSkin implements Skin {
  /** Panel alpha behind HUD tiles, as {@link WireSkin#HUD_VEIL}. */
  public static final float HUD_VEIL = 0.72F;
  public static final float PANEL_VEIL = 0.74F;
  private static final float TILE_TINT = 0.05F;
  private static final float BUTTON_TINT = 0.08F;
  private static final int PULSE_LENGTH = 28;

  /** Corner radius in physical pixels: about 1.5 GUI units. */
  static int radius(UiDraw draw) {
    return Math.max(2, (int) Math.round(1.5 * draw.guiScale()));
  }

  @Override
  public void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, float pulse) {
    float veil = role == FrameRole.HUD ? HUD_VEIL : role == FrameRole.TOOLTIP ? 0.9F : PANEL_VEIL;
    int r = radius(draw);
    Chrome.roundFill(draw, x, y, w, h, r, Tokens.alpha(theme.panel(), veil * Math.min(1.0F, reveal * 1.5F)));
    if (role == FrameRole.TOOLTIP) {
      return;
    }
    int t = Chrome.emphasis(draw);
    if (role != FrameRole.HUD) {
      Chrome.roundTop(draw, x, y, Math.round(w * reveal), t, r, theme.line());
    } else if (reveal < 1.0F) {
      Chrome.roundTop(draw, x, y, Math.round(w * reveal), t, r, Chrome.fade(theme.line(), 1.0F - reveal));
    }
    if (pulse >= 0.0F && pulse < 1.0F && w > PULSE_LENGTH) {
      int start = x + Math.round((w - PULSE_LENGTH) * pulse);
      Chrome.lineH(draw, start, start + PULSE_LENGTH, y, t, Chrome.fade(theme.text(), 1.0F - pulse));
    }
  }

  @Override
  public void header(UiDraw draw, int x, int y, int w, int h, Theme theme, String title) {
    draw.text(title, x, Chrome.middle(draw, y, h, UiFont.TITLE), theme.text(), UiFont.TITLE, true);
  }

  @Override
  public void tab(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, float hover,
      float selected, boolean disabled, UiFont font) {
    if (selected > 0.0F) {
      Chrome.lineAbove(draw, x, x + w, y + h, Chrome.emphasis(draw), Chrome.fade(theme.line(), selected));
    }
    int ink = disabled ? Chrome.fade(theme.sub(), 0.5F) : Motion.mix(theme.sub(), theme.text(), Math.max(selected, hover));
    SkinText.centered(draw, x, y, w, h, label, glyph, ink, font, true);
  }

  @Override
  public void tabRule(UiDraw draw, int x0, int x1, int y, Theme theme) {
    Chrome.lineAbove(draw, x0, x1, y, 1, theme.dim());
  }

  @Override
  public int tabGap() {
    return 9;
  }

  @Override
  public boolean tabsFill() {
    return false;
  }

  @Override
  public void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state,
      float hover, boolean primary) {
    int r = radius(draw);
    if (state == UiState.DISABLED) {
      Chrome.roundFill(draw, x, y, w, h, r, Tokens.alpha(theme.text(), TILE_TINT));
      SkinText.centered(draw, x, y, w, h, label, glyph, Chrome.fade(theme.sub(), 0.5F), UiFont.BODY, true);
      return;
    }
    boolean pressed = state == UiState.PRESSED;
    if (primary || state == UiState.SELECTED) {
      int fill = pressed ? Motion.mix(theme.line(), Tokens.INK, 0.25F) : Motion.mix(theme.line(), theme.text(), 0.3F * hover);
      Chrome.roundFill(draw, x, y, w, h, r, fill);
      SkinText.centered(draw, x, y, w, h, label, glyph, Tokens.INK, UiFont.BODY, true);
      return;
    }
    float tint = pressed ? BUTTON_TINT * 2.4F : BUTTON_TINT + 0.06F * hover;
    Chrome.roundFill(draw, x, y, w, h, r, Tokens.alpha(theme.text(), tint));
    SkinText.centered(draw, x, y, w, h, label, glyph, theme.text(), UiFont.BODY, true);
  }

  @Override
  public void tile(UiDraw draw, int x, int y, int w, int h, Theme theme, int statusArgb) {
    int r = radius(draw);
    Chrome.roundFill(draw, x, y, w, h, r, Tokens.alpha(theme.text(), TILE_TINT));
    Chrome.roundTop(draw, x, y, w, Chrome.emphasis(draw), r, statusArgb != 0 ? statusArgb : theme.line());
  }

  @Override
  public void divider(UiDraw draw, int x0, int x1, int y, Theme theme) {
    draw.hairlineH(x0, x1, y, theme.dim());
  }
}
