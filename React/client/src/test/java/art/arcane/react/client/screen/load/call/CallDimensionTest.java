package art.arcane.react.client.screen.load.call;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.screen.Crumb;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.screen.load.LoadPlace;
import art.arcane.react.client.screen.load.LoadWindow;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.kit.FlameRows;
import art.arcane.react.client.ui.kit.Slip;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CallDimensionTest {
  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  @Test
  void operatorStartsAndStopsFromOneFixedSlot() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.OPERATOR).render();
    CaptureControls controls = rig.dimension.controls();
    int slotX = controls.run().x();
    int slotW = controls.run().w();
    assertEquals(ControlState.NORMAL, controls.run().state());

    rig.click(controls.faster());
    assertTrue(rig.dimension.threadsToggle().value(), "the stopped profiler sampled all threads");
    rig.click(rig.dimension.threadsToggle());
    api.get("/api/v1/profiler", "profiler-state-running.json");
    rig.click(controls.run());
    TraceApi.Call start = api.calls().get(0);
    assertEquals(RequestMethod.POST, start.method());
    assertEquals(Map.of("action", "start", "intervalMs", 20, "threads", "server"), start.map());
    assertTrue(rig.dimension.profiler().running());
    assertEquals(Slip.Kind.OK, rig.host.slip().kind());
    assertEquals(slotX, controls.run().x(), "the start or stop slot never moves");
    assertEquals(slotW, controls.run().w());
    assertFalse(rig.dimension.threadsToggle().state() == ControlState.NORMAL, "threads apply only while stopped");

    api.send(RequestMethod.POST, "/api/v1/profiler", 200, "profiler-stop.json");
    rig.click(controls.run());
    assertEquals(Map.of("action", "stop"), api.calls().get(1).map());
    assertFalse(rig.dimension.profiler().running());
    assertEquals(slotX, controls.run().x());
  }

  @Test
  void startAnswerOutranksAStalePoll() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.ADMIN).render();
    rig.click(rig.dimension.controls().run());
    assertTrue(rig.dimension.profiler().running(), "the poll still says idle, the start answer says running");
    assertEquals(rig.dimension.controls().run().label(), new TraceWords().stop);
    assertEquals(1, api.calls().size());
  }

  @Test
  void pendingRequestShowsItsVerbAndBlocksTheSlot() {
    TraceApi api = TraceApi.server().hold();
    TraceRig rig = new TraceRig(api, ClientRole.OPERATOR).render();
    rig.click(rig.dimension.controls().run());
    assertEquals(Slip.Kind.PENDING, rig.host.slip().kind());
    assertEquals(ControlState.PENDING, rig.dimension.controls().run().state());
    rig.click(rig.dimension.controls().run());
    assertEquals(1, api.calls().size(), "a pending control takes no input");
    api.answer();
    rig.render();
    assertEquals(Slip.Kind.OK, rig.host.slip().kind());
  }

  @Test
  void refusedStartReportsTheStatusAndFreesTheSlot() {
    TraceApi api = TraceApi.server().send(RequestMethod.POST, "/api/v1/profiler", 403, "error-403.json");
    TraceRig rig = new TraceRig(api, ClientRole.OPERATOR).render();
    rig.click(rig.dimension.controls().run());
    assertEquals(Slip.Kind.ERROR, rig.host.slip().kind());
    assertEquals(new TraceWords().denied, rig.host.slip().text());
    assertEquals(ControlState.NORMAL, rig.dimension.controls().run().state());
    assertFalse(rig.dimension.profiler().running());
  }

  @Test
  void resetAndDeleteWaitForTheSheet() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.OPERATOR).render();
    rig.click(rig.dimension.controls().reset());
    assertTrue(rig.dimension.sheet().isOpen());
    assertTrue(api.calls().isEmpty(), "reset waits for its confirm");
    rig.key(UiKeys.ESCAPE);
    assertFalse(rig.dimension.sheet().isOpen());
    rig.click(rig.dimension.controls().reset()).key(UiKeys.TAB).key(UiKeys.ENTER);
    assertEquals(Map.of("action", "reset"), api.calls().get(0).map());

    rig.go("load/call/" + TraceApi.CAPTURE).render();
    rig.click(rig.dimension.deleteButton());
    assertEquals(1, api.calls().size());
    rig.key(UiKeys.TAB).key(UiKeys.ENTER);
    assertEquals(RequestMethod.DELETE, api.calls().get(1).method());
    assertEquals("/api/v1/snapshots/" + TraceApi.CAPTURE, api.calls().get(1).path());
    assertNull(rig.dimension.captureId(), "deleting the open capture returns to Live");
  }

  @Test
  void savesOpensAndExportsCaptures() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.OPERATOR).render();
    assertEquals(1, rig.dimension.captures().captures());
    assertEquals(ControlState.DISABLED, rig.dimension.exportButton().state(), "Live has nothing to export");
    rig.click(rig.dimension.saveButton());
    assertEquals("/api/v1/snapshots", api.calls().get(0).path());
    assertEquals(Map.of("kind", "profile"), api.calls().get(0).map());

    CaptureList list = rig.dimension.captures();
    rig.clickAt(list.x() + list.w() / 2, list.y() + 16 + 8);
    assertEquals(TraceApi.CAPTURE, rig.dimension.captureId());
    assertEquals(Route.parse("load/call/" + TraceApi.CAPTURE), rig.host.routes.get(rig.host.routes.size() - 1));
    assertTrue(api.fetched().contains("/api/v1/snapshots/" + TraceApi.CAPTURE));
    assertTrue(rig.dimension.model().tree().size() > 0);
    assertEquals(2, rig.dimension.model().owners().size());
    List<Crumb> crumbs = rig.dimension.crumbs();
    assertEquals("client fixture", crumbs.get(0).label());

    rig.click(rig.dimension.exportButton());
    assertEquals(RequestMethod.GET, api.calls().get(1).method());
    assertEquals(1, rig.clipboard.size());
    assertTrue(rig.clipboard.get(0).startsWith("{\"meta\":{\"id\":\"" + TraceApi.CAPTURE));
    assertTrue(rig.dimension.back());
    assertNull(rig.dimension.captureId());
  }

  @Test
  void viewerSeesTheProfileButNoControls() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.VIEWER).render();
    rig.click(rig.dimension.controls().run());
    rig.click(rig.dimension.controls().reset());
    rig.click(rig.dimension.saveButton());
    assertTrue(api.calls().isEmpty());
    assertEquals(ControlState.DISABLED, rig.dimension.saveButton().state());
    assertEquals(ControlState.DISABLED, rig.dimension.threadsToggle().state());
    assertTrue(rig.dimension.model().tree().size() > 0);
    rig.go("load/call/" + TraceApi.CAPTURE).render();
    assertEquals(ControlState.NORMAL, rig.dimension.exportButton().state(), "export only reads");
    assertEquals(ControlState.DISABLED, rig.dimension.deleteButton().state());
  }

  @Test
  void ownerArgumentFiltersAndJoinsTheBreadcrumb() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.VIEWER).go("load/call?owner=React").render();
    ProfileView model = rig.dimension.model();
    assertEquals("React", model.owner());
    assertEquals(ProfileView.View.HOT, model.view());
    assertTrue(api.fetched().contains(TraceApi.HOT + "&owner=React"));
    assertTrue(model.hot().size() > 0);
    for (ProfileView.HotRow row : model.hot()) {
      assertEquals("React", row.owner);
    }
    assertEquals(2, rig.dimension.crumbs().size());
    assertEquals(Route.parse("load/call?owner=React"), rig.dimension.route());

    rig.go("load/call?arg=React").render();
    assertEquals("React", model.owner(), "the old owner argument still narrows");
    assertTrue(rig.dimension.back(), "Escape clears the owner first");
    assertNull(model.owner());
    assertEquals(1, rig.dimension.crumbs().size());
    assertFalse(rig.dimension.back());
  }

  @Test
  void clickingAnOwnerNarrowsToIt() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.VIEWER).render();
    rig.dimension.segments().select(2);
    rig.render();
    assertEquals(ProfileView.View.OWNERS, rig.dimension.model().view());
    CallList list = rig.dimension.list();
    rig.clickAt(list.x() + list.w() / 2, list.rowsY() + 16 + 8);
    assertEquals("React", rig.dimension.model().owner());
    assertEquals(ProfileView.View.HOT, rig.dimension.model().view());
  }

  @Test
  void treeAndFlameSelectionStayLinked() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.VIEWER).render();
    ProfileView model = rig.dimension.model();
    assertEquals(ProfileView.View.TREE, model.view());
    CallList list = rig.dimension.list();
    rig.clickAt(list.x() + list.w() / 2, list.rowsY() + 16 + 8);
    int row = model.selected(ProfileView.View.TREE);
    assertEquals(1, row);
    int bar = model.selected(ProfileView.View.FLAME);
    assertTrue(bar >= 0, "the tree row marks its flame bar");
    assertEquals(model.tree().row(row).key, model.flame().bar(bar).key);
    assertEquals(bar, rig.dimension.flame().selected());

    int deep = -1;
    for (int index = 0; index < model.flame().size(); index++) {
      if (model.flame().bar(index).row >= 3) {
        deep = index;
        break;
      }
    }
    assertTrue(deep >= 0);
    String key = model.flame().bar(deep).key;
    rig.dimension.flame().select(-1);
    clickBar(rig, deep);
    int picked = model.selected(ProfileView.View.TREE);
    assertTrue(picked >= 0, "the flame bar reveals its tree row");
    assertEquals(key, model.tree().row(picked).key);

    clickBar(rig, model.selected(ProfileView.View.FLAME));
    assertTrue(model.flame().focused(), "a second click re-roots the flame");
  }

  @Test
  void hoverPreviewsTheFrameInTheInspector() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.VIEWER).render();
    CallList list = rig.dimension.list();
    rig.hoverAt(list.x() + 20, list.rowsY() + 8).render();
    Detail shown = rig.dimension.inspector().shown(rig.now());
    assertEquals(rig.dimension.model().tree().row(0), shown);
    assertEquals(4, rig.dimension.facts().size());
  }

  @Test
  void failedListShowsItsStatusAndRetries() {
    TraceApi api = TraceApi.server().fail(TraceApi.TREE, 500);
    TraceRig rig = new TraceRig(api, ClientRole.VIEWER).render();
    assertFalse(rig.dimension.model().loaded(ProfileView.View.TREE));
    api.get(TraceApi.TREE, "profiler-tree.json");
    rig.render();
    assertTrue(rig.dimension.model().loaded(ProfileView.View.TREE));
  }

  @Test
  void narrowToolsMoveTheControlsIntoAStrip() {
    TraceApi api = TraceApi.server();
    TraceRig roomy = new TraceRig(api, ClientRole.OPERATOR, 640, 360, 400).render();
    assertFalse(roomy.dimension.fallback());
    TraceRig tight = new TraceRig(TraceApi.server(), ClientRole.OPERATOR, 640, 360, 52).render();
    assertTrue(tight.dimension.fallback());
    assertTrue(tight.dimension.controls().run().w() > 0);
    assertNotEquals(roomy.dimension.list().y(), tight.dimension.list().y());
  }

  @Test
  void regularWidthFoldsTheFlameIntoTheViews() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.VIEWER, 480, 300, 400).render();
    assertEquals(5, rig.dimension.segments().labels().size());
    rig.dimension.segments().select(4);
    rig.render();
    assertEquals(ProfileView.View.FLAME, rig.dimension.model().view());
    assertTrue(rig.dimension.model().flame().size() > 0);
  }

  @Test
  void sheetKeysReachTheDimensionInsideLoad() {
    TraceApi api = TraceApi.server();
    TraceRig rig = new TraceRig(api, ClientRole.OPERATOR).render();
    LoadPlace place = new LoadPlace(new LoadWindow.Shared(), rig.dimension);
    place.attach(rig.host);
    rig.click(rig.dimension.controls().reset());
    assertTrue(rig.dimension.sheet().isOpen());
    for (int key : new int[] {UiKeys.TAB, UiKeys.ENTER}) {
      place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, key, 0, 0));
      place.key(new UiKeyEvent(UiKeyEvent.Action.RELEASE, key, 0, 0));
    }
    assertEquals(Map.of("action", "reset"), api.calls().get(0).map());
  }

  @Test
  void tabLeavesCallForTheDimensionSwitchAndComesBack() {
    TraceRig rig = new TraceRig(TraceApi.server(), ClientRole.OPERATOR).render();
    LoadPlace place = new LoadPlace(new LoadWindow.Shared(), rig.dimension);
    place.attach(rig.host);
    int presses = 0;
    while (rig.host.focus().current() == null && presses++ < 64) {
      assertTrue(place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.TAB, 0, 0)));
    }
    assertNotNull(rig.host.focus().current(), "Tab past CALL's last control reaches the dimension switch");
    assertTrue(presses > 1);
    place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.TAB, 0, 0));
    assertNull(rig.host.focus().current(), "Tab from the switch goes back into CALL");
  }

  private static void clickBar(TraceRig rig, int bar) {
    FlameLayout.Bar target = rig.dimension.model().flame().bar(bar);
    FlameRows rows = rig.dimension.flame();
    int x = rows.x() + Math.round((target.start + target.width / 2.0F) * rows.w());
    int y = rows.y() + target.row * FlameRows.ROW_H + 4;
    rig.clickAt(x, y);
  }
}
