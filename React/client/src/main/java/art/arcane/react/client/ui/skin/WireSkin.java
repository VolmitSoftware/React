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

/** A dark veil held by four corner brackets; hairline tabs and outlined buttons. */
public final class WireSkin implements Skin {
  /** Veil alpha behind HUD widgets: the lowest that keeps sub text at 4.5:1 over a clear day sky. */
  public static final float HUD_VEIL = 0.72F;
  public static final float PANEL_VEIL = 0.74F;
  static final int ARM_SMALL = 7;
  static final int ARM_LARGE = 11;
  private static final int PULSE_LENGTH = 24;

  @Override
  public void frame(UiDraw draw, int x, int y, int w, int h, Theme theme, FrameRole role, float reveal, float pulse) {
    float veil = role == FrameRole.HUD ? HUD_VEIL : role == FrameRole.TOOLTIP ? 0.86F : PANEL_VEIL;
    draw.fill(x, y, x + w, y + h, Tokens.alpha(theme.panel(), veil * Math.min(1.0F, reveal * 1.5F)));
    if (role == FrameRole.TOOLTIP) {
      Chrome.outline(draw, x, y, w, h, theme.dim());
      return;
    }
    int full = Math.min(role == FrameRole.CONSOLE || role == FrameRole.DIALOG ? ARM_LARGE : ARM_SMALL,
        Math.min(w, h) / 3);
    int arm = Math.max(1, Math.round(full * reveal));
    int t = Chrome.emphasis(draw);
    int line = theme.line();
    Chrome.lineH(draw, x, x + arm, y, t, line);
    Chrome.lineV(draw, x, y, y + arm, t, line);
    Chrome.lineH(draw, x + w - arm, x + w, y, t, line);
    Chrome.lineLeftOf(draw, x + w, y, y + arm, t, line);
    Chrome.lineAbove(draw, x, x + arm, y + h, t, line);
    Chrome.lineV(draw, x, y + h - arm, y + h, t, line);
    Chrome.lineAbove(draw, x + w - arm, x + w, y + h, t, line);
    Chrome.lineLeftOf(draw, x + w, y + h - arm, y + h, t, line);
    if (pulse >= 0.0F && pulse < 1.0F) {
      int span = w - 2 * full - PULSE_LENGTH;
      if (span > 0) {
        int start = x + full + Math.round(span * pulse);
        Chrome.lineH(draw, start, start + PULSE_LENGTH, y, 1, Chrome.fade(line, 1.0F - pulse));
      }
    }
  }

  @Override
  public void header(UiDraw draw, int x, int y, int w, int h, Theme theme, String title) {
    draw.text(title, x, Chrome.middle(draw, y, h, UiFont.CAPTION), theme.line(), UiFont.CAPTION, true);
  }

  @Override
  public void tab(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, float hover,
      float selected, boolean disabled, UiFont font) {
    int rule = Motion.mix(Motion.mix(theme.dim(), theme.sub(), hover * 0.6F), theme.line(), selected);
    Chrome.lineAbove(draw, x, x + w, y + h, Chrome.emphasis(draw), rule);
    int ink = disabled ? Chrome.fade(theme.sub(), 0.5F) : Motion.mix(theme.sub(), theme.text(), Math.max(selected, hover));
    SkinText.centered(draw, x, y, w, h - 1, label, glyph, ink, font, selected > 0.5F);
  }

  @Override
  public void tabRule(UiDraw draw, int x0, int x1, int y, Theme theme) {
  }

  @Override
  public int tabGap() {
    return 1;
  }

  @Override
  public void button(UiDraw draw, int x, int y, int w, int h, Theme theme, String label, Glyph glyph, UiState state,
      float hover, boolean primary) {
    if (state == UiState.DISABLED) {
      Chrome.outline(draw, x, y, w, h, theme.faint());
      SkinText.centered(draw, x, y, w, h, label, glyph, Chrome.fade(theme.sub(), 0.5F), UiFont.BODY, true);
      return;
    }
    boolean selected = state == UiState.SELECTED;
    if (state == UiState.PRESSED || selected) {
      draw.fill(x, y, x + w, y + h, theme.dim());
    } else if (hover > 0.0F) {
      draw.fill(x, y, x + w, y + h, Chrome.fade(theme.faint(), hover));
    }
    boolean accent = primary || selected;
    int border = accent ? theme.line() : Motion.mix(theme.dim(), theme.line(), hover);
    Chrome.outline(draw, x, y, w, h, border);
    SkinText.centered(draw, x, y, w, h, label, glyph, accent ? theme.line() : theme.text(), UiFont.BODY, true);
  }

  @Override
  public void tile(UiDraw draw, int x, int y, int w, int h, Theme theme, int statusArgb) {
  }

  @Override
  public void divider(UiDraw draw, int x0, int x1, int y, Theme theme) {
    draw.hairlineH(x0, x1, y, theme.dim());
  }
}
