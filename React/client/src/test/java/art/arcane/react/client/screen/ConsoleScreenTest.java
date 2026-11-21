package art.arcane.react.client.screen;

import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.testing.NullDraw;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.testing.English;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleScreenTest {
  private final List<String> events = new ArrayList<>();
  private final List<String> rendered = new ArrayList<>();
  private final ClientSession session = new ClientSession();
  private final NullDraw draw = new NullDraw(640, 360);

  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restoreLook() {
    Tokens.look(ClientLook.DEFAULT);
  }

  @Test
  void rolesGateTheTabs() {
    ConsoleScreen screen = screen();
    accept(ClientRole.VIEWER);
    screen.render(draw, 0, 0, 0L);
    assertEquals(List.of("a", "b"), ids(screen));
    accept(ClientRole.ADMIN);
    screen.render(draw, 0, 0, 0L);
    assertEquals(List.of("a", "b", "admin"), ids(screen));
    assertEquals("a", screen.selected().id());
    assertEquals(List.of("a:opened"), events);
  }

  @Test
  void anotherTabCanOpenATabWithAnArgument() {
    ConsoleScreen screen = screen();
    accept(ClientRole.VIEWER);
    screen.render(draw, 0, 0, 0L);
    screen.open("b", "mod-create");
    assertEquals("b", screen.selected().id());
    assertEquals(List.of("a:opened", "a:closed", "b:opened", "b:focus mod-create"), events);
  }

  @Test
  void tabsSelectByClickAndByControlTabInEveryStyle() {
    for (Style style : Style.values()) {
      Tokens.look(new ClientLook(Theme.MONO, style));
      ConsoleScreen screen = screen();
      accept(ClientRole.ADMIN);
      screen.render(draw, 0, 0, 0L);
      ConsoleTab first = screen.selected();
      screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.TAB, 0, UiKeys.MOD_CONTROL));
      assertEquals("b", screen.selected().id());
      screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.TAB, 0, UiKeys.MOD_CONTROL | UiKeys.MOD_SHIFT));
      assertSame(first, screen.selected());
      assertTrue(((Probe) screen.selected()).lastBounds[2] > 0, style + " gave the content no width");
      Probe admin = (Probe) screen.visibleTabs().get(2);
      boolean clicked = false;
      for (int y = 0; y < 360 && !clicked; y += 2) {
        for (int x = 0; x < 640 && !clicked; x += 2) {
          screen.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, UiKeys.MOUSE_LEFT, 0));
          clicked = screen.selected() == admin;
        }
      }
      assertTrue(clicked, style + " tab could not be clicked");
    }
  }

  @Test
  void offlineAndOfferedSessionsDrawNoTab() {
    ConsoleScreen screen = screen();
    screen.render(draw, 0, 0, 0L);
    session.offered();
    screen.render(draw, 0, 0, 0L);
    assertTrue(rendered.isEmpty());
    accept(ClientRole.VIEWER);
    screen.render(draw, 0, 0, 0L);
    assertEquals(List.of("a"), rendered);
  }

  @Test
  void tabRowTightensThenShrinksThenLabelsOnlyTheSelectedTab() {
    List<String> titles = List.of("Overview", "Timings", "Memory");
    int body = 3 * (ConsoleScreen.GLYPH + 4) + 21 * 5;
    assertEquals(new ConsoleScreen.RowFit(UiFont.BODY, Tokens.GRID, false),
        ConsoleScreen.fitRow(draw, titles, body + 6 * Tokens.GRID, 0));
    assertEquals(new ConsoleScreen.RowFit(UiFont.BODY, ConsoleScreen.TIGHT_PAD, false),
        ConsoleScreen.fitRow(draw, titles, body + 6 * ConsoleScreen.TIGHT_PAD, 0));
    assertEquals(new ConsoleScreen.RowFit(UiFont.CAPTION, Tokens.GRID, false),
        ConsoleScreen.fitRow(draw, titles, body - 21 + 6 * Tokens.GRID, 0));
    assertEquals(new ConsoleScreen.RowFit(UiFont.CAPTION, ConsoleScreen.TIGHT_PAD, false),
        ConsoleScreen.fitRow(draw, titles, body - 21 + 6 * ConsoleScreen.TIGHT_PAD, 0));
    assertEquals(new ConsoleScreen.RowFit(UiFont.BODY, ConsoleScreen.TIGHT_PAD, true),
        ConsoleScreen.fitRow(draw, titles, 3 * (ConsoleScreen.GLYPH + 4) + 4 + 8 * 5, 0));
    assertEquals(new ConsoleScreen.RowFit(UiFont.CAPTION, ConsoleScreen.TIGHT_PAD, true),
        ConsoleScreen.fitRow(draw, titles, 3 * (ConsoleScreen.GLYPH + 4) + 4 + 8 * 4, 0));
  }

  private ConsoleScreen screen() {
    List<Supplier<ConsoleTab>> tabs = List.of(() -> new Probe("a", ClientRole.VIEWER),
        () -> new Probe("b", ClientRole.VIEWER), () -> new Probe("admin", ClientRole.ADMIN));
    ConsoleScreen screen = new ConsoleScreen(session, tabs);
    screen.init(640, 360);
    return screen;
  }

  private void accept(ClientRole role) {
    session.accept(new ServerFrame.Accept(1, role.mask(), "Lobby", "paper", "Plugin", "2.2.5", role));
  }

  private static List<String> ids(ConsoleScreen screen) {
    List<String> ids = new ArrayList<>();
    for (ConsoleTab tab : screen.visibleTabs()) {
      ids.add(tab.id());
    }
    return ids;
  }

  private final class Probe implements ConsoleTab {
    private final String id;
    private final ClientRole role;
    private int[] lastBounds = new int[4];

    private Probe(String id, ClientRole role) {
      this.id = id;
      this.role = role;
    }

    @Override
    public String id() {
      return id;
    }

    @Override
    public String titleKey() {
      return "react.client.tab.overview";
    }

    @Override
    public Glyph glyph() {
      return Glyph.TPS;
    }

    @Override
    public ClientRole minRole() {
      return role;
    }

    @Override
    public void opened() {
      events.add(id + ":opened");
    }

    @Override
    public void closed() {
      events.add(id + ":closed");
    }

    @Override
    public void focus(String argument) {
      events.add(id + ":focus " + argument);
    }

    @Override
    public void bounds(int x, int y, int w, int h) {
      lastBounds = new int[] {x, y, w, h};
    }

    @Override
    public void render(UiDraw draw, RenderContext context) {
      rendered.add(id);
    }
  }
}
