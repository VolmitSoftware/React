package art.arcane.react.client.screen.operate;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.RequestMethod;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfilerTabTest {
  @BeforeEach
  void english() {
    TabDriver.english();
  }

  @Test
  void adminRunsAFullProfileCycle() {
    FakeOperateApi api = Fixtures.server();
    ProfilerTab tab = new ProfilerTab(api, () -> ClientRole.ADMIN, "Plugin");
    TabDriver driver = new TabDriver(tab, tab::hits).render();

    driver.click(ProfilerTab.INTERVAL_UP, 0).click(ProfilerTab.THREADS, 0);
    api.get("/api/v1/profiler", "profiler-state-running.json");
    driver.click(ProfilerTab.START, 0);
    List<FakeOperateApi.Call> calls = api.calls();
    assertEquals(RequestMethod.POST, calls.get(0).method());
    assertEquals(Map.of("action", "start", "intervalMs", 20, "threads", "all"), calls.get(0).map());

    driver.render();
    assertTrue(driver.has(ProfilerTab.STOP, 0), "a running profiler offers stop");
    assertEquals(2, tab.profile().ownerRows());

    driver.click(ProfileView.OWNER_ROW, 1);
    assertEquals("React", tab.profile().owner());
    assertEquals(ProfileView.View.HOT, tab.profile().view());
    assertTrue(api.fetched().contains(Fixtures.HOT + "&owner=React"));
    assertTrue(tab.profile().hotRows() > 0);

    driver.click(ProfileView.VIEW_TAB, ProfileView.View.TREE.ordinal());
    assertTrue(api.fetched().contains(Fixtures.TREE + "&owner=React"));
    assertTrue(tab.profile().treeRows().size() > 0);
    driver.click(ProfileView.TREE_ROW, 0);

    driver.click(ProfileView.CLEAR_OWNER, 0);
    assertNull(tab.profile().owner());
    driver.click(ProfileView.VIEW_TAB, ProfileView.View.FLAME.ordinal());
    assertTrue(tab.profile().flame().size() > 0);
    driver.click(ProfileView.FLAME_BAR, 1);
    assertTrue(tab.profile().flame().focused());
    driver.click(ProfileView.FLAME_BACK, 0);

    driver.click(ProfilerTab.SNAPSHOT, 0);
    assertEquals("/api/v1/snapshots", calls.get(1).path());
    assertEquals(Map.of("kind", "profile"), calls.get(1).map());

    driver.render().click(ProfilerTab.STOP, 0);
    assertEquals(Map.of("action", "stop"), calls.get(2).map());

    api.get("/api/v1/profiler", "profiler-stop.json");
    driver.render().click(ProfilerTab.RESET, 0);
    assertEquals(3, calls.size(), "reset waits for its confirm");
    driver.click(ConfirmBox.OK, 0);
    assertEquals(Map.of("action", "reset"), calls.get(3).map());
  }

  @Test
  void startAnswerOutranksAStalePoll() {
    FakeOperateApi api = Fixtures.server();
    ProfilerTab tab = new ProfilerTab(api, () -> ClientRole.ADMIN, "Plugin");
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    driver.click(ProfilerTab.START, 0).render();
    assertTrue(driver.has(ProfilerTab.STOP, 0), "the poll still says idle, the start answer says running");
    assertFalse(driver.has(ProfilerTab.START, 0));
    assertEquals(1, api.calls().size());
  }

  @Test
  void viewerSeesTheProfileButCannotChangeIt() {
    FakeOperateApi api = Fixtures.server().get("/api/v1/profiler", "profiler-state-running.json");
    ProfilerTab tab = new ProfilerTab(api, () -> ClientRole.VIEWER, "Plugin");
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    assertFalse(driver.has(ProfilerTab.STOP, 0));
    assertFalse(driver.has(ProfilerTab.START, 0));
    assertFalse(driver.has(ProfilerTab.RESET, 0));
    assertFalse(driver.has(ProfilerTab.SNAPSHOT, 0));
    assertFalse(driver.has(ProfilerTab.INTERVAL_UP, 0));
    driver.click(ProfileView.VIEW_TAB, ProfileView.View.HOT.ordinal());
    assertTrue(tab.profile().hotRows() > 0);
    assertTrue(api.calls().isEmpty());
  }

  @Test
  void ownersTabRequestOpensTheProfilerFiltered() {
    ProfilerTab.showOwner("React");
    ProfilerTab tab = new ProfilerTab(Fixtures.server(), () -> ClientRole.VIEWER, "Plugin");
    tab.opened();
    assertEquals("React", tab.profile().owner());
    assertEquals(ProfileView.View.HOT, tab.profile().view());
  }

  @Test
  void deniedMutationShowsItsStatusAndSendsNothingElse() {
    FakeOperateApi api = Fixtures.server().send(RequestMethod.POST, "/api/v1/profiler", 403, "error-403.json");
    ProfilerTab tab = new ProfilerTab(api, () -> ClientRole.OPERATOR, "Plugin");
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    driver.click(ProfilerTab.START, 0);
    driver.render();
    assertEquals(1, api.calls().size());
    assertTrue(driver.has(ProfilerTab.START, 0), "the button is usable again after the refusal");
  }

  @Test
  void snapshotsOpenFrozenAndDeleteBehindAConfirm() {
    FakeOperateApi api = Fixtures.server();
    SnapshotsTab tab = new SnapshotsTab(api, () -> ClientRole.OPERATOR, "Plugin", ZoneOffset.UTC);
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    assertEquals(2, tab.rows());
    driver.click(SnapshotsTab.OPEN, 1);
    assertTrue(tab.frozenOpen());
    assertTrue(api.fetched().contains("/api/v1/snapshots/" + Fixtures.PROFILE_SNAPSHOT));
    assertEquals(2, tab.frozenView().ownerRows());
    driver.click(ProfileView.VIEW_TAB, ProfileView.View.TREE.ordinal());
    assertTrue(tab.frozenView().treeRows().size() > 0);
    driver.click(SnapshotsTab.BACK, 0);
    assertFalse(tab.frozenOpen());

    driver.click(SnapshotsTab.DELETE, 0);
    assertTrue(api.calls().isEmpty());
    driver.click(ConfirmBox.OK, 0);
    assertEquals(RequestMethod.DELETE, api.calls().get(0).method());
    assertEquals("/api/v1/snapshots/" + Fixtures.HEATMAP_SNAPSHOT, api.calls().get(0).path());

    driver.click(SnapshotsTab.TAKE_HEATMAP, 0);
    assertEquals(Map.of("kind", "heatmap", "heatmap", Map.of("id", "adapt-runtime-pressure-overlay")),
        api.calls().get(1).map());
  }

  @Test
  void viewerCannotTakeOrDeleteSnapshots() {
    SnapshotsTab tab = new SnapshotsTab(Fixtures.server(), () -> ClientRole.VIEWER, "Plugin", ZoneOffset.UTC);
    TabDriver driver = new TabDriver(tab, tab::hits).render();
    assertFalse(driver.has(SnapshotsTab.DELETE, 0));
    assertFalse(driver.has(SnapshotsTab.TAKE_PROFILE, 0));
    assertTrue(driver.has(SnapshotsTab.OPEN, 0));
  }
}
