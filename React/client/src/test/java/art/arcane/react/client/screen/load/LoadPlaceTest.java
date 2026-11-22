package art.arcane.react.client.screen.load;

import art.arcane.react.api.web.dto.OwnerCostDto;
import art.arcane.react.api.web.heatmap.HeatmapDto;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.FixtureServer;
import art.arcane.react.client.data.Json;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.PaletteEntry;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.testing.English;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.SurfaceSlot;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Slip;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoadPlaceTest {
  private static final String CAPTURE = "mhq3k2a1-4f2a9c";

  @BeforeEach
  void english() {
    English.install();
  }

  private final List<LoadFixture> fixtures = new ArrayList<>();

  @AfterEach
  void restoreLook() {
    Tokens.look(ClientLook.DEFAULT);
    for (LoadFixture fixture : fixtures) {
      fixture.close();
    }
    assertEquals(0L, SurfaceSlot.usedBytes());
  }

  private LoadFixture track(LoadFixture fixture) {
    fixtures.add(fixture);
    return fixture;
  }

  @Test
  void ownersRankByCostAndProfileOpensTheCallDimension() throws IOException {
    LoadFixture load = track(new LoadFixture("neoforge", ClientRole.VIEWER)).open("load/owner");
    OwnerDimension owners = (OwnerDimension) load.place.current();
    OwnerCostDto dto = ownerCost("neoforge");
    List<OwnerCostDto.OwnerDto> expected = new ArrayList<>(List.of(dto.owners));
    expected.sort((OwnerCostDto.OwnerDto a, OwnerCostDto.OwnerDto b) -> Double.compare(b.msPerSecond, a.msPerSecond));
    List<String> ids = new ArrayList<>();
    for (OwnerCostDto.OwnerDto owner : expected) {
      ids.add(owner.id);
    }
    assertEquals(ids, owners.rankedIds());
    assertEquals(ids.get(0), owners.selected());
    click(load, button(owners, "Profile"));
    assertEquals(Route.of("load", "call").with("owner", ids.get(0)), load.routes.get(load.routes.size() - 1));
    click(load, button(owners, "Pin"));
    assertEquals(Route.of("health").with("pin", "mod-" + ids.get(0)), load.routes.get(load.routes.size() - 1));
  }

  @Test
  void kindSegmentsRankByOneKind() {
    LoadFixture load = track(new LoadFixture("neoforge", ClientRole.VIEWER)).open("load/owner");
    OwnerDimension owners = (OwnerDimension) load.place.current();
    owners.kind(2);
    load.settle();
    assertEquals("entity", owners.kind());
    assertEquals("minecraft", owners.rankedIds().get(0));
    owners.kind(0);
    assertNull(owners.kind());
    assertEquals("react", owners.rankedIds().get(0));
  }

  @Test
  void idleProbeRanksByTheRecentFigures() {
    OwnerCostDto.OwnerDto quiet = owner("a", 0.0, 3.0);
    OwnerCostDto.OwnerDto busy = owner("b", 5.0, 1.0);
    OwnerCostDto.OwnerDto[] owners = {busy, quiet};
    assertEquals("b", OwnerRanking.rank(owners, null, true, List.of()).get(0).id);
    assertEquals("a", OwnerRanking.rank(owners, null, false, List.of()).get(0).id);
    assertEquals(3.0, OwnerRanking.cost(quiet, null, false));
  }

  @Test
  void rankingHoldsItsOrderOverNoise() {
    OwnerCostDto.OwnerDto first = owner("a", 1.00, 0.0);
    OwnerCostDto.OwnerDto second = owner("b", 1.05, 0.0);
    OwnerCostDto.OwnerDto[] owners = {first, second};
    List<String> shown = List.of("a", "b");
    assertEquals("a", OwnerRanking.rank(owners, null, true, shown).get(0).id);
    second.msPerSecond = 1.50;
    assertEquals("b", OwnerRanking.rank(owners, null, true, shown).get(0).id);
    OwnerCostDto.OwnerDto joining = owner("c", 9.0, 0.0);
    List<OwnerCostDto.OwnerDto> ranked = OwnerRanking.rank(new OwnerCostDto.OwnerDto[] {first, second, joining}, null,
        true, shown);
    assertEquals("c", ranked.get(0).id);
  }

  @Test
  void routeArgumentsSelectTheOwnerAndTheWindow() {
    LoadFixture load = track(new LoadFixture("neoforge", ClientRole.VIEWER))
        .open("load/owner?owner=neoforge&window=5m");
    OwnerDimension owners = (OwnerDimension) load.place.current();
    assertEquals("neoforge", owners.selected());
    assertEquals(LoadWindow.MINUTES_5, load.place.window());
    assertEquals("NeoForge", load.place.crumbs().get(0).label());
    assertEquals(Route.of("load", "owner").with("owner", "neoforge"), load.place.route());
    load.place.character(']', 0);
    assertEquals(LoadWindow.HOUR_1, load.place.window());
    load.place.render(load.draw, load.context);
    assertEquals("1h", load.memory.window());
  }

  @Test
  void windowArgumentsNameAWindowOrAnIncidentStart() {
    long now = 10_000_000L;
    assertEquals(LoadWindow.HOUR_1, LoadWindow.parse("1h", now));
    assertEquals(LoadWindow.MINUTES_5, LoadWindow.parse(Long.toString(now - 60_000L), now));
    assertEquals(LoadWindow.HOUR_1, LoadWindow.parse(Long.toString(now - 20L * 60_000L), now));
    assertEquals(LoadWindow.HOUR_1, LoadWindow.parse(Long.toString(now - 5L * 3_600_000L), now));
    assertNull(LoadWindow.parse("soon", now));
    assertEquals(LoadWindow.MINUTES_5, LoadWindow.HOUR_1.step(-1));
    assertEquals(LoadWindow.HOUR_1, LoadWindow.HOUR_1.step(1));
  }

  @Test
  void worldsListTheirTickSamplersAndSelectByRoute() {
    assertEquals("world-tick-minecraft-the_nether", WorldDimension.worldTickId("minecraft:the_nether"));
    LoadFixture load = track(new LoadFixture("neoforge", ClientRole.VIEWER))
        .open("load/world?world=minecraft:the_end");
    WorldDimension worlds = (WorldDimension) load.place.current();
    assertEquals("minecraft:the_end", worlds.selected());
    assertTrue(worlds.samplers().contains("world-tick-minecraft-overworld"));
    assertTrue(worlds.samplers().contains("hopper"));
    load.server.feed.tick(load.server.now());
    assertTrue(load.server.feed.subscribed().containsAll(List.of("entities", "world-tick-minecraft-the_end")),
        load.server.feed.subscribed().toString());
    load.place.closed();
    load.server.feed.tick(load.server.now() + 1_000L);
    assertFalse(load.server.feed.subscribed().contains("world-tick-minecraft-the_end"));
  }

  @Test
  void heatmapOpensOnTheMostActiveMapAndPansThroughTheServer() {
    LoadFixture load = track(new LoadFixture("neoforge", ClientRole.VIEWER)).open("load/chunk");
    ChunkDimension chunk = (ChunkDimension) load.place.current();
    HeatmapView view = chunk.view();
    assertEquals("/api/v1/heatmaps/player-impact-overlay", view.detailPath());
    assertTrue(view.activeCells() > 0);
    view.zoom(1);
    assertTrue(view.detailPath().contains("radius=16") && view.detailPath().contains("world=minecraft%3Aoverworld"),
        view.detailPath());
    chunk.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, UiKeys.RIGHT, 0, 0));
    assertTrue(view.detailPath().contains("centerChunkX=8&centerChunkZ=0"), view.detailPath());
    load.settle();
    assertEquals(view.detailPath(), load.server.requested().get(load.server.requested().size() - 1));
    assertTrue(chunk.qa("heatmap-check", new String[0]).startsWith("PASS"));
  }

  @Test
  void heatmapPlacesEveryCapturedCell() throws IOException {
    HeatmapDto dto = Json.MAPPER.treeToValue(Json.MAPPER.readTree(fixture("neoforge",
        "40-heatmaps-player-impact-overlay.json")).get("data"), HeatmapDto.class);
    float[] cells = HeatmapView.cells(dto);
    assertEquals(dto.width * dto.height, cells.length);
    int placed = 0;
    for (float value : cells) {
      if (!Float.isNaN(value)) {
        placed++;
      }
    }
    assertEquals(dto.cells.length, placed);
    assertNotNull(HeatmapView.cell(dto, Math.floorDiv(dto.cells[0].x - dto.originChunkX, dto.cellSizeChunks),
        Math.floorDiv(dto.cells[0].z - dto.originChunkZ, dto.cellSizeChunks)));
  }

  @Test
  void aCaptureFreezesTheGridUntilBack() {
    LoadFixture load = track(new LoadFixture("neoforge", ClientRole.OPERATOR))
        .open("load/chunk?capture=" + CAPTURE);
    ChunkDimension chunk = (ChunkDimension) load.place.current();
    assertEquals(CAPTURE, chunk.openCapture());
    assertTrue(chunk.view().frozen());
    assertTrue(load.server.requested().contains("/api/v1/snapshots/" + CAPTURE));
    assertEquals(Route.of("load", "chunk").with("capture", CAPTURE), load.place.route());
    assertEquals("16:28", load.place.crumbs().get(load.place.crumbs().size() - 1).label());
    String frozenPath = chunk.view().detailPath();
    chunk.view().zoom(1);
    load.settle();
    assertTrue(chunk.view().frozen());
    assertTrue(load.place.back());
    assertFalse(chunk.view().frozen());
    assertNull(chunk.openCapture());
    assertFalse(load.closed);
    assertTrue(load.place.back());
    assertTrue(load.closed, "Escape at the root closes the console");
    assertFalse(frozenPath.isEmpty());
  }

  @Test
  void savingSendsTheWindowOnDisplayAndViewersCannot() {
    LoadFixture viewer = track(new LoadFixture("neoforge", ClientRole.VIEWER)).open("load/chunk");
    ((ChunkDimension) viewer.place.current()).save();
    viewer.settle();
    assertFalse(viewer.server.requested().contains("/api/v1/snapshots"));
    LoadFixture operator = track(new LoadFixture("neoforge", ClientRole.OPERATOR)).open("load/chunk");
    ChunkDimension chunk = (ChunkDimension) operator.place.current();
    Map<String, Object> body = chunk.view().captureBody();
    assertEquals("heatmap", body.get("kind"));
    assertEquals("player-impact-overlay", ((Map<?, ?>) body.get("heatmap")).get("id"));
    chunk.save();
    operator.settle();
    assertTrue(operator.server.requested().contains("/api/v1/snapshots"));
    assertEquals(Slip.Kind.ERROR, operator.slip.kind());
  }

  @Test
  void forbiddenAnswersShowTheRefusal() {
    FixtureServer server = FixtureServer.load("paper", ClientRole.VIEWER);
    server.fail("/api/v1/owners/cost", 403, "error-403.json");
    LoadFixture load = track(new LoadFixture(server)).open("load/owner");
    ApiHandle<OwnerCostDto> handle = server.api.get(OwnerDimension.PATH, OwnerCostDto.class, OwnerDimension.COST_MS);
    assertEquals(ApiHandle.State.ERROR, handle.state());
    assertEquals(403, handle.status());
    assertTrue(((OwnerDimension) load.place.current()).rankedIds().isEmpty());
  }

  @Test
  void thePaletteListsOwnersAndWorlds() {
    LoadFixture load = track(new LoadFixture("neoforge", ClientRole.VIEWER)).open("load/owner");
    load.place.navigate(Route.parse("load/world"));
    load.settle();
    List<PaletteEntry> entries = new ArrayList<>();
    load.place.index(entries::add);
    long owners = entries.stream().filter((PaletteEntry entry) -> entry.kind() == PaletteEntry.Kind.OWNER).count();
    long worlds = entries.stream().filter((PaletteEntry entry) -> entry.kind() == PaletteEntry.Kind.WORLD).count();
    assertEquals(3, owners);
    assertEquals(3, worlds);
    PaletteEntry react = entries.stream().filter((PaletteEntry entry) -> entry.id().equals("owner:react")).findFirst()
        .orElseThrow();
    assertTrue(react.value().get().endsWith("ms/s"), react.value().get());
    react.enter().run();
    assertEquals(Route.of("load", "owner").with("owner", "react"), load.routes.get(load.routes.size() - 1));
  }

  @Test
  void everyDimensionRendersInEveryStyleAndWidth() {
    for (String route : List.of("load/owner", "load/world", "load/chunk", "load/chunk?capture=" + CAPTURE)) {
      for (int frameW : new int[] {616, 456, 296}) {
        LoadFixture load = track(new LoadFixture("neoforge", ClientRole.ADMIN));
        load.layout(frameW);
        load.open(route);
        for (Style style : Style.values()) {
          Tokens.look(new ClientLook(Theme.CYAN, style));
          load.settle();
        }
        assertFalse(load.place.current().route().isEmpty(), route);
      }
    }
  }

  @Test
  void steadyRendersAllocateNothing() {
    com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    for (String route : List.of("load/owner", "load/world", "load/chunk")) {
      LoadFixture load = track(new LoadFixture("neoforge", ClientRole.ADMIN)).open(route);
      long settled = Motion.now() + 60_000L;
      Motion.clock(() -> settled);
      long allocated;
      try {
        for (int warm = 0; warm < 1_000; warm++) {
          load.context.set(300, 200, load.server.now());
          load.place.render(load.draw, load.context);
        }
        long start = threads.getCurrentThreadAllocatedBytes();
        for (int frame = 0; frame < 1_000; frame++) {
          load.context.set(300, 200, load.server.now());
          load.place.render(load.draw, load.context);
        }
        allocated = threads.getCurrentThreadAllocatedBytes() - start;
      } finally {
        Motion.clock(null);
      }
      assertTrue(allocated < 12_288L, route + " allocated " + allocated + " bytes over 1000 frames");
    }
  }

  private static Button button(PaneDimension dimension, String label) {
    for (Component part : dimension.parts()) {
      if (part instanceof Button && label.equals(((Button) part).label())) {
        return (Button) part;
      }
    }
    throw new AssertionError("no button " + label);
  }

  private static void click(LoadFixture load, Component target) {
    double x = target.x() + target.w() / 2.0;
    double y = target.y() + target.h() / 2.0;
    load.place.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, UiKeys.MOUSE_LEFT, 0));
    load.place.mouse(new UiMouseEvent(UiMouseEvent.Action.RELEASE, x, y, UiKeys.MOUSE_LEFT, 0));
  }

  private static OwnerCostDto.OwnerDto owner(String id, double ms, double recent) {
    OwnerCostDto.OwnerDto owner = new OwnerCostDto.OwnerDto();
    owner.id = id;
    owner.msPerSecond = ms;
    owner.recentMsPerSecond = recent;
    owner.kinds = new HashMap<>();
    return owner;
  }

  private static OwnerCostDto ownerCost(String platform) throws IOException {
    return Json.MAPPER.treeToValue(Json.MAPPER.readTree(fixture(platform, "05-owners-cost.json")).get("data"),
        OwnerCostDto.class);
  }

  private static byte[] fixture(String platform, String file) throws IOException {
    try (InputStream stream = LoadPlaceTest.class.getResourceAsStream("/fixtures/" + platform + "/" + file)) {
      return stream.readAllBytes();
    }
  }
}
