package art.arcane.react.client.screen.menu;

import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ScreenClickKind;
import art.arcane.react.client.protocol.ScreenKind;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.controls.ScreenClient;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScreenClientTest {
  private final List<ClientFrame> sent = new ArrayList<>();
  private final MenuTestSupport.Host host = new MenuTestSupport.Host();
  private final ScreenClient client = new ScreenClient((ClientFrame frame) -> sent.add(frame), () -> host);

  private MenuScreen open(int id, String name) {
    client.accept(new ServerFrame.Screen(id, ScreenKind.MENU, MenuTestSupport.menu(name)));
    MenuScreen screen = client.menu();
    screen.init(640, 360);
    render(screen);
    return screen;
  }

  private static void render(MenuScreen screen) {
    screen.render(new SoftwareDraw(640, 360, 1.0), -1, -1, 0L);
  }

  private ClientFrame.ScreenClick click(int index) {
    return assertInstanceOf(ClientFrame.ScreenClick.class, sent.get(index));
  }

  @Test
  void aMenuOpensOnceAndTheNextScreenReplacesItInPlace() {
    MenuScreen first = open(3, "monitor-groups");
    client.accept(new ServerFrame.Screen(4, ScreenKind.MENU, MenuTestSupport.menu("monitor-group")));

    assertEquals(1, host.opened.size());
    assertSame(first, client.menu());
    assertEquals(4, first.screenId());
    assertEquals("monitor.group", first.view());
    assertTrue(sent.isEmpty());
  }

  @Test
  void namedButtonsSendTheClickTheServerExpects() {
    MenuScreen screen = open(5, "monitor-group");

    assertTrue(screen.press("sample-mspt", "remove", null));
    assertTrue(screen.press("sample-mspt", "up", null));
    assertTrue(screen.press("sample-mspt", "header", null));
    assertTrue(screen.press("addnew", "add-sampler", null));

    assertEquals(ScreenClickKind.SHIFT_RIGHT, click(0).click());
    assertEquals(1, click(0).slot());
    assertEquals(ScreenClickKind.RIGHT, click(1).click());
    assertEquals(ScreenClickKind.LEFT, click(2).click());
    assertEquals(9, click(3).slot());
  }

  @Test
  void theFirstSamplerCannotMoveUp() {
    MenuScreen screen = open(5, "monitor-group");

    assertFalse(screen.press("sample-tps", "up", null));
    assertTrue(screen.press("sample-tps", "down", null));
    assertEquals(ScreenClickKind.SHIFT_LEFT, click(0).click());
  }

  @Test
  void deletingAGroupAsksFirst() {
    MenuScreen screen = open(5, "monitor-group");

    assertTrue(screen.press("deletegroup", "delete-group", null));
    assertTrue(sent.isEmpty());
    render(screen);
    assertTrue(screen.answer(true));
    assertEquals(ScreenClickKind.SHIFT_LEFT, click(0).click());
    assertEquals(12, click(0).slot());
  }

  @Test
  void presetsAskBeforeApplying() {
    MenuScreen screen = open(2, "settings-root");

    assertTrue(screen.press("cfg-preset-balanced", "preset", null));
    assertTrue(sent.isEmpty());
    render(screen);
    assertTrue(screen.answer(false));
    assertTrue(sent.isEmpty());
    render(screen);
    assertTrue(screen.press("cfg-preset-balanced", "preset", null));
    render(screen);
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0));
    assertEquals(34, click(0).slot());
  }

  @Test
  void typedValuesGoBackAsInput() {
    MenuScreen screen = open(6, "settings-fields");

    assertTrue(screen.press("cfg-feature.dynamic-view-distance.WarmupSeconds", "input", "60"));
    assertTrue(screen.press("cfg-feature.dynamic-view-distance.BypassPermission", "input", "react.view"));
    assertTrue(screen.pressView(FieldListView.STEP_UP, 4));

    ClientFrame.ScreenInput warmup = assertInstanceOf(ClientFrame.ScreenInput.class, sent.get(0));
    assertEquals(3, warmup.slot());
    assertEquals("60", warmup.text());
    assertEquals("react.view", assertInstanceOf(ClientFrame.ScreenInput.class, sent.get(1)).text());
    assertEquals("0.26", assertInstanceOf(ClientFrame.ScreenInput.class, sent.get(2)).text());
  }

  @Test
  void enumOptionsAreChosenFromTheirList() {
    MenuScreen screen = open(6, "settings-fields");

    assertTrue(screen.pressView(FieldListView.PICK, 5));
    render(screen);
    assertTrue(screen.pressView(FieldListView.OPTION, 3));
    render(screen);
    assertTrue(screen.press("cfg-feature.dynamic-view-distance.Mode", "previous", null));

    assertEquals("AGGRESSIVE", assertInstanceOf(ClientFrame.ScreenInput.class, sent.get(0)).text());
    assertEquals(ScreenClickKind.RIGHT, click(1).click());
  }

  @Test
  void theKeyboardReachesEveryControl() {
    MenuScreen screen = open(7, "settings-index");

    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.DOWN, 0, 0));
    render(screen);
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.DOWN, 0, 0));
    render(screen);
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0));

    assertEquals(1, sent.size());
    assertEquals(0, click(0).slot());
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.BACKSPACE, 0, 0));
    assertEquals(12, click(1).slot());
  }

  @Test
  void arrowsMoveAlongRowsAndColumns() {
    MenuScreen screen = open(7, "monitor-group");

    for (int key : new int[]{UiKeys.DOWN, UiKeys.DOWN, UiKeys.RIGHT, UiKeys.ENTER}) {
      screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, key, 0, 0));
      render(screen);
    }

    assertEquals(1, sent.size());
    assertEquals(1, click(0).slot());
    assertEquals(ScreenClickKind.RIGHT, click(0).click(), "right of the second header radio is its move up button");
  }

  @Test
  void aNewGroupIsNamedInPlace() {
    MenuScreen screen = open(8, "monitor-groups");

    assertTrue(screen.pressView(GroupListView.NEW, 0));
    "Lag".codePoints().forEach((int c) -> screen.character(c, 0));
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0));

    ClientFrame.ScreenInput input = assertInstanceOf(ClientFrame.ScreenInput.class, sent.get(0));
    assertEquals(3, input.slot());
    assertEquals("Lag", input.text());
  }

  @Test
  void aServerCloseClosesWithoutReportingBack() {
    open(6, "settings-root");
    client.accept(new ServerFrame.Screen(99, ScreenKind.CLOSE, new byte[0]));
    assertEquals(0, host.closes);

    client.accept(new ServerFrame.Screen(6, ScreenKind.CLOSE, new byte[0]));
    assertEquals(1, host.closes);
    assertNull(client.menu());
    assertTrue(sent.isEmpty());
  }

  @Test
  void thePlayerClosingTheMenuReportsTheCurrentScreen() {
    open(8, "settings-root");
    client.accept(new ServerFrame.Screen(9, ScreenKind.MENU, MenuTestSupport.menu("settings-index")));
    host.close();

    ClientFrame.ScreenClosed closed = assertInstanceOf(ClientFrame.ScreenClosed.class, sent.get(0));
    assertEquals(9, closed.screenId());
    assertNull(client.menu());
    client.accept(new ServerFrame.Screen(10, ScreenKind.MENU, MenuTestSupport.menu()));
    assertEquals(2, host.opened.size());
  }

  @Test
  void languagePickerAppliesThePickedLanguageOnly() {
    MenuScreen screen = open(11, "language");

    assertFalse(screen.press("locale-de_DE", "pick-locale", null));
    assertTrue(screen.pressView(LanguageView.ROW, 2));
    render(screen);
    assertTrue(screen.press("locale-es_ES", "pick-locale", null));
    assertTrue(screen.press("scope-server", "scope", null));
    assertTrue(screen.press("locale-reset", "reset", null));

    assertEquals(5, click(0).slot());
    assertEquals(ScreenClickKind.LEFT, click(0).click());
    assertEquals(1, click(1).slot());
    assertEquals(2, click(2).slot());
  }
}
