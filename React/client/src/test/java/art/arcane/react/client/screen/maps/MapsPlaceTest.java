package art.arcane.react.client.screen.maps;

import art.arcane.react.client.maps.MapClient;
import art.arcane.react.client.maps.MapPick;
import art.arcane.react.client.maps.MapPin;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.screen.MapPickRequest;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.testing.NullDraw;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiSurfaces;
import art.arcane.react.client.ui.kit.Columns;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapsPlaceTest {
  static final String LISTING = "["
      + "{\"id\":\"tick-time\",\"name\":\"Tick Time\",\"category\":\"Tick & Stability\",\"gridW\":1,\"gridH\":1,"
      + "\"maxGridW\":1,\"maxGridH\":1},"
      + "{\"id\":\"tick-p95\",\"name\":\"Tick Time p95\",\"category\":\"Tick & Stability\",\"gridW\":1,\"gridH\":1,"
      + "\"maxGridW\":1,\"maxGridH\":1},"
      + "{\"id\":\"entity-heat\",\"name\":\"Entity Pressure Heatmap\",\"category\":\"Chunks & World\",\"gridW\":2,"
      + "\"gridH\":2,\"maxGridW\":8,\"maxGridH\":8},"
      + "{\"id\":\"heap\",\"name\":\"Heap Used\",\"category\":\"Memory & GC\",\"gridW\":1,\"gridH\":1,"
      + "\"maxGridW\":1,\"maxGridH\":1}]";

  private final List<ClientFrame> sent = new ArrayList<>();
  private final NullDraw draw = new NullDraw(640, 360);
  private MapClient client;
  private MapsPlace place;

  @BeforeEach
  void setUp() {
    English.install();
    Motion.clock(() -> 1_000_000L);
    client = new MapClient(sent::add, () -> UiSurfaces.ARRAY);
    client.session(true);
    place = new MapsPlace(client, () -> UiSurfaces.ARRAY);
    Columns columns = new Columns();
    columns.bounds(20, 60, 600, 260, 616);
    place.layout(columns, 320, 40, 300, 16);
    place.opened();
  }

  @AfterEach
  void tearDown() {
    MapPin.handler(null);
    MapPickRequest.take();
    Motion.clock(System::currentTimeMillis);
  }

  private void listing() {
    place.render(draw, new RenderContext().set(-1, -1, 1_000_000L));
    client.accept(new ServerFrame.MapListing(LISTING.getBytes(StandardCharsets.UTF_8)));
    place.render(draw, new RenderContext().set(-1, -1, 1_000_000L));
  }

  @Test
  void opensAtTheLargestWholeZoomThatFitsAndStepsFromThere() {
    assertEquals(2, MapLarge.zoomFactor(256, 256, 504, 256, 2.0, 0));
    assertEquals(4, MapLarge.zoomFactor(128, 128, 504, 256, 2.0, 0));
    assertEquals(3, MapLarge.zoomFactor(128, 128, 504, 256, 2.0, -1));
    assertEquals(1, MapLarge.zoomFactor(128, 128, 504, 256, 2.0, -3));
    assertEquals(-2, MapLarge.zoomFactor(128, 128, 504, 256, 2.0, -4), "below 1x divides");
    assertEquals(6, MapLarge.zoomFactor(256, 256, 504, 256, 3.0, 3));
    assertEquals(-6, MapLarge.zoomFactor(1024, 1024, 200, 200, 1.0, 0));
    assertEquals(-2 - MapLarge.MAX_ZOOM_STEPS, MapLarge.zoomFactor(1024, 1024, 200, 200, 1.0, -99));
    assertEquals("x3", MapLarge.zoomText(3));
    assertEquals("x1/2", MapLarge.zoomText(-2));
  }

  @Test
  void columnsFitTheWidthAndEvenOutTheLastRow() {
    assertEquals(6, MapGallery.fit(6 * MapGallery.PITCH_X - MapGallery.GAP));
    assertEquals(5, MapGallery.fit(6 * MapGallery.PITCH_X - MapGallery.GAP - 1));
    assertEquals(5, MapGallery.even(13, 6), "6,6,1 becomes 5,5,3");
    assertEquals(6, MapGallery.even(12, 6));
    assertEquals(4, MapGallery.even(4, 6), "one short row keeps its count");
    assertEquals(4, MapGallery.even(7, 6), "4 and 3, not 6 and 1");
    assertEquals(1, MapGallery.even(0, 1));
  }

  @Test
  void wallStepsStayWithinTheRendererAndTheTileCap() {
    assertArrayEquals(new int[] {3, 3}, MapLarge.stepWall(2, 2, 8, 8, 1));
    assertArrayEquals(new int[] {5, 5}, MapLarge.stepWall(5, 5, 8, 8, 1), "6 x 6 passes 32 tiles");
    assertArrayEquals(new int[] {1, 1}, MapLarge.stepWall(1, 1, 8, 8, -1));
    assertArrayEquals(new int[] {2, 1}, MapLarge.stepWall(1, 1, 2, 1, 1));
  }

  @Test
  void categorySlugsAreStable() {
    assertEquals("tick-stability", MapsPlace.slug("Tick & Stability"));
    assertEquals("memory-gc", MapsPlace.slug("Memory & GC"));
    assertEquals("players-network", MapsPlace.slug(" Players  & Network "));
  }

  @Test
  void routesSelectCategoryAndOpenLarge() {
    listing();
    place.navigate(Route.parse("maps/tick-stability"));
    place.render(draw, new RenderContext().set(-1, -1, 1_000_000L));
    assertEquals("maps/tick-stability", place.route().format());
    assertEquals(List.of("Tick & Stability"), labels());
    assertTrue(place.summary().contains("cells=2"), place.summary());

    place.navigate(Route.parse("maps?renderer=entity-heat"));
    assertEquals("maps/chunks-world/entity-heat", place.route().format());
    assertEquals(List.of("Chunks & World", "Entity Pressure Heatmap"), labels());
    assertTrue(place.summary().startsWith("large entity-heat"), place.summary());
    assertEquals(1, client.openCount());

    place.navigate(Route.parse("maps/chunks-world"));
    assertEquals(0, client.openCount(), "leaving the large view closes its map");
  }

  @Test
  void aRendererAskedForBeforeTheListingOpensWhenItArrives() {
    place.navigate(Route.parse("maps?renderer=heap"));
    listing();
    assertEquals("maps/memory-gc/heap", place.route().format());
  }

  @Test
  void pickModeHandsBackTheRendererAndWall() {
    listing();
    AtomicReference<MapPick> picked = new AtomicReference<>();
    AtomicInteger cancelled = new AtomicInteger();
    park(new MapPickRequest("entity-heat", 3, 3, picked::set, cancelled::incrementAndGet));
    place.navigate(Route.parse("maps?pick=1"));
    place.render(draw, new RenderContext().set(-1, -1, 1_000_000L));
    assertEquals("PICK", labels().get(0));
    assertEquals("maps/chunks-world?pick=1", place.route().format(), "opens on the current renderer's category");
    assertTrue(place.summary().contains("pick current=entity-heat"), place.summary());

    place.navigate(Route.parse("maps/chunks-world/entity-heat?pick=1"));
    assertTrue(place.summary().contains("wall=3x3"), "the current renderer opens at the widget's wall");
    assertTrue(place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.ENTER, 0, 0)));
    assertEquals(new MapPick("entity-heat", 3, 3), picked.get());
    assertEquals(0, cancelled.get());
    assertFalse(place.back(), "pick mode ended");
  }

  @Test
  void escapeLeavesPickModeUnchanged() {
    listing();
    AtomicReference<MapPick> picked = new AtomicReference<>();
    AtomicInteger cancelled = new AtomicInteger();
    park(new MapPickRequest("", 1, 1, picked::set, cancelled::incrementAndGet));
    place.navigate(Route.parse("maps?pick=1"));
    place.navigate(Route.parse("maps/tick-stability/tick-time?pick=1"));
    assertTrue(place.back(), "large view steps back to the gallery first");
    place.navigate(Route.parse("maps/tick-stability?pick=1"));
    assertTrue(place.back());
    assertEquals(1, cancelled.get());
    assertNull(picked.get());
  }

  @Test
  void pinWaitsForTheHudAndHandsOverTheOpenWall() {
    listing();
    place.navigate(Route.parse("maps/chunks-world/entity-heat"));
    assertFalse(place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, MapsPlace.KEY_P, 0, UiKeys.MOD_CONTROL)));
    AtomicReference<MapPick> pinned = new AtomicReference<>();
    MapPin.handler(pinned::set);
    assertTrue(place.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, MapsPlace.KEY_P, 0, UiKeys.MOD_CONTROL)));
    assertEquals(new MapPick("entity-heat", 2, 2), pinned.get());
  }

  @Test
  void qaBridgeDrivesTheLargeView() {
    listing();
    assertTrue(place.qa("maps", new String[] {"open", "entity-heat"}).startsWith("ok"));
    assertTrue(place.qa("maps", new String[] {"wall", "+1"}).contains("wall=3x3"));
    assertTrue(place.qa("maps", new String[] {"create"}).startsWith("ok"));
    assertTrue(sent.stream().anyMatch((ClientFrame frame) -> frame instanceof ClientFrame.MapCreate));
    assertTrue(place.qa("maps", new String[] {"category", "*"}).contains("category=*"));
    assertTrue(place.qa("maps", new String[] {"open", "nope"}).startsWith("FAIL"));
  }

  private List<String> labels() {
    List<String> out = new ArrayList<>();
    place.crumbs().forEach((art.arcane.react.client.screen.Crumb crumb) -> out.add(crumb.label()));
    return out;
  }

  /** Parks a request the way {@code ConsoleScreen.pickMap} does, without opening a screen. */
  private static void park(MapPickRequest request) {
    try {
      java.lang.reflect.Method method = MapPickRequest.class.getDeclaredMethod("pending", MapPickRequest.class);
      method.setAccessible(true);
      method.invoke(null, request);
    } catch (ReflectiveOperationException exception) {
      throw new AssertionError(exception);
    }
  }
}
