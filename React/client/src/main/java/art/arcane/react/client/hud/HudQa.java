package art.arcane.react.client.hud;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.qa.Qa;
import art.arcane.react.client.qa.QaTask;

/** The HUD's scripted checks on the {@link Qa} bridge. */
public final class HudQa {
  private HudQa() {
  }

  public static void install() {
    Qa.register("hud-layout", HudQa::layout);
    Qa.register("hud-size", HudQa::size);
    Qa.register("hud-select", HudQa::select);
    Qa.register("hud-add", HudQa::add);
    Qa.register("hud-state", (String[] args) -> state());
  }

  /** {@code <preset>}: applies a preset layout. */
  private static QaTask layout(String[] args) {
    HudLayout preset = args.length > 0 ? HudPresets.named(args[0]) : null;
    if (preset == null) {
      Qa.log("FAIL hud-layout " + String.join(" ", args));
      return QaTask.DONE;
    }
    ReactClient.hud().applyLayout(preset);
    Qa.log("ok hud-layout " + args[0]);
    return QaTask.DONE;
  }

  /** {@code <key> <width> <height>} in layout units; 0 follows the widget. */
  private static QaTask size(String[] args) {
    HudLayout layout = ReactClient.hud().config().activeLayout();
    HudWidgetSpec spec = args.length < 3 ? null : layout.widget(args[0]);
    if (spec == null) {
      Qa.log("FAIL hud-size " + String.join(" ", args));
      return QaTask.DONE;
    }
    ReactClient.hud().applyLayout(layout.replaced(spec.placed(spec.placement().sized(Double.parseDouble(args[1]),
        Double.parseDouble(args[2])))));
    Qa.log("ok hud-size " + String.join(" ", args));
    return QaTask.DONE;
  }

  private static QaTask select(String[] args) {
    if (Qa.screen() instanceof HudEditScreen edit && args.length > 0) {
      edit.select(args[0]);
      Qa.log("ok hud-select " + edit.selected());
    } else {
      Qa.log("FAIL hud-select: editor not open");
    }
    return QaTask.DONE;
  }

  private static QaTask add(String[] args) {
    if (Qa.screen() instanceof HudEditScreen edit && args.length > 0) {
      edit.add(HudWidgetType.byId(args[0]));
      Qa.log("ok hud-add " + args[0] + " selected=" + edit.selected());
    } else {
      Qa.log("FAIL hud-add: editor not open");
    }
    return QaTask.DONE;
  }

  private static QaTask state() {
    HudRenderer hud = ReactClient.hud();
    StringBuilder monitors = new StringBuilder();
    for (HudWidgetSpec spec : hud.config().activeLayout().widgets()) {
      if (spec.type() == HudWidgetType.MONITOR) {
        monitors.append(spec.key()).append('=').append(spec.placement().visible()).append(' ');
      }
    }
    Qa.log("ok hud-state visible=" + hud.visible() + " replaceVanilla=" + hud.config().replaceVanilla() + " monitors="
        + monitors.toString().trim() + " monitorShown=" + hud.monitorShown());
    for (HudWidgetSpec spec : hud.config().activeLayout().widgets()) {
      Qa.log("hud-widget " + spec.key() + " source=" + spec.source() + " variant=" + spec.variant() + " "
          + spec.placement());
    }
    for (HudFeed.Group group : ReactClient.feed().monitorGroups()) {
      Qa.log("monitor-group " + group.name() + " #" + Integer.toHexString(group.argb() & 0xFFFFFF) + " "
          + group.samplerIds());
    }
    return QaTask.DONE;
  }
}
