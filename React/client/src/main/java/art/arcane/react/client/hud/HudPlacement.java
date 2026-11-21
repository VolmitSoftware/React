package art.arcane.react.client.hud;

import java.util.Objects;

/** Where and how a widget draws. Scale 0.25..4, opacity 0..1, width in GUI units (0 for the widget's own). */
public record HudPlacement(HudAnchor anchor, double offsetX, double offsetY, double scale, double opacity,
    boolean visible, double width) {
  public static final double MIN_SCALE = 0.25;
  public static final double MAX_SCALE = 4.0;

  public HudPlacement {
    Objects.requireNonNull(anchor, "anchor");
  }
}
