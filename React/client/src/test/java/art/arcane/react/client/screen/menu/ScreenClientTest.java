package art.arcane.react.client.screen.menu;

import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ScreenClickKind;
import art.arcane.react.client.protocol.ScreenKind;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.testing.SoftwareDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScreenClientTest {
  private final List<ClientFrame> sent = new ArrayList<>();
  private final MenuTestSupport.Host host = new MenuTestSupport.Host();
  private final ScreenClient client = new ScreenClient((ClientFrame frame) -> sent.add(frame), () -> host);

  @Test
  void aMenuOpensOnceAndTheNextScreenReplacesItInPlace() {
    client.accept(new ServerFrame.Screen(3, ScreenKind.MENU, MenuTestSupport.menu()));
    MenuScreen first = client.menu();
    client.accept(new ServerFrame.Screen(4, ScreenKind.MENU, MenuTestSupport.menu()));

    assertEquals(1, host.opened.size());
    assertSame(first, client.menu());
    assertEquals(4, first.model().screenId);
    assertTrue(sent.isEmpty());
  }

  @Test
  void keysAndClicksSendTheTilesScreenClick() {
    client.accept(new ServerFrame.Screen(5, ScreenKind.MENU, MenuTestSupport.menu()));
    MenuScreen screen = client.menu();
    screen.init(480, 270);
    screen.render(new SoftwareDraw(480, 270, 1.0), -1, -1, 0L);

    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0));
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.TAB, 0, 0));
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, UiKeys.MOD_SHIFT));

    ClientFrame.ScreenClick open = assertInstanceOf(ClientFrame.ScreenClick.class, sent.get(0));
    assertEquals(5, open.screenId());
    assertEquals(10, open.slot());
    assertEquals(ScreenClickKind.LEFT, open.click());
    assertEquals(1, sent.size(), "a tile without a shift left action sends nothing");
  }

  @Test
  void aServerCloseClosesWithoutReportingBack() {
    client.accept(new ServerFrame.Screen(6, ScreenKind.MENU, MenuTestSupport.menu()));
    client.accept(new ServerFrame.Screen(99, ScreenKind.CLOSE, new byte[0]));
    assertEquals(0, host.closes);

    client.accept(new ServerFrame.Screen(6, ScreenKind.CLOSE, new byte[0]));
    assertEquals(1, host.closes);
    assertNull(client.menu());
    assertTrue(sent.isEmpty());
  }

  @Test
  void thePlayerClosingTheMenuReportsTheCurrentScreen() {
    client.accept(new ServerFrame.Screen(8, ScreenKind.MENU, MenuTestSupport.menu()));
    client.accept(new ServerFrame.Screen(9, ScreenKind.MENU, MenuTestSupport.menu()));
    host.close();

    ClientFrame.ScreenClosed closed = assertInstanceOf(ClientFrame.ScreenClosed.class, sent.get(0));
    assertEquals(9, closed.screenId());
    assertNull(client.menu());
    client.accept(new ServerFrame.Screen(10, ScreenKind.MENU, MenuTestSupport.menu()));
    assertEquals(2, host.opened.size());
  }
}
