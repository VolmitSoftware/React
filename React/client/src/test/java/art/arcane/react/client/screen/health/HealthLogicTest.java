package art.arcane.react.client.screen.health;

import art.arcane.react.client.data.FloatRing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealthLogicTest {
  @TempDir
  Path config;

  @Test
  void windowsParseStepAndHoldAtTheEnds() {
    assertEquals(HealthWindow.HOUR, HealthWindow.of("1h"));
    assertEquals(HealthWindow.FIVE_MINUTES, HealthWindow.of("nonsense"));
    assertEquals(HealthWindow.FIVE_MINUTES, HealthWindow.FIVE_MINUTES.step(-1));
    assertEquals(HealthWindow.DAY, HealthWindow.DAY.step(1));
    assertEquals(HealthWindow.SIX_HOURS, HealthWindow.HOUR.step(1));
    assertTrue(HealthWindow.FIVE_MINUTES.live());
    assertFalse(HealthWindow.DAY.live());
    assertEquals(300_000L, HealthWindow.FIVE_MINUTES.spanMs());
  }

  @Test
  void liveSeriesSitsAtTheRightEdgeOneSamplePerPeriod() {
    FloatRing ring = new FloatRing(300);
    for (int index = 0; index < 60; index++) {
      ring.push(index);
    }
    Series series = new Series();
    series.live(ring, 1_000);
    assertEquals(1.0, series.position(59, 300_000L), 1e-9);
    assertEquals(1.0 - 59_000.0 / 300_000.0, series.position(0, 300_000L), 1e-9);
    assertEquals(59, series.index(1.0, 300_000L));
    assertEquals(0, series.index(series.position(0, 300_000L), 300_000L));
    assertEquals(-1, series.index(0.0, 300_000L), "older than the history");
    long before = series.revision();
    ring.push(60);
    assertTrue(series.revision() != before);
  }

  @Test
  void rangeSeriesPlacesValuesByTimeAndKeepsGaps() {
    Series series = new Series();
    series.range(new Double[] {1.0, null, 3.0, 4.0}, 1_000L, 1_000L, 4_000L);
    assertEquals(4, series.size());
    assertTrue(Float.isNaN(series.get(1)));
    assertEquals(1.0, series.position(3, 3_000L), 1e-9);
    assertEquals(0.0, series.position(0, 3_000L), 1e-9);
    assertEquals(2, series.index(2.0 / 3.0, 3_000L));
    assertEquals(1.0F, series.min());
    assertEquals(4.0F, series.max());
    assertEquals(8.0F / 3.0F, series.average(), 1e-6);
    assertEquals(4.0F, series.latest());
  }

  @Test
  void incidentMarkersSitAtTheirStartOnTheAxis() {
    long end = 10_000_000L;
    assertEquals(1.0, HealthPlace.position(end, end, 300_000L), 1e-9);
    assertEquals(0.5, HealthPlace.position(end - 150_000L, end, 300_000L), 1e-9);
    assertEquals(0.0, HealthPlace.position(end - 300_000L, end, 300_000L), 1e-9);
    assertTrue(HealthPlace.position(end - 400_000L, end, 300_000L) < 0.0, "outside the window");
  }

  @Test
  void pinsPersistInOrderUpToEight() throws IOException {
    PinStore store = new PinStore(config, (String message) -> {
    });
    assertTrue(store.pin("gc-pause-p95"));
    assertTrue(store.pin("hopper"));
    assertFalse(store.pin("hopper"), "already pinned");
    for (int index = 0; index < 10; index++) {
      store.pin("metric-" + index);
    }
    assertEquals(PinStore.MAX, store.pins().size());
    assertTrue(Files.readString(config.resolve(PinStore.FILE)).contains("gc-pause-p95"));
    PinStore again = new PinStore(config, (String message) -> {
    });
    assertEquals(store.pins(), again.pins());
    assertTrue(again.unpin("hopper"));
    assertEquals(List.of("gc-pause-p95"), new PinStore(config, (String message) -> {
    }).pins().subList(0, 1));
    assertFalse(new PinStore(config, (String message) -> {
    }).pinned("hopper"));
  }

  @Test
  void anUnreadablePinFileLoadsEmptyAndWarns() throws IOException {
    Files.write(config.resolve(PinStore.FILE), "{not json".getBytes(StandardCharsets.UTF_8));
    List<String> warnings = new ArrayList<>();
    PinStore store = new PinStore(config, warnings::add);
    assertTrue(store.pins().isEmpty());
    assertEquals(1, warnings.size());
  }
}
