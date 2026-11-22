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
    Qa.register("hud-pick-map", HudQa::pickMap);
    Qa.register("hud-open", HudQa::open);
    Qa.register("hud-layouts", HudQa::layouts);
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

  /** {@code <key>}: opens the map picker for a map widget, as its source control does. */
  private static QaTask pickMap(String[] args) {
    if (Qa.screen() instanceof HudEditScreen edit && args.length > 0 && edit.layout().widget(args[0]) != null) {
      edit.pickMap(args[0], false);
      Qa.log("ok hud-pick-map " + args[0]);
    } else {
      Qa.log("FAIL hud-pick-map: editor not open or no widget " + String.join(" ", args));
    }
    return QaTask.DONE;
  }

  /** {@code add|layouts|source}: opens that popover in the editor, as its button does. */
  private static QaTask open(String[] args) {
    if (Qa.screen() instanceof HudEditScreen edit && args.length > 0 && edit.open(args[0])) {
      Qa.log("ok hud-open " + args[0]);
    } else {
      Qa.log("FAIL hud-open " + String.join(" ", args));
    }
    return QaTask.DONE;
  }

  /** {@code duplicate|reset|delete|export|import|use <name>}: runs a layouts menu action. */
  private static QaTask layouts(String[] args) {
    HudLayouts layouts = new HudLayouts(ReactClient.hud());
    switch (args.length > 0 ? args[0] : "") {
      case "duplicate":
        layouts.duplicate();
        break;
      case "reset":
        layouts.reset();
        break;
      case "delete":
        layouts.delete();
        break;
      case "export":
        layouts.exportActive();
        break;
      case "import":
        layouts.importClipboard();
        break;
      case "use":
        layouts.use(args.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)) : "");
        break;
      default:
        Qa.log("FAIL hud-layouts " + String.join(" ", args));
        return QaTask.DONE;
    }
    Qa.log("ok hud-layouts " + String.join(" ", args) + " active=" + ReactClient.hud().config().active()
        + " layouts=" + ReactClient.hud().config().layouts().size() + " status=" + layouts.status());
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
