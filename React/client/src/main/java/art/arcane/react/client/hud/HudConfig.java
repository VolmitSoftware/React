package art.arcane.react.client.hud;

import art.arcane.react.client.ui.ClientLook;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Everything {@code react-client.json} holds. Immutable; the renderer swaps whole configs. */
public record HudConfig(ClientLook look, boolean reducedMotion, boolean replaceVanilla, int hudPeriodMs,
    double defaultScale, double defaultOpacity, String active, List<HudLayout> layouts) {
  public static final int VERSION = 2;
  public static final int MIN_PERIOD_MS = 250;
  public static final int MAX_PERIOD_MS = 2000;
  public static final int PERIOD_STEP_MS = 250;

  public HudConfig {
    Objects.requireNonNull(look, "look");
    layouts = List.copyOf(layouts);
    if (layouts.isEmpty()) {
      layouts = HudPresets.all();
    }
    hudPeriodMs = Math.max(MIN_PERIOD_MS, Math.min(MAX_PERIOD_MS, hudPeriodMs));
    defaultScale = HudPlacement.clamp(Double.isFinite(defaultScale) ? defaultScale : 1.0, HudPlacement.MIN_SCALE,
        HudPlacement.MAX_SCALE);
    defaultOpacity = HudPlacement.clamp(Double.isFinite(defaultOpacity) ? defaultOpacity : 1.0,
        HudPlacement.MIN_OPACITY, 1.0);
    if (active == null || find(layouts, active) == null) {
      active = layouts.get(0).name();
    }
  }

  public static HudConfig defaults() {
    return new HudConfig(ClientLook.DEFAULT, false, false, MIN_PERIOD_MS, 1.0, 1.0, HudPresets.OPERATOR,
        HudPresets.all());
  }

  public HudLayout activeLayout() {
    return find(layouts, active);
  }

  public HudLayout layout(String name) {
    return find(layouts, name);
  }

  public HudConfig withLook(ClientLook next) {
    return new HudConfig(next, reducedMotion, replaceVanilla, hudPeriodMs, defaultScale, defaultOpacity, active,
        layouts);
  }

  public HudConfig withReducedMotion(boolean next) {
    return new HudConfig(look, next, replaceVanilla, hudPeriodMs, defaultScale, defaultOpacity, active, layouts);
  }

  public HudConfig withReplaceVanilla(boolean next) {
    return new HudConfig(look, reducedMotion, next, hudPeriodMs, defaultScale, defaultOpacity, active, layouts);
  }

  public HudConfig withPeriod(int next) {
    return new HudConfig(look, reducedMotion, replaceVanilla, next, defaultScale, defaultOpacity, active, layouts);
  }

  public HudConfig withDefaults(double scale, double opacity) {
    return new HudConfig(look, reducedMotion, replaceVanilla, hudPeriodMs, scale, opacity, active, layouts);
  }

  public HudConfig withActive(String name) {
    return new HudConfig(look, reducedMotion, replaceVanilla, hudPeriodMs, defaultScale, defaultOpacity, name,
        layouts);
  }

  /** Replaces the layout of the same name, or appends it. */
  public HudConfig withLayout(HudLayout layout) {
    List<HudLayout> next = new ArrayList<>(layouts);
    int index = indexOf(next, layout.name());
    if (index < 0) {
      next.add(layout);
    } else {
      next.set(index, layout);
    }
    return new HudConfig(look, reducedMotion, replaceVanilla, hudPeriodMs, defaultScale, defaultOpacity, active, next);
  }

  public HudConfig withoutLayout(String name) {
    List<HudLayout> next = new ArrayList<>(layouts);
    int index = indexOf(next, name);
    if (index >= 0 && next.size() > 1) {
      next.remove(index);
    }
    return new HudConfig(look, reducedMotion, replaceVanilla, hudPeriodMs, defaultScale, defaultOpacity,
        name.equals(active) ? next.get(0).name() : active, next);
  }

  /** {@code base}, or {@code base 2}, {@code base 3} and so on until no layout has the name. */
  public String freshName(String base) {
    if (layout(base) == null) {
      return base;
    }
    int number = 2;
    while (layout(base + " " + number) != null) {
      number++;
    }
    return base + " " + number;
  }

  private static HudLayout find(List<HudLayout> layouts, String name) {
    int index = indexOf(layouts, name);
    return index < 0 ? null : layouts.get(index);
  }

  private static int indexOf(List<HudLayout> layouts, String name) {
    for (int index = 0; index < layouts.size(); index++) {
      if (layouts.get(index).name().equals(name)) {
        return index;
      }
    }
    return -1;
  }
}
