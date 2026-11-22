package art.arcane.react.client.hud;

import java.util.Objects;

/**
 * Where and how a widget draws, in layout units ({@link HudGeometry#REFERENCE_W} by {@link HudGeometry#REFERENCE_H}
 * screen, scaled to the real one). Width and height are the box, 0 for the widget's own; scale sizes the contents
 * inside the box; opacity 0.1..1.
 */
public record HudPlacement(HudAnchor anchor, double offsetX, double offsetY, double width, double height,
    double scale, double opacity, boolean visible) {
  public static final double MIN_SCALE = 0.25;
  public static final double MAX_SCALE = 4.0;
  public static final double MIN_OPACITY = 0.1;
  public static final double MIN_SIZE = 8.0;
  public static final double MAX_SIZE = 4096.0;

  public HudPlacement {
    Objects.requireNonNull(anchor, "anchor");
    scale = clamp(finite(scale, 1.0), MIN_SCALE, MAX_SCALE);
    opacity = clamp(finite(opacity, 1.0), MIN_OPACITY, 1.0);
    width = size(width);
    height = size(height);
    offsetX = finite(offsetX, 0.0);
    offsetY = finite(offsetY, 0.0);
  }

  public static HudPlacement at(HudAnchor anchor, double offsetX, double offsetY) {
    return new HudPlacement(anchor, offsetX, offsetY, 0.0, 0.0, 1.0, 1.0, true);
  }

  public HudPlacement moved(HudAnchor newAnchor, double newX, double newY) {
    return new HudPlacement(newAnchor, newX, newY, width, height, scale, opacity, visible);
  }

  public HudPlacement scaled(double newScale) {
    return new HudPlacement(anchor, offsetX, offsetY, width, height, newScale, opacity, visible);
  }

  public HudPlacement faded(double newOpacity) {
    return new HudPlacement(anchor, offsetX, offsetY, width, height, scale, newOpacity, visible);
  }

  public HudPlacement shown(boolean newVisible) {
    return new HudPlacement(anchor, offsetX, offsetY, width, height, scale, opacity, newVisible);
  }

  /** The same placement with a {@code newWidth} by {@code newHeight} box; 0 on an axis follows the widget. */
  public HudPlacement sized(double newWidth, double newHeight) {
    return new HudPlacement(anchor, offsetX, offsetY, newWidth, newHeight, scale, opacity, visible);
  }

  private static double size(double value) {
    return value <= 0.0 || !Double.isFinite(value) ? 0.0 : clamp(value, MIN_SIZE, MAX_SIZE);
  }

  private static double finite(double value, double fallback) {
    return Double.isFinite(value) ? value : fallback;
  }

  static double clamp(double value, double min, double max) {
    return Math.max(min, Math.min(max, value));
  }
}
