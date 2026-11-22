package art.arcane.react.client.screen;

import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.testing.NullDraw;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Columns;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleScreenTest {
  private static final AtomicInteger RUN = new AtomicInteger();
  private final List<String> events = new ArrayList<>();
  private final ClientSession session = new ClientSession();
  private final NullDraw draw = new NullDraw(640, 360);
  private final String prefix = "p" + RUN.incrementAndGet() + "-";
  private final Router router = new Router();

  @BeforeEach
  void english() {
    English.install();
  }

  @AfterEach
  void restoreLook() {
    LookReset.reset();
  }

  @Test
  void noPlaceShowsBeforeTheSessionIsReady() {
    ConsoleScreen screen = screen(Route.of(prefix + "a"));
    screen.render(draw, 0, 0, 0L);
    assertNull(screen.current());
    accept(ClientRole.VIEWER);
    screen.render(draw, 0, 0, 0L);
    assertEquals(prefix + "a", screen.current().id());
    assertEquals(List.of(prefix + "a:opened", prefix + "a:navigate " + prefix + "a"), events);
  }

  @Test
  void rolesLockPlaces() {
    ConsoleScreen screen = screen(Route.of(prefix + "admin"));
    accept(ClientRole.VIEWER);
    screen.render(draw, 0, 0, 0L);
    assertEquals(prefix + "a", screen.current().id());
    screen.character('3', 0);
    assertEquals(prefix + "a", screen.current().id());
    accept(ClientRole.ADMIN);
    screen.render(draw, 0, 0, 0L);
    screen.character('3', 0);
    assertEquals(prefix + "admin", screen.current().id());
  }

  @Test
  void digitsSwitchPlacesAndCloseTheLastOne() {
    ConsoleScreen screen = ready(Route.of(prefix + "a"));
    events.clear();
    screen.character('2', 0);
    assertEquals(prefix + "b", screen.current().id());
    assertEquals(List.of(prefix + "a:closed", prefix + "b:opened", prefix + "b:navigate " + prefix + "b"), events);
  }

  @Test
  void theContentGridIsTheSameForEveryPlaceAndSkin() {
    ConsoleScreen screen = ready(Route.of(prefix + "a"));
    List<int[]> grids = new ArrayList<>();
    for (Style style : Style.values()) {
      Tokens.style(style);
      for (int index = 0; index < 3; index++) {
        screen.go(Route.of(prefix + (index == 2 ? "admin" : index == 0 ? "a" : "b")));
        screen.render(draw, 0, 0, 0L);
        grids.add(((Probe) screen.current()).grid);
      }
    }
    for (int[] grid : grids) {
      assertArrayEquals(grids.get(0), grid);
    }
    assertEquals(640 - 2 * Tokens.FRAME_INSET - 2 * Tokens.PAD, grids.get(0)[2]);
  }

  @Test
  void escapeAsksThePlaceThenDropsASegment() {
    ConsoleScreen screen = ready(Route.of(prefix + "a", "x", "y"));
    Probe place = (Probe) screen.current();
    place.backs = 1;
    escape(screen);
    assertEquals(Route.of(prefix + "a", "x", "y"), screen.route());
    escape(screen);
    assertEquals(Route.of(prefix + "a", "x"), screen.route());
    escape(screen);
    assertEquals(Route.of(prefix + "a"), screen.route());
  }

  @Test
  void goSwitchesPlaceByTheRoutesFirstSegment() {
    ConsoleScreen screen = ready(Route.of(prefix + "a"));
    screen.go(Route.parse(prefix + "b/owner?window=1h"));
    assertEquals(prefix + "b", screen.current().id());
    assertEquals("1h", screen.route().param("window"));
  }

  @Test
  void theConsoleHidesTheGameHud() {
    assertTrue(screen(Route.EMPTY).hidesGameHud());
  }

  @Test
  void aClickOnAPlaceNameEntersIt() {
    ConsoleScreen screen = ready(Route.of(prefix + "a"));
    int y = (360 - Math.min(360 - 2 * Tokens.FRAME_INSET, Tokens.FRAME_MAX_H)) / 2 + Tokens.TOPBAR / 2;
    for (int x = 0; x < 640; x += 4) {
      screen.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, UiKeys.MOUSE_LEFT, 0));
      if (screen.current().id().equals(prefix + "b")) {
        return;
      }
    }
    throw new AssertionError("no place name led to b");
  }

  @Test
  void aLetterOpensThePaletteWithItTyped() {
    ConsoleScreen screen = ready(Route.of(prefix + "a"));
    screen.character('l', 0);
    assertTrue(screen.palette().isOpen());
    assertEquals("l", screen.palette().query());
    screen.character('o', 0);
    assertEquals("lo", screen.palette().query());
    assertEquals(prefix + "a", screen.current().id());
  }

  @Test
  void slashAndControlKOpenAnEmptyPalette() {
    ConsoleScreen screen = ready(Route.of(prefix + "a"));
    screen.character('/', 0);
    assertTrue(screen.palette().isOpen());
    assertEquals("", screen.palette().query());
    escape(screen);
    assertFalse(screen.palette().isOpen());
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, 75, 0, UiKeys.MOD_CONTROL));
    assertTrue(screen.palette().isOpen());
  }

  @Test
  void escapeClosesThePaletteBeforeTheRouteMoves() {
    ConsoleScreen screen = ready(Route.of(prefix + "a", "x"));
    screen.palette("q");
    escape(screen);
    assertFalse(screen.palette().isOpen());
    assertEquals(Route.of(prefix + "a", "x"), screen.route());
    escape(screen);
    assertEquals(Route.of(prefix + "a"), screen.route());
  }

  @Test
  void parametersGoBeforeSegments() {
    ConsoleScreen screen = ready(Route.parse(prefix + "a/x?window=1h"));
    escape(screen);
    assertEquals(Route.of(prefix + "a"), screen.route());
    screen.go(Route.parse(prefix + "a?window=1h"));
    escape(screen);
    assertEquals(Route.of(prefix + "a"), screen.route());
  }

  @Test
  void thePaletteListsOnlyPlacesTheRoleMayEnter() {
    ConsoleScreen screen = screen(Route.of(prefix + "a"));
    accept(ClientRole.VIEWER);
    screen.render(draw, 0, 0, 0L);
    screen.palette("");
    List<String> ids = new ArrayList<>();
    for (PaletteEntry entry : screen.palette().shown()) {
      ids.add(entry.id());
    }
    assertEquals(List.of(prefix + "a", prefix + "b"), ids);
  }

  @Test
  void aPlacePaletteEntryGoesThere() {
    ConsoleScreen screen = ready(Route.of(prefix + "a"));
    screen.palette("");
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.DOWN, 0, 0));
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0));
    assertEquals(prefix + "b", screen.current().id());
    assertFalse(screen.palette().isOpen());
  }

  @Test
  void eachPlaceRemembersItsRoute() {
    ConsoleScreen screen = ready(Route.of(prefix + "a", "x", "y"));
    screen.character('2', 0);
    screen.go(Route.of(prefix + "b", "owner"));
    screen.character('1', 0);
    assertEquals(Route.of(prefix + "a", "x", "y"), screen.route());
    screen.character('2', 0);
    assertEquals(Route.of(prefix + "b", "owner"), screen.route());
  }

  @Test
  void theConsoleReopensOnTheRouteItClosedOn() {
    ConsoleScreen screen = ready(Route.of(prefix + "b", "owner"));
    screen.closed();
    assertEquals(Route.of(prefix + "b", "owner"), router.last());
    ConsoleScreen again = ready(router.last());
    assertEquals(Route.of(prefix + "b", "owner"), again.route());
    again.closed();
  }

  @Test
  void openGoesInTheConsoleOnDisplay() {
    ConsoleScreen screen = ready(Route.of(prefix + "a"));
    assertSame(screen, ConsoleScreen.displayed());
    ConsoleScreen.open(Route.of(prefix + "b", "x"));
    assertEquals(Route.of(prefix + "b", "x"), screen.route());
    screen.closed();
    assertNull(ConsoleScreen.displayed());
  }

  @Test
  void theFrameKeepsItsSizeInEveryPlace() {
    ConsoleScreen screen = ready(Route.of(prefix + "a"));
    int[] first = ((Probe) screen.current()).grid;
    screen.character('2', 0);
    screen.render(draw, 0, 0, 0L);
    assertArrayEquals(first, ((Probe) screen.current()).grid);
    screen.palette("x");
    screen.render(draw, 0, 0, 0L);
    assertArrayEquals(first, ((Probe) screen.current()).grid);
  }

  @Test
  void escapeClosesWhenThePlaceKeepsItsRoute() {
    ConsoleScreen screen = ready(Route.of(prefix + "a", "x"));
    Probe place = (Probe) screen.current();
    place.floor = Route.of(prefix + "a", "x");
    events.clear();
    escape(screen);
    assertEquals(Route.of(prefix + "a", "x"), screen.route());
    assertEquals(List.of(prefix + "a:navigate " + prefix + "a"), events);
  }

  private void escape(ConsoleScreen screen) {
    screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ESCAPE, 0, 0));
  }

  private ConsoleScreen ready(Route route) {
    ConsoleScreen screen = screen(route);
    accept(ClientRole.ADMIN);
    screen.render(draw, 0, 0, 0L);
    return screen;
  }

  private ConsoleScreen screen(Route route) {
    List<Supplier<Place>> places = List.of(() -> new Probe(prefix + "a", ClientRole.VIEWER),
        () -> new Probe(prefix + "b", ClientRole.VIEWER), () -> new Probe(prefix + "admin", ClientRole.ADMIN));
    ConsoleScreen screen = new ConsoleScreen(session, null, places, route, router);
    screen.init(640, 360);
    return screen;
  }

  private void accept(ClientRole role) {
    session.accept(new ServerFrame.Accept(1, role.mask(), "Lobby", "paper", "Plugin", "2.2.5", role));
  }

  private final class Probe implements Place {
    private final String id;
    private final ClientRole role;
    private Route route;
    private int[] grid = new int[0];
    private int backs;
    private Route floor;

    private Probe(String id, ClientRole role) {
      this.id = id;
      this.role = role;
      this.route = Route.of(id);
    }

    @Override
    public String id() {
      return id;
    }

    @Override
    public String titleKey() {
      return "react.client.place.health";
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
    public void attach(PlaceHost host) {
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
    public void dispose() {
    }

    @Override
    public void navigate(Route next) {
      route = floor != null && next.depth() < floor.depth() ? floor : next;
      events.add(id + ":navigate " + next.format());
    }

    @Override
    public Route route() {
      return route;
    }

    @Override
    public List<Crumb> crumbs() {
      return List.of();
    }

    @Override
    public void layout(Columns columns, int toolsX, int toolsY, int toolsW, int toolsH) {
      grid = new int[] {columns.x(), columns.y(), columns.w(), columns.h()};
    }

    @Override
    public void render(UiDraw draw, RenderContext context) {
    }

    @Override
    public boolean back() {
      if (backs > 0) {
        backs--;
        return true;
      }
      return false;
    }

    @Override
    public boolean mouse(UiMouseEvent event) {
      return false;
    }

    @Override
    public boolean scroll(double mouseX, double mouseY, double amount) {
      return false;
    }

    @Override
    public boolean key(UiKeyEvent event) {
      return false;
    }

    @Override
    public boolean character(int codePoint, int modifiers) {
      return false;
    }

    @Override
    public void index(PaletteSink sink) {
    }

    @Override
    public String qa(String command, String[] args) {
      return null;
    }
  }
}
