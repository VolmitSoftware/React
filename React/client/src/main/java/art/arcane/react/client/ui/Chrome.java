package art.arcane.react.client.ui;

/** Shared drawing helpers for skins and kit components, several of them in physical pixels for crisp edges. */
public final class Chrome {
  private Chrome() {
  }

  /** Physical pixels of an emphasis line: 2 at GUI scale 1 and 2, then one GUI unit. */
  public static int emphasis(UiDraw draw) {
    return Math.max(2, (int) Math.round(draw.guiScale()));
  }

  /** Physical pixels per GUI unit, at least 1. */
  public static int scale(UiDraw draw) {
    return Math.max(1, (int) Math.round(draw.guiScale()));
  }

  /** A horizontal line {@code thickness} physical pixels tall hanging from the top of GUI row {@code y}. */
  public static void lineH(UiDraw draw, int x0, int x1, int y, int thickness, int argb) {
    if (x1 <= x0 || thickness <= 0 || (argb >>> 24) == 0) {
      return;
    }
    if (thickness == 1) {
      draw.hairlineH(x0, x1, y, argb);
      return;
    }
    double s = draw.guiScale();
    begin(draw, x0, y);
    draw.fill(0, 0, (int) Math.round((x1 - x0) * s), thickness, argb);
    draw.popPose();
  }

  /** A horizontal line {@code thickness} physical pixels tall sitting on the top of GUI row {@code y}. */
  public static void lineAbove(UiDraw draw, int x0, int x1, int y, int thickness, int argb) {
    if (x1 <= x0 || thickness <= 0 || (argb >>> 24) == 0) {
      return;
    }
    double s = draw.guiScale();
    begin(draw, x0, y);
    draw.fill(0, -thickness, (int) Math.round((x1 - x0) * s), 0, argb);
    draw.popPose();
  }

  /** A vertical line {@code thickness} physical pixels wide from the left of GUI column {@code x}. */
  public static void lineV(UiDraw draw, int x, int y0, int y1, int thickness, int argb) {
    if (y1 <= y0 || thickness <= 0 || (argb >>> 24) == 0) {
      return;
    }
    if (thickness == 1) {
      draw.hairlineV(x, y0, y1, argb);
      return;
    }
    double s = draw.guiScale();
    begin(draw, x, y0);
    draw.fill(0, 0, thickness, (int) Math.round((y1 - y0) * s), argb);
    draw.popPose();
  }

  /** A vertical line ending at the right edge of GUI column {@code x - 1}. */
  public static void lineLeftOf(UiDraw draw, int x, int y0, int y1, int thickness, int argb) {
    if (y1 <= y0 || thickness <= 0 || (argb >>> 24) == 0) {
      return;
    }
    double s = draw.guiScale();
    begin(draw, x, y0);
    draw.fill(-thickness, 0, 0, (int) Math.round((y1 - y0) * s), argb);
    draw.popPose();
  }

  /** A one physical pixel outline just inside the rectangle. */
  public static void outline(UiDraw draw, int x, int y, int w, int h, int argb) {
    if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
      return;
    }
    draw.hairlineH(x, x + w, y, argb);
    lineAbove(draw, x, x + w, y + h, 1, argb);
    draw.hairlineV(x, y, y + h, argb);
    lineLeftOf(draw, x + w, y, y + h, 1, argb);
  }

  /** The keyboard focus mark: an outline one GUI unit outside the control. */
  public static void focusRing(UiDraw draw, int x, int y, int w, int h, Theme theme) {
    outline(draw, x - 1, y - 1, w + 2, h + 2, theme.line());
  }

  /** A filled rectangle whose corners are cut to a quarter circle of {@code radius} physical pixels. */
  public static void roundFill(UiDraw draw, int x, int y, int w, int h, int radius, int argb) {
    if (w <= 0 || h <= 0 || (argb >>> 24) == 0) {
      return;
    }
    double s = draw.guiScale();
    int pw = (int) Math.round(w * s);
    int ph = (int) Math.round(h * s);
    int r = Math.min(radius, Math.min(pw, ph) / 2);
    begin(draw, x, y);
    for (int row = 0; row < r; row++) {
      int inset = inset(r, row);
      draw.fill(inset, row, pw - inset, row + 1, argb);
      draw.fill(inset, ph - row - 1, pw - inset, ph - row, argb);
    }
    draw.fill(0, r, pw, ph - r, argb);
    draw.popPose();
  }

  /** The top {@code thickness} physical rows of a {@link #roundFill} shape, for a skin's accent edge. */
  public static void roundTop(UiDraw draw, int x, int y, int w, int thickness, int radius, int argb) {
    if (w <= 0 || thickness <= 0 || (argb >>> 24) == 0) {
      return;
    }
    double s = draw.guiScale();
    int pw = (int) Math.round(w * s);
    begin(draw, x, y);
    for (int row = 0; row < thickness; row++) {
      int inset = row < radius ? inset(radius, row) : 0;
      draw.fill(inset, row, pw - inset, row + 1, argb);
    }
    draw.popPose();
  }

  /** The text top that centres a line of {@code font} in a row {@code h} tall at {@code y}. */
  public static int middle(UiDraw draw, int y, int h, UiFont font) {
    return y + (h - draw.lineHeight(font) + 1) / 2;
  }

  /** {@code argb} with its alpha multiplied by {@code factor}. */
  public static int fade(int argb, float factor) {
    int alpha = Math.round((argb >>> 24) * Math.max(0.0F, Math.min(1.0F, factor)));
    return (alpha << 24) | (argb & 0xFFFFFF);
  }

  private static int inset(int radius, int row) {
    double dy = radius - row - 0.5;
    return (int) Math.round(radius - Math.sqrt(Math.max(0.0, radius * (double) radius - dy * dy)));
  }

  private static void begin(UiDraw draw, int x, int y) {
    draw.pushPose();
    draw.translate(x, y);
    draw.scale((float) (1.0 / draw.guiScale()));
  }
}
