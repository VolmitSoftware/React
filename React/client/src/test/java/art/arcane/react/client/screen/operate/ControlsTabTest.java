package art.arcane.react.client.screen.operate;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.ui.UiKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ControlsTabTest {
  @BeforeEach
  void english() {
    TabDriver.english();
  }

  private static int tweakIndex() {
    Bodies.Controls tweaks = FakeOperateApi.read("tweaks.json", Bodies.Controls.class);
    for (int index = 0; index < tweaks.data().length; index++) {
      if (tweaks.data()[index].id.equals(Fixtures.TWEAK)) {
        return index;
      }
    }
    throw new AssertionError("fixture lacks " + Fixtures.TWEAK);
  }

  @Test
  void operatorFlipsATweakAndAppliesAKnob() {
    FakeOperateApi api = Fixtures.server();
    ControlsTab tab = new ControlsTab(api, () -> ClientRole.OPERATOR);
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    driver.click(ControlsTab.SECTION, ControlsTab.Section.TWEAKS.ordinal());
    int index = tweakIndex();
    driver.click(ControlsTab.TOGGLE, index);
    assertEquals(RequestMethod.PUT, api.calls().get(0).method());
    assertEquals("/api/v1/tweaks/" + Fixtures.TWEAK, api.calls().get(0).path());
    assertEquals(Map.of("enabled", false), api.calls().get(0).map());

    driver.click(ControlsTab.SELECT, index);
    assertEquals("targetTicksLived", tab.form().field(0).key());
    assertFalse(driver.has(ControlsTab.APPLY, 0), "nothing to apply yet");
    driver.click(FormView.FOCUS, 0).key(UiKeys.BACKSPACE).key(UiKeys.BACKSPACE).type("90").key(UiKeys.ENTER);
    driver.click(FormView.TOGGLE, 2);
    assertTrue(tab.form().dirty());
    driver.click(ControlsTab.APPLY, 0);
    FakeOperateApi.Call apply = api.calls().get(1);
    assertEquals("/api/v1/tweaks/" + Fixtures.TWEAK + "/config", apply.path());
    assertEquals(Map.of("targetTicksLived", 5690L, "ignoreNamedItems", false), apply.map());
    driver.render();
    assertFalse(tab.form().dirty(), "applied edits become the server's values");
  }

  @Test
  void invalidKnobBlocksApply() {
    ControlsTab tab = new ControlsTab(Fixtures.server(), () -> ClientRole.OPERATOR);
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    driver.click(ControlsTab.SECTION, ControlsTab.Section.TWEAKS.ordinal()).click(ControlsTab.SELECT, tweakIndex());
    driver.click(FormView.FOCUS, 1).type(".5.");
    assertFalse(tab.form().valid());
    assertFalse(driver.has(ControlsTab.APPLY, 0));
    assertTrue(driver.has(ControlsTab.REVERT, 0));
    driver.click(ControlsTab.REVERT, 0);
    assertTrue(tab.form().valid());
  }

  @Test
  void actionRunsWithParametersAndFollowsItsTicket() {
    FakeOperateApi api = Fixtures.server().get("/api/v1/actions/tickets/3e14dcf2-6529-4beb-9fab-c971173aa101",
        "action-ticket-pending.json");
    ControlsTab tab = new ControlsTab(api, () -> ClientRole.OPERATOR);
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    driver.click(ControlsTab.SECTION, ControlsTab.Section.ACTIONS.ordinal());
    driver.click(FormView.FOCUS, 0).key(UiKeys.BACKSPACE).key(UiKeys.BACKSPACE).type("5");
    driver.click(ControlsTab.RUN, 0);
    FakeOperateApi.Call run = api.calls().get(0);
    assertEquals("/api/v1/actions/capture-profile/execute", run.path());
    assertEquals(Map.of("params", Map.of("seconds", 5L)), run.map());
    driver.render();
    assertEquals("queued", tab.ticket().state());
    assertFalse(driver.has(ControlsTab.RUN, 0), "one run at a time");
    api.get("/api/v1/actions/tickets/3e14dcf2-6529-4beb-9fab-c971173aa101", "action-ticket-done.json");
    driver.render();
    assertEquals("done", tab.ticket().state());
    assertTrue(tab.ticket().message().startsWith("Saved 1 local profile"));
    assertTrue(driver.has(ControlsTab.RUN, 0));
  }

  @Test
  void destructiveActionsNeedAdminAndAConfirm() {
    FakeOperateApi api = Fixtures.server().send(RequestMethod.POST, "/api/v1/actions/collect-garbage/execute", 202,
        "action-execute.json");
    ControlsTab operator = new ControlsTab(api, () -> ClientRole.OPERATOR);
    TabDriver driver = new TabDriver(operator, operator::hits).render();
    driver.click(ControlsTab.SECTION, ControlsTab.Section.ACTIONS.ordinal()).click(ControlsTab.SELECT, 2);
    assertFalse(driver.has(ControlsTab.RUN, 0));

    ControlsTab admin = new ControlsTab(api, () -> ClientRole.ADMIN);
    driver = new TabDriver(admin, admin::hits).render();
    driver.click(ControlsTab.SECTION, ControlsTab.Section.ACTIONS.ordinal()).click(ControlsTab.SELECT, 2);
    driver.click(ControlsTab.RUN, 0);
    assertTrue(api.calls().isEmpty());
    driver.click(ConfirmBox.OK, 0);
    assertEquals(Map.of("params", Map.of("postGcWaitTicks", 2L), "confirm", true), api.calls().get(0).map());
  }

  @Test
  void viewerSeesReadOnlyControls() {
    FakeOperateApi api = Fixtures.server();
    ControlsTab tab = new ControlsTab(api, () -> ClientRole.VIEWER);
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    assertFalse(driver.has(ControlsTab.TOGGLE, 0));
    driver.click(ControlsTab.SECTION, ControlsTab.Section.TWEAKS.ordinal()).click(ControlsTab.SELECT, tweakIndex());
    assertFalse(driver.has(FormView.FOCUS, 0));
    assertFalse(driver.has(FormView.TOGGLE, 2));
    assertFalse(driver.has(ControlsTab.APPLY, 0));
    driver.click(ControlsTab.SECTION, ControlsTab.Section.ACTIONS.ordinal());
    assertFalse(driver.has(ControlsTab.RUN, 0));
    assertTrue(api.calls().isEmpty());
  }

  @Test
  void configEditsApplyAcrossSectionsAndPresetsConfirm() {
    FakeOperateApi api = Fixtures.server();
    ConfigTab tab = new ConfigTab(api, () -> ClientRole.ADMIN);
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    assertEquals("main.language", tab.form().field(0).key());
    driver.click(FormView.NEXT, 0).click(FormView.TOGGLE, 1);
    driver.click(ConfigTab.SECTION, 1);
    driver.click(ConfigTab.APPLY, 0);
    Map<String, Object> changes = api.calls().get(0).map();
    assertEquals(2, changes.size());
    assertEquals("de_DE", changes.get("main.language"));
    assertEquals(Boolean.FALSE, changes.get("main.metrics"));

    driver.click(ConfigTab.PRESET, 2);
    assertEquals(1, api.calls().size());
    driver.click(ConfirmBox.OK, 0);
    assertEquals("/api/v1/config/preset/balanced", api.calls().get(1).path());
  }

  @Test
  void configIsAdminOnly() {
    FakeOperateApi api = Fixtures.server();
    ConfigTab tab = new ConfigTab(api, () -> ClientRole.OPERATOR);
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    assertEquals(ClientRole.ADMIN, tab.minRole());
    assertEquals(0, tab.hits().size());
    assertTrue(api.fetched().isEmpty(), "a refused role does not even ask");
  }
}
