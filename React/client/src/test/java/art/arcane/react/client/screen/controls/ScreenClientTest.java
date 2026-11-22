package art.arcane.react.client.screen.controls;

import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.ScreenKind;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.Motion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScreenClientTest {
  private final long[] now = {1_000L};
  private final List<ClientFrame> sent = new ArrayList<>();
  private final List<Route> opened = new ArrayList<>();
  private final ScreenClient client = new ScreenClient((ClientFrame frame) -> sent.add(frame), () -> ClientRole.OPERATOR,
      opened::add);

  @AfterEach
  void restoreClock() {
    Motion.clock(null);
  }

  @Test
  void leavingAMenuClosesTheParentsTheServerStepsBackToWithoutReopeningTheConsole() {
    Motion.clock(() -> now[0]);
    client.accept(menu(1, "monitor-groups"));
    client.accept(menu(2, "monitor-group"));
    int opens = opened.size();
    assertTrue(opens > 0);
    client.close();
    assertTrue(closed(2));
    now[0] += 200L;
    client.accept(menu(3, "monitor-groups"));
    assertTrue(closed(3));
    assertEquals(opens, opened.size());
    client.accept(menu(4, "language"));
    assertEquals(opens + 1, opened.size());
  }

  @Test
  void aMenuOfTheSameKindOpensAgainOnceTheStepsAreOver() {
    Motion.clock(() -> now[0]);
    client.accept(menu(1, "monitor-groups"));
    int opens = opened.size();
    client.close();
    now[0] += ScreenClient.CLOSE_GRACE_MS;
    client.accept(menu(2, "monitor-groups"));
    assertEquals(opens + 1, opened.size());
  }

  private boolean closed(int screenId) {
    for (ClientFrame frame : sent) {
      if (frame instanceof ClientFrame.ScreenClosed && ((ClientFrame.ScreenClosed) frame).screenId() == screenId) {
        return true;
      }
    }
    return false;
  }

  private static ServerFrame.Screen menu(int id, String name) {
    return new ServerFrame.Screen(id, ScreenKind.MENU, MenuTestSupport.menu(name));
  }
}
