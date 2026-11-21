package art.arcane.react.client.screen.operate;

import art.arcane.react.client.Lang;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.ConsoleTab;
import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeys;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Offscreen PNGs of every operate tab from the captured payloads, in every style and two themes. */
class OperateShotsTest {
  @BeforeEach
  void english() {
    TabDriver.english();
  }

  private static final int CONSOLE_W = Tokens.CONSOLE_MAX_W;
  private static final int CONSOLE_H = Tokens.CONSOLE_MAX_H;
  private static final List<Theme> THEMES = List.of(Theme.MONO, Theme.CYAN);

  @AfterAll
  static void restore() {
    Tokens.look(ClientLook.DEFAULT);
    Motion.clock(null);
  }

  @Test
  void rendersEveryTabInEveryStyle() throws IOException {
    Motion.clock(() -> 10_000L);
    List<Path> written = new ArrayList<>();
    for (Style style : Style.values()) {
      for (Theme theme : THEMES) {
        Tokens.look(new ClientLook(theme, style));
        String suffix = "-" + style.id() + "-" + theme.id() + ".png";
        written.add(shot("profiler-owners" + suffix, profiler(ClientRole.ADMIN, ProfileView.View.OWNERS, null)));
        written.add(shot("profiler-hot" + suffix, profiler(ClientRole.ADMIN, ProfileView.View.HOT, null)));
        written.add(shot("profiler-tree" + suffix, profiler(ClientRole.ADMIN, ProfileView.View.TREE, null)));
        written.add(shot("profiler-tree-react" + suffix, profiler(ClientRole.ADMIN, ProfileView.View.TREE, "React")));
        written.add(shot("profiler-flame" + suffix, profiler(ClientRole.ADMIN, ProfileView.View.FLAME, null)));
        written.add(shot("profiler-viewer" + suffix, profiler(ClientRole.VIEWER, ProfileView.View.OWNERS, null)));
        written.add(shot("snapshots-list" + suffix, snapshots(ClientRole.OPERATOR, (TabDriver driver) -> {
        })));
        written.add(shot("snapshots-frozen-profile" + suffix, snapshots(ClientRole.OPERATOR,
            (TabDriver driver) -> driver.click(SnapshotsTab.OPEN, 1).click(ProfileView.VIEW_TAB,
                ProfileView.View.TREE.ordinal()))));
        written.add(shot("snapshots-frozen-heatmap" + suffix, snapshots(ClientRole.OPERATOR,
            (TabDriver driver) -> driver.click(SnapshotsTab.OPEN, 0))));
        written.add(shot("snapshots-delete-confirm" + suffix, snapshots(ClientRole.OPERATOR,
            (TabDriver driver) -> driver.click(SnapshotsTab.DELETE, 0))));
        written.add(shot("snapshots-viewer" + suffix, snapshots(ClientRole.VIEWER, (TabDriver driver) -> {
        })));
        written.add(shot("controls-features" + suffix, controls(ClientRole.OPERATOR, (TabDriver driver) -> {
        })));
        written.add(shot("controls-tweak-edit" + suffix, controls(ClientRole.OPERATOR, (TabDriver driver) -> {
          driver.click(ControlsTab.SECTION, ControlsTab.Section.TWEAKS.ordinal());
          driver.click(ControlsTab.SELECT, 1).click(FormView.FOCUS, 0).key(UiKeys.BACKSPACE).type("9");
          driver.click(FormView.TOGGLE, 2);
        })));
        written.add(shot("controls-action-ticket" + suffix, controls(ClientRole.OPERATOR, (TabDriver driver) -> {
          driver.click(ControlsTab.SECTION, ControlsTab.Section.ACTIONS.ordinal()).click(ControlsTab.RUN, 0).render();
        })));
        written.add(shot("controls-action-form" + suffix, controls(ClientRole.ADMIN, (TabDriver driver) -> {
          driver.click(ControlsTab.SECTION, ControlsTab.Section.ACTIONS.ordinal()).click(ControlsTab.SELECT, 3);
        })));
        written.add(shot("controls-viewer" + suffix, controls(ClientRole.VIEWER, (TabDriver driver) -> {
          driver.click(ControlsTab.SECTION, ControlsTab.Section.TWEAKS.ordinal()).click(ControlsTab.SELECT, 1);
        })));
        written.add(shot("config-admin" + suffix, config(ClientRole.ADMIN, (TabDriver driver) -> {
          driver.click(FormView.NEXT, 0).click(FormView.TOGGLE, 1);
        })));
        written.add(shot("config-preset-confirm" + suffix, config(ClientRole.ADMIN,
            (TabDriver driver) -> driver.click(ConfigTab.PRESET, 2))));
        written.add(shot("config-operator" + suffix, config(ClientRole.OPERATOR, (TabDriver driver) -> {
        })));
      }
    }
    for (Path path : written) {
      assertTrue(Files.size(path) > 0, path.toString());
    }
  }

  private static ConsoleTab profiler(ClientRole role, ProfileView.View view, String owner) {
    FakeOperateApi api = Fixtures.server().get("/api/v1/profiler", "profiler-state-running.json");
    ProfilerTab tab = new ProfilerTab(api, () -> role, "Plugin");
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    if (owner != null) {
      tab.profile().owner(owner);
    }
    driver.click(ProfileView.VIEW_TAB, view.ordinal());
    return tab;
  }

  private static ConsoleTab snapshots(ClientRole role, Consumer<TabDriver> steps) {
    SnapshotsTab tab = new SnapshotsTab(Fixtures.server(), () -> role, "Plugin", ZoneOffset.UTC);
    steps.accept(new TabDriver(tab, tab::hits).render());
    return tab;
  }

  private static ConsoleTab controls(ClientRole role, Consumer<TabDriver> steps) {
    FakeOperateApi api = Fixtures.server().get("/api/v1/actions/tickets/3e14dcf2-6529-4beb-9fab-c971173aa101",
        "action-ticket-done.json");
    ControlsTab tab = new ControlsTab(api, () -> role);
    steps.accept(new TabDriver(tab, tab::hits).render());
    return tab;
  }

  private static ConsoleTab config(ClientRole role, Consumer<TabDriver> steps) {
    ConfigTab tab = new ConfigTab(Fixtures.server(), () -> role);
    steps.accept(new TabDriver(tab, tab::hits).render());
    return tab;
  }

  /** The tab inside a console frame, the way the console screen places it. */
  private static Path shot(String name, ConsoleTab tab) {
    RenderContext context = new RenderContext();
    return Shots.png((UiDraw draw) -> {
      context.set(-1, -1, Motion.now());
      context.skin().frame(draw, 0, 0, CONSOLE_W, CONSOLE_H, context.theme(), FrameRole.CONSOLE);
      context.skin().header(draw, Tokens.PAD, 0, CONSOLE_W - 2 * Tokens.PAD, Tokens.HEADER, context.theme(),
          Lang.get(tab.titleKey()));
      tab.bounds(Tokens.PAD, Tokens.HEADER + 4, CONSOLE_W - 2 * Tokens.PAD, CONSOLE_H - Tokens.HEADER - 4 - Tokens.PAD);
      tab.render(draw, context);
    }, CONSOLE_W, CONSOLE_H, 2.0, Shots.directory().resolve("operate").resolve(name));
  }
}
