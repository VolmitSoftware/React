package art.arcane.react.client.hud;

import java.util.Objects;

/** Where and how a widget draws. Scale 0.25..4, opacity 0.1..1, width in GUI units (0 for the widget's own). */
public record HudPlacement(HudAnchor anchor, double offsetX, double offsetY, double scale, double opacity,
    boolean visible, double width) {
  public static final double MIN_SCALE = 0.25;
  public static final double MAX_SCALE = 4.0;
  public static final double MIN_OPACITY = 0.1;
  public static final double MIN_WIDTH = 40.0;
  public static final double MAX_WIDTH = 640.0;

  public HudPlacement {
    Objects.requireNonNull(anchor, "anchor");
    scale = clamp(finite(scale, 1.0), MIN_SCALE, MAX_SCALE);
    opacity = clamp(finite(opacity, 1.0), MIN_OPACITY, 1.0);
    width = width <= 0.0 || !Double.isFinite(width) ? 0.0 : clamp(width, MIN_WIDTH, MAX_WIDTH);
    offsetX = finite(offsetX, 0.0);
    offsetY = finite(offsetY, 0.0);
  }

  public static HudPlacement at(HudAnchor anchor, double offsetX, double offsetY) {
    return new HudPlacement(anchor, offsetX, offsetY, 1.0, 1.0, true, 0.0);
  }

  public HudPlacement moved(HudAnchor newAnchor, double newX, double newY) {
    return new HudPlacement(newAnchor, newX, newY, scale, opacity, visible, width);
  }

  public HudPlacement scaled(double newScale) {
    return new HudPlacement(anchor, offsetX, offsetY, newScale, opacity, visible, width);
  }

  public HudPlacement faded(double newOpacity) {
    return new HudPlacement(anchor, offsetX, offsetY, scale, newOpacity, visible, width);
  }

  public HudPlacement shown(boolean newVisible) {
    return new HudPlacement(anchor, offsetX, offsetY, scale, opacity, newVisible, width);
  }

  public HudPlacement widened(double newWidth) {
    return new HudPlacement(anchor, offsetX, offsetY, scale, opacity, visible, newWidth);
  }

  private static double finite(double value, double fallback) {
    return Double.isFinite(value) ? value : fallback;
  }

  static double clamp(double value, double min, double max) {
    return Math.max(min, Math.min(max, value));
  }
}
