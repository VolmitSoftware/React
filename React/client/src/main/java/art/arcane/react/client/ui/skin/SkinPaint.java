package art.arcane.react.client.ui.skin;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;

/** Shapes the three skins share: dashed and dotted outlines, corner brackets, rounded outlines and the field cross. */
final class SkinPaint {
  static final int DASH = 2;
  static final int CROSS = 6;

  private SkinPaint() {
  }

  /** Panel alpha for a frame role, from {@link Tokens}. */
  static float panelAlpha(FrameRole role, Theme theme) {
    switch (role) {
      case HUD:
        return Tokens.hudPanelAlpha(theme);
      case CONSOLE:
      case PANEL:
        return Tokens.PANEL_CONSOLE;
      default:
        return Tokens.PANEL_OVERLAY;
    }
  }

  /** A 1-unit dashed outline: disabled and pending controls. {@code corner} keeps that many units clear at corners. */
  static void dashed(UiDraw draw, int x, int y, int w, int h, int corner, int argb) {
    if (w <= 0 || h <= 0) {
      return;
    }
    for (int at = x + corner; at < x + w - corner; at += 2 * DASH) {
      int end = Math.min(x + w - corner, at + DASH);
      draw.fill(at, y, end, y + 1, argb);
      draw.fill(at, y + h - 1, end, y + h, argb);
    }
    for (int at = y + corner; at < y + h - corner; at += 2 * DASH) {
      int end = Math.min(y + h - corner, at + DASH);
      draw.fill(x, at, x + 1, end, argb);
      draw.fill(x + w - 1, at, x + w, end, argb);
    }
  }

  /** A dotted underline: the resting QUIET button. */
  static void dotted(UiDraw draw, int x0, int x1, int y, int argb) {
    for (int at = x0; at < x1; at += 2) {
      draw.fill(at, y, at + 1, y + 1, argb);
    }
  }

  /** Four corner brackets {@code arm} units long and {@code thickness} physical pixels thick, inside the rectangle. */
  static void brackets(UiDraw draw, int x, int y, int w, int h, int arm, int thickness, int argb) {
    if (arm <= 0 || (argb >>> 24) == 0) {
      return;
    }
    int a = Math.min(arm, Math.min(w, h) / 2);
    Chrome.lineH(draw, x, x + a, y, thickness, argb);
    Chrome.lineV(draw, x, y, y + a, thickness, argb);
    Chrome.lineH(draw, x + w - a, x + w, y, thickness, argb);
    Chrome.lineLeftOf(draw, x + w, y, y + a, thickness, argb);
    Chrome.lineAbove(draw, x, x + a, y + h, thickness, argb);
    Chrome.lineV(draw, x, y + h - a, y + h, thickness, argb);
    Chrome.lineAbove(draw, x + w - a, x + w, y + h, thickness, argb);
    Chrome.lineLeftOf(draw, x + w, y + h - a, y + h, thickness, argb);
  }

  /** Soft corner radius in physical pixels: about 1.5 GUI units. */
  static int radius(UiDraw draw) {
    return Math.max(2, (int) Math.round(1.5 * draw.guiScale()));
  }

  /** A one physical pixel outline following a {@link Chrome#roundFill} shape of the same radius. */
  static void roundOutline(UiDraw draw, int x, int y, int w, int h, int radius, int argb) {
    if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
      return;
    }
    double s = draw.guiScale();
    int pw = (int) Math.round(w * s);
    int ph = (int) Math.round(h * s);
    int r = Math.min(radius, Math.min(pw, ph) / 2);
    draw.pushPose();
    draw.translate(x, y);
    draw.scale((float) (1.0 / s));
    draw.fill(r, 0, pw - r, 1, argb);
    draw.fill(r, ph - 1, pw - r, ph, argb);
    draw.fill(0, r, 1, ph - r, argb);
    draw.fill(pw - 1, r, pw, ph - r, argb);
    for (int row = 0; row < r; row++) {
      int inset = inset(r, row);
      int next = row + 1 < r ? inset(r, row + 1) : 0;
      int from = Math.min(inset, next);
      int to = Math.max(inset + 1, next + 1);
      if (row == 0) {
        to = Math.max(to, r);
      }
      draw.fill(from, row, to, row + 1, argb);
      draw.fill(pw - to, row, pw - from, row + 1, argb);
      draw.fill(from, ph - row - 1, to, ph - row, argb);
      draw.fill(pw - to, ph - row - 1, pw - from, ph - row, argb);
    }
    draw.popPose();
  }

  /** The cross at an invalid field's right end. */
  static void cross(UiDraw draw, int x, int y, int w, int h) {
    draw.glyph(Glyph.CLOSE, x + w - Tokens.GRID - CROSS, y + (h - CROSS) / 2, CROSS, Tokens.BAD);
  }

  /** A switch knob's left edge for {@code on} in 0..1. */
  static int knobX(int x, int w, int knob, float on) {
    return x + 2 + Math.round((w - knob - 4) * Math.max(0.0F, Math.min(1.0F, on)));
  }

  /** The theme's faint wash at {@code factor} times its alpha; factors above 1 brighten it. */
  static int wash(Theme theme, float factor) {
    int alpha = Math.min(255, Math.round((theme.faint() >>> 24) * Math.max(0.0F, factor)));
    return (alpha << 24) | (theme.faint() & 0xFFFFFF);
  }

  /** The status colour for a frame's accent, or the line colour. */
  static int accent(Theme theme, int statusArgb) {
    return statusArgb != 0 ? statusArgb : theme.line();
  }

  private static int inset(int radius, int row) {
    double dy = radius - row - 0.5;
    return (int) Math.round(radius - Math.sqrt(Math.max(0.0, radius * (double) radius - dy * dy)));
  }
}
