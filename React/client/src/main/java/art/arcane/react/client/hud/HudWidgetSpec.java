package art.arcane.react.client.hud;

import java.util.Objects;

/**
 * One widget in a layout. {@code source} is the sampler id for graphs and gauges and the renderer id for maps;
 * {@code variant} is "line" or "area" for graphs.
 */
public record HudWidgetSpec(String key, HudWidgetType type, String source, String variant, HudPlacement placement) {
  public static final String LINE = "line";
  public static final String AREA = "area";

  public HudWidgetSpec {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(placement, "placement");
    source = source == null ? "" : source;
    variant = variant == null ? "" : variant;
  }

  public HudWidgetSpec placed(HudPlacement next) {
    return new HudWidgetSpec(key, type, source, variant, next);
  }

  public HudWidgetSpec sourced(String next) {
    return new HudWidgetSpec(key, type, next, variant, placement);
  }

  public HudWidgetSpec varied(String next) {
    return new HudWidgetSpec(key, type, source, next, placement);
  }
}
