package art.arcane.react.client.screen.controls;

import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.RequestMethod;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.UiKeys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ControlsPlaceTest {
  private static final String FEATURE = "minecart-tether";

  @BeforeEach
  void setUp() {
    English.install();
    Motion.clock(() -> 50_000L);
  }

  @AfterEach
  void tearDown() {
    LookReset.reset();
    ScreenClient.get().session().close();
  }

  private static ItemsView items(Harness harness) {
    return assertInstanceOf(ItemsView.class, harness.place.view());
  }

  @Test
  void theRouteOpensACategoryAndAnItem() {
    Harness harness = new Harness(ClientRole.OPERATOR, FakeApi.server(), 640, 360).go("controls");
    ItemsView first = items(harness);
    assertEquals(first.group(), harness.place.route().segment(2));

    harness.go("controls/features/Entities & Mobs/" + FEATURE);
    ItemsView view = items(harness);
    assertEquals(FEATURE, view.shown());
    assertEquals("controls/features/Entities%20%26%20Mobs/" + FEATURE, harness.place.route().format());
    assertEquals(3, harness.place.crumbs().size());
    assertFalse(view.editors().fields().isEmpty());
  }

  @Test
  void aSwitchWaitsForTheServerAndCtrlZSendsItBack() {
    FakeApi api = FakeApi.server().hold(true);
    Harness harness = new Harness(ClientRole.OPERATOR, api, 640, 360)
        .go("controls/features/Entities & Mobs/" + FEATURE);
    ItemsView view = items(harness);
    boolean was = view.item(FEATURE).on();

    assertTrue(view.press(FEATURE, !was));
    harness.render();
    assertFalse(view.idle(), "pending until the answer");
    assertFalse(view.press(FEATURE, was), "a pending switch takes no input");
    api.release();
    harness.render();
    assertTrue(view.idle());
    assertEquals(Map.of("enabled", !was), api.calls().get(0).body());
    assertEquals(1, Undo.SESSION.size());

    harness.key(UiKeys.Z, UiKeys.MOD_CONTROL);
    api.release();
    harness.render();
    assertEquals(Map.of("enabled", was), api.calls().get(1).body());
  }

  @Test
  void aRefusedValueReturnsToTheServersAndThePlayerHearsWhy() {
    FakeApi api = FakeApi.server().status("/api/v1/features/" + FEATURE + "/config", 403);
    Harness harness = new Harness(ClientRole.OPERATOR, api, 640, 360)
        .go("controls/features/Entities & Mobs/" + FEATURE);
    ItemsView view = items(harness);
    Field number = null;
    for (Field field : view.editors().fields()) {
      if (field.kind().typed() && number == null) {
        number = field;
      }
    }
    assertNotNull(number);
    String before = number.value();

    assertTrue(view.editors().type(number.key(), number.kind() == Field.Kind.STRING ? "qq" : "777"));
    harness.render();
    assertEquals(before, number.draft());
    assertFalse(number.pending());
    assertTrue(harness.slip.text().contains("403"));
    assertEquals(0, Undo.SESSION.size());
  }

  @Test
  void aTypedValueSendsOnlyThatField() {
    FakeApi api = FakeApi.server();
    Harness harness = new Harness(ClientRole.ADMIN, api, 640, 360).go("controls/server/main/general");
    ItemsView view = items(harness);
    Field first = view.editors().fields().get(0);
    String target = first.kind() == Field.Kind.BOOL ? null : first.kind() == Field.Kind.ENUM
        ? first.options().get((first.options().indexOf(first.value()) + 1) % first.options().size()) : "3";
    if (target == null) {
      view.editors().press(first.key(), null);
    } else if (first.kind() == Field.Kind.ENUM) {
      view.editors().press(first.key(), target);
    } else {
      view.editors().type(first.key(), target);
    }
    harness.render();

    FakeApi.Call call = api.calls().get(0);
    assertEquals(RequestMethod.PUT, call.method());
    assertEquals("/api/v1/config", call.path());
    assertEquals(1, ((Map<?, ?>) call.body()).size());
    assertTrue(((Map<?, ?>) call.body()).containsKey(first.key()));
  }

  @Test
  void theSourceFollowsTheRole() {
    Harness viewer = new Harness(ClientRole.VIEWER, FakeApi.server(), 640, 360).go("controls/server/main");
    assertInstanceOf(LockedView.class, viewer.place.view());
    viewer.go("controls/tweaks");
    assertSame(viewer.place.tweaks(), items(viewer).source());

    MenuSession session = ScreenClient.get().session();
    session.accept(MenuModel.parse(1, MenuTestSupport.menu("settings-root")));
    viewer.go("controls/server");
    ItemsView menu = items(viewer);
    assertInstanceOf(MenuControlSource.class, menu.source());
    assertEquals("cfg-root-main", menu.group());
    viewer.go("controls/features");
    assertInstanceOf(MenuControlSource.class, items(viewer).source());

    Harness admin = new Harness(ClientRole.ADMIN, FakeApi.server(), 640, 360).go("controls/server");
    assertSame(admin.place.config(), items(admin).source());
  }

  @Test
  void theKeyboardWalksTheTreeIntoTheInspector() {
    Harness harness = new Harness(ClientRole.OPERATOR, FakeApi.server(), 640, 360).go("controls/tweaks");
    harness.key(UiKeys.DOWN, 0).key(UiKeys.ENTER, 0);
    String shown = items(harness).shown();
    assertNotNull(shown);
    assertEquals(List.of(shown), items(harness).rest());
  }

  @Test
  void clientLookSavesAsItIsMadeAndUndoes() {
    Harness harness = new Harness(ClientRole.VIEWER, FakeApi.server(), 640, 360).go("controls/client/look");
    LookView look = assertInstanceOf(LookView.class, harness.place.view());
    Style before = harness.renderer.config().look().style();
    look.editors.press("skin", look.fields().get(0).options().get((before.ordinal() + 1) % 3));
    assertEquals(Style.values()[(before.ordinal() + 1) % 3], harness.renderer.config().look().style());
    harness.key(UiKeys.Z, UiKeys.MOD_CONTROL);
    assertEquals(before, harness.renderer.config().look().style());
  }

  @Test
  void everyPaneRendersInTheNarrowGrids() {
    for (int[] size : new int[][] {{640, 360}, {480, 300}, {320, 180}}) {
      Harness harness = new Harness(ClientRole.ADMIN, FakeApi.server(), size[0], size[1]);
      for (String route : List.of("controls/tweaks", "controls/actions", "controls/server/presets",
          "controls/client/hud", "controls/client/look", "controls/client/monitor", "controls/client/language")) {
        harness.go(route);
        assertNotNull(harness.place.view(), route);
      }
    }
  }
}
