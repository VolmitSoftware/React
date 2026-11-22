package art.arcane.react.client.screen.controls;

import art.arcane.react.client.qa.Qa;
import art.arcane.react.client.qa.QaTask;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.screen.LegacyPlace;
import art.arcane.react.client.screen.LegacyTabs;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.screen.operate.ConfigTab;
import art.arcane.react.client.screen.operate.ControlsTab;
import art.arcane.react.client.screen.operate.OperateSweep;
import art.arcane.react.client.settings.ClientSettingsScreen;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.List;
import java.util.function.Supplier;

/**
 * CONTROLS. Until the place is built it hosts the Controls and Config tabs; {@code controls/client} opens the client
 * settings screen, and server menus still open as menu screens.
 */
public final class ControlsPlace extends LegacyPlace {
  private boolean openClient;

  public ControlsPlace() {
    this(List.of(ControlsTab::new, ConfigTab::new));
  }

  public ControlsPlace(List<Supplier<ConsoleTab>> tabs) {
    super("controls", Glyph.CONFIG, tabs);
  }

  public static void install() {
    ScreenClient.install();
    Qa.register("controls-sweep", (String[] args) -> sweep(null));
    Qa.register("pose", (String[] args) -> sweep(args.length > 0 ? args[0] : ""));
  }

  /** The operate sweep over the hosted tabs; {@code pose} null runs the full controls pass. */
  private static QaTask sweep(String pose) {
    if (!(Qa.screen() instanceof ConsoleScreen console)) {
      Qa.log("FAIL " + (pose == null ? "controls-sweep" : "pose") + ": console not open");
      return QaTask.DONE;
    }
    OperateSweep.Console view = new OperateSweep.Console() {
      @Override
      public void open(String tabId, String argument) {
        Route route = LegacyTabs.route(tabId);
        if (route != null) {
          console.go(route);
        }
      }

      @Override
      public ConsoleTab selected() {
        return console.current() instanceof ControlsPlace place ? place.tabs().selected() : null;
      }

      @Override
      public boolean key(UiKeyEvent event) {
        return console.key(event);
      }

      @Override
      public boolean mouse(UiMouseEvent event) {
        return console.mouse(event);
      }

      @Override
      public boolean character(int codePoint, int modifiers) {
        return console.character(codePoint, modifiers);
      }
    };
    OperateSweep sweep = pose == null ? OperateSweep.controls(view, Qa::log) : OperateSweep.pose(view, Qa::log, pose);
    sweep.start();
    Qa.log("ok " + (pose == null ? "controls-sweep" : "pose " + pose) + " started");
    return () -> {
      sweep.pump();
      return sweep.done();
    };
  }

  @Override
  protected String tabFor(String segment) {
    return "server".equals(segment) ? "config" : "controls";
  }

  @Override
  protected String segmentFor(String tabId) {
    return "config".equals(tabId) ? "server" : "features";
  }

  @Override
  public void navigate(Route next) {
    super.navigate(next);
    if ("client".equals(next.segment(1))) {
      openClient = true;
    }
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (openClient) {
      openClient = false;
      ClientSettingsScreen.open();
      return;
    }
    super.render(draw, context);
  }
}
