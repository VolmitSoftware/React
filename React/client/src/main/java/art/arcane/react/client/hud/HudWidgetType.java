package art.arcane.react.client.hud;

import art.arcane.react.client.ui.Glyph;

import java.util.function.Function;

/** The kinds of widget a layout can hold. */
public enum HudWidgetType {
  MONITOR("monitor", Glyph.TPS, MonitorWidget::new),
  GRAPH("graph", Glyph.MSPT, GraphWidget::new),
  GAUGE("gauge", Glyph.TPS, GaugeWidget::new),
  OWNERS("owners", Glyph.OWNER, OwnersWidget::new),
  ALERTS("alerts", Glyph.WARN, AlertsWidget::new),
  MAP("map", Glyph.MAP, MapWidget::new);

  private final String id;
  private final Glyph glyph;
  private final Function<HudWidgetSpec, HudWidget> factory;

  HudWidgetType(String id, Glyph glyph, Function<HudWidgetSpec, HudWidget> factory) {
    this.id = id;
    this.glyph = glyph;
    this.factory = factory;
  }

  public String id() {
    return id;
  }

  public Glyph glyph() {
    return glyph;
  }

  public String labelKey() {
    return "react.client.hud.widget." + id;
  }

  public HudWidget create(HudWidgetSpec spec) {
    return factory.apply(spec);
  }

  /** The type named {@code id}, or null. */
  public static HudWidgetType byId(String id) {
    for (HudWidgetType type : values()) {
      if (type.id.equals(id)) {
        return type;
      }
    }
    return null;
  }
}
