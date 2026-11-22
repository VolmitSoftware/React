package art.arcane.react.client.hud;

/**
 * Anchor and unit math. Placements are kept in layout units: a layout is designed on a {@link #REFERENCE_W} by
 * {@link #REFERENCE_H} screen and scaled uniformly to fit the real GUI screen, so it looks the same at every GUI scale
 * and window size.
 */
public final class HudGeometry {
  public static final double REFERENCE_W = 640.0;
  public static final double REFERENCE_H = 360.0;

  private HudGeometry() {
  }

  /** GUI units per layout unit on a {@code screenW} by {@code screenH} GUI screen. */
  public static double factor(int screenW, int screenH) {
    return Math.max(1e-3, Math.min(screenW / REFERENCE_W, screenH / REFERENCE_H));
  }

  /**
   * The on-screen rectangle of a widget whose box is {@code boxW} by {@code boxH} GUI units. The widget's own anchor
   * point sits at the screen's anchor point plus the offset; the result is clamped inside the screen.
   */
  public static HudRect place(HudPlacement placement, int boxW, int boxH, double factor, int screenW, int screenH,
      HudRect out) {
    HudAnchor anchor = placement.anchor();
    double x = anchor.fx() * screenW + placement.offsetX() * factor - anchor.fx() * boxW;
    double y = anchor.fy() * screenH + placement.offsetY() * factor - anchor.fy() * boxH;
    return out.set(clamp((int) Math.round(x), screenW - boxW), clamp((int) Math.round(y), screenH - boxH), boxW,
        boxH);
  }

  /**
   * The placement, re-anchored to the screen third holding the rectangle's centre, that puts it at {@code rect}. With
   * {@code sized} the box takes the rectangle's size too.
   */
  public static HudPlacement anchorAt(HudPlacement placement, HudRect rect, double factor, int screenW, int screenH,
      boolean sized) {
    HudAnchor anchor = HudAnchor.nearest(rect.x + rect.w / 2.0, rect.y + rect.h / 2.0, screenW, screenH);
    double offsetX = (rect.x + anchor.fx() * rect.w - anchor.fx() * screenW) / factor;
    double offsetY = (rect.y + anchor.fy() * rect.h - anchor.fy() * screenH) / factor;
    HudPlacement moved = placement.moved(anchor, units(offsetX), units(offsetY));
    return sized ? moved.sized(units(rect.w / factor), units(rect.h / factor)) : moved;
  }

  /** Layout units kept to a tenth, so saved files stay readable and round trips stay exact. */
  static double units(double value) {
    return Math.round(value * 10.0) / 10.0;
  }

  private static int clamp(int value, int max) {
    return Math.max(0, Math.min(Math.max(0, max), value));
  }
}
