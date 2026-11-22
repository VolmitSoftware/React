package art.arcane.react.client.screen.controls;

import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.ScreenKind;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Menu frames route into the console, and the monitor and language panes send the acts the menus expect. */
class MenuPanesTest {
  private final List<ClientFrame> sent = new ArrayList<>();
  private final List<Route> opened = new ArrayList<>();
  private ClientRole role = ClientRole.VIEWER;
  private final ScreenClient client = new ScreenClient(sent::add, () -> role, opened::add);

  @BeforeEach
  void setUp() {
    English.install();
    Motion.clock(() -> 70_000L);
  }

  @AfterEach
  void tearDown() {
    LookReset.reset();
    ScreenClient.get().session().close();
  }

  private void frame(int id, String name) {
    client.accept(new ServerFrame.Screen(id, ScreenKind.MENU, MenuTestSupport.menu(name)));
  }

  @Test
  void menusOpenTheirPlaceInControls() {
    frame(1, "monitor-groups");
    frame(2, "language");
    frame(3, "settings-root");

    assertEquals(List.of(Route.parse("controls/client/monitor"), Route.parse("controls/client/language?scope=self"),
        Route.parse("controls/server")), opened);
    assertTrue(sent.isEmpty());
    assertEquals(MenuSession.Kind.SETTINGS, client.session().kind());
  }

  @Test
  void anAdminsSettingsMenuIsClosedAndTheApiUsed() {
    role = ClientRole.ADMIN;
    frame(4, "settings-index");

    assertEquals(4, assertInstanceOf(ClientFrame.ScreenClosed.class, sent.get(0)).screenId());
    assertEquals(Route.parse("controls/features"), opened.get(0));
    assertEquals(0, client.session().levels());
  }

  @Test
  void aServerCloseKeepsTheConsoleAndDetaches() {
    frame(5, "language");
    client.accept(new ServerFrame.Screen(5, ScreenKind.CLOSE, new byte[0]));

    assertEquals(1, opened.size());
    assertTrue(!client.session().open());
    assertTrue(sent.isEmpty());
  }

  @Test
  void monitorActsAreTheMenusTileOps() {
    Harness harness = new Harness(ClientRole.VIEWER, FakeApi.server(), 640, 360).go("controls/client/monitor");
    MenuSession session = ScreenClient.get().session();
    session.accept(MenuModel.parse(1, MenuTestSupport.menu("monitor-groups")));
    harness.render();
    session.accept(MenuModel.parse(2, MenuTestSupport.menu("monitor-group")));
    harness.render();
    MonitorView view = assertInstanceOf(MonitorView.class, harness.place.view());

    assertEquals("CPU", view.selected());
    assertEquals(List.of("tps", "mspt", "cpu-process", "tick-spread"), view.samplerIds());
    view.move(2, 0);
    assertTrue(session.busy(), "two up clicks queue one after the other");
    view.renameTo("Lag");
    assertEquals("Lag", view.selected());
  }

  @Test
  void theLanguagePaneAsksForItsScope() {
    Harness harness = new Harness(ClientRole.ADMIN, FakeApi.server(), 640, 360).go("controls/server/language");
    MenuSession session = ScreenClient.get().session();
    session.accept(MenuModel.parse(1, MenuTestSupport.menu("language")));
    harness.render();

    assertTrue(session.busy(), "the server scope tile was pressed");
    LanguageView view = assertInstanceOf(LanguageView.class, harness.place.view());
    assertEquals(null, view.model(), "the self scope is not shown in the server pane");
  }
}
