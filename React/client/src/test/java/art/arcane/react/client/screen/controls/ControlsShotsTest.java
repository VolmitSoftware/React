package art.arcane.react.client.screen.controls;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Offscreen PNGs of every CONTROLS pane: data, pending, refused, locked and loading, in every skin. */
class ControlsShotsTest {
  private static final String FEATURE = "controls/features/Entities & Mobs/minecart-tether";

  @BeforeEach
  void setUp() {
    English.install();
    Motion.clock(() -> 90_000L);
  }

  @AfterEach
  void tearDown() {
    LookReset.reset();
    ScreenClient.get().session().close();
  }

  @Test
  void everyPaneInEverySkin() throws IOException {
    for (Style style : Style.values()) {
      for (Theme theme : List.of(Theme.MONO, Theme.CYAN)) {
        Tokens.look(new ClientLook(theme, style));
        String suffix = "-" + style.id() + "-" + theme.id();
        shot("feature" + suffix, ClientRole.OPERATOR, FakeApi.server(), FEATURE, 640, 360, null);
        shot("feature-pending" + suffix, ClientRole.OPERATOR, FakeApi.server().hold(true), FEATURE, 640, 360,
            (Harness harness) -> ((ItemsView) harness.place.view()).press("minecart-tether", false));
        shot("feature-viewer" + suffix, ClientRole.VIEWER, FakeApi.server(), FEATURE, 640, 360, null);
        shot("tweaks-loading" + suffix, ClientRole.OPERATOR, new FakeApi(), "controls/tweaks", 640, 360, null);
        shot("config" + suffix, ClientRole.ADMIN, FakeApi.server(), "controls/server/main/general", 640, 360, null);
        shot("config-locked" + suffix, ClientRole.OPERATOR, FakeApi.server(), "controls/server/main", 640, 360, null);
        shot("actions" + suffix, ClientRole.ADMIN, FakeApi.server(), "controls/actions/purge-entities", 640, 360,
            null);
        shot("presets" + suffix, ClientRole.ADMIN, FakeApi.server(), "controls/server/presets/balanced", 640, 360,
            null);
        shot("look" + suffix, ClientRole.VIEWER, FakeApi.server(), "controls/client/look", 640, 360, null);
        shot("hud" + suffix, ClientRole.VIEWER, FakeApi.server(), "controls/client/hud", 640, 360, null);
        shot("monitor" + suffix, ClientRole.VIEWER, FakeApi.server(), "controls/client/monitor", 640, 360,
            (Harness harness) -> monitor());
        shot("language" + suffix, ClientRole.VIEWER, FakeApi.server(), "controls/client/language", 640, 360,
            (Harness harness) -> ScreenClient.get().session().accept(MenuModel.parse(1,
                MenuTestSupport.menu("language"))));
        shot("menu-settings" + suffix, ClientRole.VIEWER, FakeApi.server(), "controls/server", 640, 360,
            (Harness harness) -> ScreenClient.get().session().accept(MenuModel.parse(1,
                MenuTestSupport.menu("settings-root"))));
        shot("feature-small" + suffix, ClientRole.OPERATOR, FakeApi.server(), FEATURE, 320, 180, null);
      }
    }
  }

  private static void monitor() {
    MenuSession session = ScreenClient.get().session();
    session.accept(MenuModel.parse(1, MenuTestSupport.menu("monitor-groups")));
    session.accept(MenuModel.parse(2, MenuTestSupport.menu("monitor-group")));
  }

  private static void shot(String name, ClientRole role, FakeApi api, String route, int width, int height,
      Consumer<Harness> steps) throws IOException {
    ScreenClient.get().session().close();
    Harness harness = new Harness(role, api, width, height);
    harness.go(route);
    if (steps != null) {
      steps.accept(harness);
      harness.render();
    }
    harness.render();
    RenderContext context = new RenderContext();
    Path out = Shots.directory().resolve("controls-" + name.toLowerCase(Locale.ROOT) + "-" + width + ".png");
    Shots.png((UiDraw draw) -> {
      context.set(-1, -1, Motion.now());
      draw.fill(0, 0, width, height, Shots.BACKDROP);
      draw.fill(0, 0, width, height, context.theme().panel());
      harness.place.render(draw, context);
    }, width, height, width >= 640 ? 2.0 : 4.0, out);
    assertTrue(Files.size(out) > 0, name);
  }
}
