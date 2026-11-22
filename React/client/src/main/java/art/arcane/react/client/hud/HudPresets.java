package art.arcane.react.client.hud;

import java.util.List;

/**
 * The built-in layouts. No value shows twice in one layout: the monitor leaves out what a graph or gauge beside it
 * shows, and no graph or gauge repeats TPS, which the monitor always leads with.
 */
public final class HudPresets {
  public static final String MINIMAL = "Minimal";
  public static final String OPERATOR = "Operator";
  public static final String DIAGNOSTICS = "Diagnostics";
  public static final List<String> NAMES = List.of(MINIMAL, OPERATOR, DIAGNOSTICS);

  private static final String MSPT = "tick-time";
  private static final String MEMORY = "memory-used-after-gc";
  private static final String GC_TIME = "gc-time-percent";
  /** Below the boss bars, which hold the top centre. */
  private static final double ALERTS_Y = 40;

  private HudPresets() {
  }

  public static List<HudLayout> all() {
    return List.of(minimal(), operator(), diagnostics());
  }

  /** The preset named {@code name}, or null. */
  public static HudLayout named(String name) {
    for (HudLayout layout : all()) {
      if (layout.name().equals(name)) {
        return layout;
      }
    }
    return null;
  }

  public static HudLayout minimal() {
    return new HudLayout(MINIMAL, List.of(
        widget("monitor-1", HudWidgetType.MONITOR, "", HudAnchor.TOP_LEFT, 6, 6, 0),
        widget("alerts-1", HudWidgetType.ALERTS, "", HudAnchor.TOP, 0, ALERTS_Y, 0)));
  }

  public static HudLayout operator() {
    return new HudLayout(OPERATOR, List.of(
        widget("monitor-1", HudWidgetType.MONITOR, "", HudAnchor.TOP_LEFT, 6, 6, 0),
        widget("alerts-1", HudWidgetType.ALERTS, "", HudAnchor.TOP, 0, ALERTS_Y, 0),
        widget("owners-1", HudWidgetType.OWNERS, "", HudAnchor.TOP_RIGHT, -6, 6, 0),
        widget("graph-1", HudWidgetType.GRAPH, MSPT, HudAnchor.BOTTOM_RIGHT, -6, -6, 0)));
  }

  public static HudLayout diagnostics() {
    return new HudLayout(DIAGNOSTICS, List.of(
        widget("monitor-1", HudWidgetType.MONITOR, "", HudAnchor.TOP_LEFT, 6, 6, 0),
        widget("alerts-1", HudWidgetType.ALERTS, "", HudAnchor.TOP, 0, ALERTS_Y, 0),
        widget("owners-1", HudWidgetType.OWNERS, "", HudAnchor.TOP_RIGHT, -6, 6, 0),
        widget("gauge-1", HudWidgetType.GAUGE, MSPT, HudAnchor.TOP_RIGHT, -6, 110, 0),
        widget("graph-1", HudWidgetType.GRAPH, GC_TIME, HudAnchor.TOP_LEFT, 6, 148, 0),
        new HudWidgetSpec("graph-2", HudWidgetType.GRAPH, MEMORY, HudWidgetSpec.AREA,
            HudPlacement.at(HudAnchor.BOTTOM_RIGHT, -6, -6))));
  }

  private static HudWidgetSpec widget(String key, HudWidgetType type, String source, HudAnchor anchor, double x,
      double y, double width) {
    return new HudWidgetSpec(key, type, source, type == HudWidgetType.GRAPH ? HudWidgetSpec.LINE : "",
        new HudPlacement(anchor, x, y, width, 0, 1.0, 1.0, true));
  }
}
