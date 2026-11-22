package art.arcane.react.client.screen.controls;

import art.arcane.react.client.protocol.ScreenClickKind;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.ui.Motion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The menu session against a scripted server that holds one screen per player. */
class MenuSessionTest {
  private final List<String> sent = new ArrayList<>();
  private final long[] clock = {1_000L};
  private final MenuSession session = new MenuSession(new MenuSession.Sender() {
    @Override
    public void click(int screenId, int slot, ScreenClickKind kind) {
      sent.add("click " + screenId + " " + slot + " " + kind);
    }

    @Override
    public void input(int screenId, int slot, String text) {
      sent.add("input " + screenId + " " + slot + " " + text);
    }

    @Override
    public void closed(int screenId) {
      sent.add("closed " + screenId);
    }
  });

  @BeforeEach
  void setUp() {
    English.install();
    Motion.clock(() -> clock[0]);
  }

  @AfterEach
  void tearDown() {
    Motion.clock(null);
  }

  private static MenuModel menu(int id, String name) {
    return MenuModel.parse(id, MenuTestSupport.menu(name));
  }

  @Test
  void anOpenWaitsForItsScreenAndBecomesTheNextLevel() {
    session.accept(menu(1, "settings-root"));
    Request open = session.open(0, "cfg-cat-entities", "open");

    assertEquals(Request.State.PENDING, open.state());
    assertEquals(List.of("click 1 1 LEFT"), sent);
    session.accept(menu(2, "settings-index"));

    assertEquals(Request.State.OK, open.state());
    assertEquals(2, session.levels());
    assertEquals(1, session.depth());
    assertEquals("cfg-cat-entities", session.keyOf(1));
  }

  @Test
  void aClickOnAnAncestorLevelFirstReturnsThereThenClicks() {
    session.accept(menu(1, "settings-root"));
    session.open(0, "cfg-cat-entities", "open");
    session.accept(menu(2, "settings-index"));
    session.open(1, "cfg-index-feature.dynamic-view-distance", "open");
    session.accept(menu(3, "settings-fields"));
    sent.clear();

    Request toggle = session.click(1, "cfg-index-feature.mob-stacking", "toggle");

    assertEquals(1, sent.size(), "first the root crumb");
    assertTrue(sent.get(0).startsWith("click 3 "));
    session.accept(menu(4, "settings-root"));
    assertEquals("click 4 1 LEFT", sent.get(1), "then the category that opened level 1");
    session.accept(menu(5, "settings-index"));
    assertEquals(3, sent.size());
    assertTrue(sent.get(2).startsWith("click 5 3 "), "then the toggle on the fresh screen");
    session.accept(menu(6, "settings-index"));
    assertEquals(Request.State.OK, toggle.state());
    assertEquals(3, session.levels(), "the deeper level stays cached for the inspector");
  }

  @Test
  void monitorMenusClimbByTheirBackTile() {
    session.accept(menu(1, "monitor-groups"));
    session.open(0, "group-CPU", "edit-group");
    session.accept(menu(2, "monitor-group"));
    sent.clear();

    session.input(0, "creategroup", "Lag");

    assertEquals(1, sent.size());
    assertTrue(sent.get(0).startsWith("click 2 "), "the back tile");
    session.accept(menu(3, "monitor-groups"));
    assertEquals("input 3 3 Lag", sent.get(1));
  }

  @Test
  void anUnansweredActTimesOutAndActsFailWhileClosed() {
    session.accept(menu(1, "language"));
    Request pick = session.click(0, "locale-en_US", "pick-locale");
    clock[0] += 9_000L;
    session.tick(clock[0]);

    assertEquals(Request.State.ERROR, pick.state());
    assertFalse(session.busy());
    session.detach();
    assertEquals(Request.State.ERROR, session.click(0, "locale-en_US", "pick-locale").state());
  }

  @Test
  void closingTellsTheServerOnce() {
    session.accept(menu(7, "language"));
    session.close();
    session.close();

    assertEquals(List.of("closed 7"), sent);
    assertEquals(0, session.levels());
  }
}
