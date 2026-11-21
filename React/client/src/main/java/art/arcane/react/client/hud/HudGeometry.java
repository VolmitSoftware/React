package art.arcane.react.client.hud;

/** Anchor math: where a placement lands on a screen, and the placement that keeps a rectangle where it is. */
public final class HudGeometry {
  private HudGeometry() {
  }

  /**
   * The on-screen rectangle of a widget measuring {@code width} by {@code height} unscaled units. The widget's own
   * anchor point sits at the screen's anchor point plus the offset; the result is clamped inside the screen.
   */
  public static HudRect place(HudPlacement placement, int width, int height, int screenW, int screenH, HudRect out) {
    int w = (int) Math.round(width * placement.scale());
    int h = (int) Math.round(height * placement.scale());
    HudAnchor anchor = placement.anchor();
    double x = anchor.fx() * screenW + placement.offsetX() - anchor.fx() * w;
    double y = anchor.fy() * screenH + placement.offsetY() - anchor.fy() * h;
    return out.set(clamp((int) Math.round(x), screenW - w), clamp((int) Math.round(y), screenH - h), w, h);
  }

  /** The placement, re-anchored to the screen third holding the rectangle's centre, that puts it at {@code rect}. */
  public static HudPlacement anchorAt(HudPlacement placement, HudRect rect, int screenW, int screenH) {
    HudAnchor anchor = HudAnchor.nearest(rect.x + rect.w / 2.0, rect.y + rect.h / 2.0, screenW, screenH);
    double offsetX = rect.x + anchor.fx() * rect.w - anchor.fx() * screenW;
    double offsetY = rect.y + anchor.fy() * rect.h - anchor.fy() * screenH;
    return placement.moved(anchor, Math.round(offsetX), Math.round(offsetY));
  }

  private static int clamp(int value, int max) {
    return Math.max(0, Math.min(Math.max(0, max), value));
  }
}
