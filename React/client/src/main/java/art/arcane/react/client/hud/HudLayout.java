package art.arcane.react.client.hud;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** A named set of widgets. Immutable; edits produce new layouts, which is what undo keeps. */
public record HudLayout(String name, List<HudWidgetSpec> widgets) {
  public HudLayout {
    Objects.requireNonNull(name, "name");
    widgets = List.copyOf(widgets);
  }

  public HudLayout renamed(String next) {
    return new HudLayout(next, widgets);
  }

  public int indexOf(String key) {
    for (int index = 0; index < widgets.size(); index++) {
      if (widgets.get(index).key().equals(key)) {
        return index;
      }
    }
    return -1;
  }

  public HudWidgetSpec widget(String key) {
    int index = indexOf(key);
    return index < 0 ? null : widgets.get(index);
  }

  public HudLayout replaced(HudWidgetSpec spec) {
    int index = indexOf(spec.key());
    if (index < 0) {
      return this;
    }
    List<HudWidgetSpec> next = new ArrayList<>(widgets);
    next.set(index, spec);
    return new HudLayout(name, next);
  }

  public HudLayout added(HudWidgetSpec spec) {
    List<HudWidgetSpec> next = new ArrayList<>(widgets);
    next.add(spec);
    return new HudLayout(name, next);
  }

  public HudLayout removed(String key) {
    List<HudWidgetSpec> next = new ArrayList<>(widgets);
    next.removeIf((HudWidgetSpec spec) -> spec.key().equals(key));
    return new HudLayout(name, next);
  }

  /** A key not used by any widget yet, {@code <type>-<n>}. */
  public String freshKey(HudWidgetType type) {
    int number = 1;
    while (indexOf(type.id() + "-" + number) >= 0) {
      number++;
    }
    return type.id() + "-" + number;
  }
}
