package art.arcane.react.client.hud;

import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.Tokens;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HudDataTest {
  private static final ObjectMapper MAPPER = new ObjectMapper();

  @Test
  void statsLeadWithTheCoreThreeThenGroupHeads() {
    List<HudFeed.Group> groups = List.of(
        new HudFeed.Group("Tick", 0, List.of("ticks-per-second", "tick-time", "processor-process-load")),
        new HudFeed.Group("Memory", 0, List.of("memory-used-after-gc", "memory-pressure")),
        new HudFeed.Group("World", 0, List.of("chunks", "entities", "players")),
        new HudFeed.Group("Physics", 0, List.of("physics-event-span")));
    assertEquals(List.of("memory-used-after-gc", "chunks", "entities", "physics-event-span"),
        MonitorWidget.selectStats(groups, 4, Set.of()));
    assertEquals(List.of("memory-used-after-gc", "chunks"), MonitorWidget.selectStats(groups, 2, Set.of()));
  }

  @Test
  void statsSkipWhatOtherWidgetsShow() {
    List<HudFeed.Group> groups = List.of(new HudFeed.Group("World", 0, List.of("chunks", "entities")),
        new HudFeed.Group("Memory", 0, List.of("memory-used-after-gc")));
    assertEquals(List.of("chunks", "entities"),
        MonitorWidget.selectStats(groups, 4, Set.of("memory-used-after-gc")));
    assertEquals(List.of("chunks", "entities"), MonitorWidget.selectStats(List.of(), 4,
        Set.of("memory-used-after-gc", "tick-time")));
  }

  @Test
  void statsWithoutTickTimeUseHeads() {
    List<HudFeed.Group> groups = List.of(new HudFeed.Group("World", 0, List.of("chunks", "entities")),
        new HudFeed.Group("Tps", 0, List.of("ticks-per-second")));
    assertEquals(List.of("chunks", "entities"), MonitorWidget.selectStats(groups, 4, Set.of()));
    assertEquals(List.of("memory-used-after-gc", "chunks", "entities"),
        MonitorWidget.selectStats(List.of(), 4, Set.of()));
  }

  @Test
  void statusFollowsTheTokens() {
    HudFeed.Sample sample = new HudFeed.Sample();
    sample.available = true;
    sample.value = 19.5F;
    assertEquals(Tokens.GOOD, HudStatus.of(HudStatus.TPS, sample));
    sample.value = 12.0F;
    assertEquals(Tokens.WARN, HudStatus.of(HudStatus.TPS, sample));
    sample.value = 4.0F;
    assertEquals(Tokens.BAD, HudStatus.of(HudStatus.TPS, sample));
    sample.value = 49.9F;
    assertEquals(Tokens.GOOD, HudStatus.of(HudStatus.MSPT, sample));
    sample.value = 50.0F;
    assertEquals(Tokens.BAD, HudStatus.of(HudStatus.MSPT, sample));
    assertEquals(0, HudStatus.of("chunks", sample));
    sample.available = false;
    assertEquals(0, HudStatus.of(HudStatus.TPS, sample));
  }

  @Test
  void ownerBoardRanksAndFormats() throws IOException {
    JsonNode answer = MAPPER.readTree("{\"data\":{\"measuring\":true,\"totalMsPerSecond\":40.0,\"owners\":["
        + "{\"id\":\"a\",\"name\":\"Alpha\",\"msPerSecond\":5.0},{\"id\":\"b\",\"name\":\"Beta\",\"msPerSecond\":25.0},"
        + "{\"id\":\"c\",\"msPerSecond\":10.0}]}}");
    OwnerBoard board = new OwnerBoard();
    board.read(answer);
    assertEquals(3, board.count());
    assertEquals("Beta", board.name(0));
    assertEquals("25.0", board.value(0));
    assertEquals("c", board.name(1));
    assertEquals(0.625F, board.share(0), 1e-6F);
    assertEquals("40.0", board.total());
  }

  @Test
  void ownerBoardUsesRecentCostWhileIdle() throws IOException {
    OwnerBoard board = new OwnerBoard();
    board.read(MAPPER.readTree("{\"measuring\":false,\"owners\":[{\"id\":\"a\",\"name\":\"A\",\"msPerSecond\":0,"
        + "\"recentMsPerSecond\":3.25}]}"));
    assertEquals("3.3", board.value(0));
    board.read(MAPPER.readTree("{\"owners\":[]}"));
    assertEquals(0, board.count());
    assertEquals(Tokens.MISSING, board.total());
  }

  @Test
  void alertBoardKeepsOnlyOpenIncidents() throws IOException {
    JsonNode answer = MAPPER.readTree("{\"data\":{\"incidents\":["
        + "{\"incidentId\":\"1\",\"phase\":\"ACTION\",\"severity\":\"INFO\",\"title\":\"Throttle\",\"summary\":\"s1\"},"
        + "{\"incidentId\":\"2\",\"phase\":\"RESOLVED\",\"severity\":\"CRITICAL\",\"title\":\"Old\"},"
        + "{\"incidentId\":\"1\",\"phase\":\"STARTED\",\"severity\":\"CRITICAL\",\"title\":\"Pressure\"},"
        + "{\"incidentId\":\"2\",\"phase\":\"STARTED\",\"severity\":\"WARNING\",\"title\":\"Older\"},"
        + "{\"incidentId\":\"3\",\"phase\":\"STARTED\",\"severity\":\"WARNING\",\"kind\":\"REDSTONE\"}]}}");
    AlertBoard board = new AlertBoard();
    board.read(answer);
    assertTrue(board.active());
    assertEquals(2, board.count());
    assertEquals("Throttle", board.title(0));
    assertEquals(Tokens.BAD, board.color(0));
    assertEquals("REDSTONE", board.title(1));
    assertEquals(Tokens.WARN, board.color(1));
    board.read(MAPPER.readTree("{\"incidents\":[]}"));
    assertFalse(board.active());
  }

  @Test
  void labelsAreReadableNamesInUpperCase() {
    FixtureHudData.bundledLang();
    assertEquals("REDSTONE EVENT TIME", LiveHudData.shortLabel("redstone-event-span", "Redstone span"));
    assertEquals("SOME ID", LiveHudData.shortLabel("some-id", null));
    assertEquals("TICK TIME", LiveHudData.shortLabel("unnamed-sampler", "tickTimeMs"));
  }

  @Test
  void mapGridComesFromTheVariant() {
    assertEquals(2, MapWidget.grid("2x3")[0]);
    assertEquals(3, MapWidget.grid("2x3")[1]);
    assertEquals(1, MapWidget.grid("9x9")[0]);
    assertEquals(1, MapWidget.grid("")[1]);
    assertEquals(1, MapWidget.grid("ax2")[0]);
  }
}
