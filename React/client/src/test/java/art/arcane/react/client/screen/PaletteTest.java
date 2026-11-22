package art.arcane.react.client.screen;

import art.arcane.react.client.testing.English;
import art.arcane.react.client.testing.NullDraw;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaletteTest {
  private final List<String> ran = new ArrayList<>();
  private final PaletteIndex index = new PaletteIndex();
  private final Router router = new Router();
  private String openPlace = "controls";
  private Palette palette;

  @BeforeEach
  void setUp() {
    English.install();
    palette = new Palette(index, router, this::fill, () -> openPlace);
    palette.bounds(100, 60, 300, 20 + 9 * 16);
  }

  private void fill() {
    index.clear();
    PaletteSink shell = index.sink(null);
    shell.add(entry(PaletteEntry.Kind.PLACE, "health", "Health"));
    shell.add(entry(PaletteEntry.Kind.PLACE, "load", "Load"));
    PaletteSink controls = index.sink("controls");
    controls.add(entry(PaletteEntry.Kind.FEATURE, "hopper-chain", "Hopper Chain Coalescing"));
    controls.add(entry(PaletteEntry.Kind.TWEAK, "hopper-cooldown", "Hopper Cooldown"));
    controls.add(entry(PaletteEntry.Kind.CONFIG, "max-chain", "Hoppers, max chain"));
    controls.add(entry(PaletteEntry.Kind.FEATURE, "shop", "Workshop Throttle"));
    PaletteSink health = index.sink("health");
    health.add(entry(PaletteEntry.Kind.METRIC, "hopper-time", "Hopper event time"));
    health.add(entry(PaletteEntry.Kind.METRIC, "tick-time", "Tick time"));
    PaletteSink maps = index.sink("maps");
    maps.add(entry(PaletteEntry.Kind.MAP, "event-span", "Event Span Hop"));
  }

  private PaletteEntry entry(PaletteEntry.Kind kind, String id, String name) {
    return new PaletteEntry(kind, id, name, () -> kind.name(), () -> ran.add("enter " + id), () -> ran.add("right " + id));
  }

  private List<String> names() {
    List<String> names = new ArrayList<>();
    for (PaletteEntry entry : palette.shown()) {
      names.add(entry.name());
    }
    return names;
  }

  @Test
  void scoreTiersArePrefixThenWordThenSubsequence() {
    assertEquals(0, PaletteIndex.score("hopper cooldown", "hop"));
    assertEquals(1, PaletteIndex.score("event span hop", "hop"));
    assertEquals(2, PaletteIndex.score("workshop throttle", "hop"));
    assertEquals(2, PaletteIndex.score("hopper cooldown", "hcd"));
    assertEquals(-1, PaletteIndex.score("tick time", "hop"));
  }

  @Test
  void rankingPutsPrefixesFirstAndTheOpenPlaceFirstWithinATier() {
    palette.open("hop", null, null);
    assertEquals(List.of("Hopper Chain Coalescing", "Hopper Cooldown", "Hoppers, max chain", "Hopper event time",
        "Event Span Hop", "Workshop Throttle"), names());
    palette.close();
    openPlace = "health";
    palette.open("hop", null, null);
    assertEquals("Hopper event time", names().get(0));
  }

  @Test
  void aKindFilterNarrowsTheRows() {
    palette.open("", PaletteEntry.Kind.METRIC, null);
    assertEquals(List.of("Hopper event time", "Tick time"), names());
    palette.close();
    palette.open("t", PaletteEntry.Kind.METRIC, null);
    assertEquals(List.of("Tick time", "Hopper event time"), names());
  }

  @Test
  void anEmptyQueryListsRecentsThenPlaces() {
    palette.open("", null, null);
    assertEquals(List.of("Health", "Load"), names());
    palette.close();
    for (String id : List.of("a", "b", "c", "d", "e", "f", "g", "h")) {
      router.used("FEATURE:" + id);
    }
    router.used("TWEAK:hopper-cooldown");
    router.used("METRIC:tick-time");
    assertEquals(Router.RECENTS, router.recents().size());
    palette.open("", null, null);
    assertEquals(List.of("Tick time", "Hopper Cooldown"), names());
  }

  @Test
  void enterRunsTheRowAndRemembersIt() {
    palette.open("tick", null, null);
    key(UiKeys.ENTER);
    assertEquals(List.of("enter tick-time"), ran);
    assertFalse(palette.isOpen());
    assertEquals("METRIC:tick-time", router.recents().get(0));
  }

  @Test
  void aPickCallbackReplacesEnter() {
    List<PaletteEntry> picked = new ArrayList<>();
    palette.open("", PaletteEntry.Kind.METRIC, picked::add);
    key(UiKeys.DOWN);
    key(UiKeys.ENTER);
    assertEquals("tick-time", picked.get(0).id());
    assertTrue(ran.isEmpty());
  }

  @Test
  void rightTakesTheSecondActionAtTheEndOfTheQuery() {
    palette.open("hopper c", null, null);
    key(UiKeys.RIGHT);
    assertEquals(List.of("right hopper-chain"), ran);
  }

  @Test
  void spaceTogglesAFeatureReachedByArrowsAndStaysOpen() {
    palette.open("hopper", null, null);
    palette.character(' ', 0);
    assertEquals("hopper ", palette.query());
    key(UiKeys.BACKSPACE);
    key(UiKeys.DOWN);
    key(UiKeys.UP);
    key(UiKeys.SPACE);
    palette.character(' ', 0);
    assertEquals(List.of("enter hopper-chain"), ran);
    assertTrue(palette.isOpen());
    assertEquals("hopper", palette.query());
  }

  @Test
  void typingReranksAndNoMatchLeavesNoRows() {
    palette.open("", null, null);
    palette.character('z', 0);
    palette.character('q', 0);
    assertTrue(palette.shown().isEmpty());
    assertNull(palette.selected());
    palette.render(new NullDraw(640, 360), new RenderContext().set(0, 0, 0L));
  }

  @Test
  void escapeAndBackspaceOnAnEmptyQueryClose() {
    palette.open("h", null, null);
    key(UiKeys.ESCAPE);
    assertFalse(palette.isOpen());
    palette.open("h", null, null);
    key(UiKeys.BACKSPACE);
    assertTrue(palette.isOpen());
    key(UiKeys.BACKSPACE);
    assertFalse(palette.isOpen());
  }

  @Test
  void aClickOnARowCommitsAndAClickOutsideCloses() {
    palette.open("tick", null, null);
    palette.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, 150, 60 + 20 + 4, UiKeys.MOUSE_LEFT, 0));
    assertEquals(List.of("enter tick-time"), ran);
    palette.open("tick", null, null);
    palette.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, 10, 10, UiKeys.MOUSE_LEFT, 0));
    assertFalse(palette.isOpen());
    assertEquals(1, ran.size());
  }

  @Test
  void theWindowFollowsTheSelectionPastNineRows() {
    index.clear();
    palette = new Palette(index, router, () -> {
      index.clear();
      PaletteSink sink = index.sink("x");
      for (int at = 0; at < 20; at++) {
        sink.add(entry(PaletteEntry.Kind.MAP, "m" + at, "Map " + at));
      }
    }, () -> "x");
    palette.bounds(0, 0, 300, 20 + 9 * 16);
    palette.open("map", null, null);
    assertEquals(20, palette.shown().size());
    for (int at = 0; at < 12; at++) {
      key(UiKeys.DOWN);
    }
    assertEquals("m12", palette.selected().id());
  }

  private void key(int key) {
    palette.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, key, 0, 0));
  }
}
