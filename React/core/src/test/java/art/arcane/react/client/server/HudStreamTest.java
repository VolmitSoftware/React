package art.arcane.react.client.server;

import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.platform.WebMetricsSource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

class HudStreamTest {
  private static final List<String> IDS = List.of("tps", "mspt", "chunks");

  @Test
  void firstPollIsAKeyframeOfEverySubscribedEntry() {
    HudStream stream = stream(List.of("tps", "chunks"));
    ServerFrame.Hud hud = stream.poll(frame(1, "20.0", "12.1", "400"), catalog(), 0L);

    Assertions.assertNotNull(hud);
    Assertions.assertTrue(hud.keyframe());
    Assertions.assertEquals(List.of(0, 2), indexes(hud));
  }

  @Test
  void laterPollsCarryOnlyChangedEntries() {
    HudStream stream = stream(IDS);
    stream.poll(frame(1, "20.0", "12.1", "400"), catalog(), 0L);

    ServerFrame.Hud hud = stream.poll(frame(2, "20.0", "14.0", "400"), catalog(), 300L);

    Assertions.assertNotNull(hud);
    Assertions.assertFalse(hud.keyframe());
    Assertions.assertEquals(List.of(1), indexes(hud));
    Assertions.assertEquals("14.0", hud.entries().get(0).display());
  }

  @Test
  void nothingIsSentWhenTheMetricsDidNotMoveOrNothingChanged() {
    HudStream stream = stream(IDS);
    stream.poll(frame(1, "20.0", "12.1", "400"), catalog(), 0L);

    Assertions.assertNull(stream.poll(frame(1, "19.0", "12.1", "400"), catalog(), 300L));
    Assertions.assertNull(stream.poll(frame(2, "20.0", "12.1", "400"), catalog(), 600L));
  }

  @Test
  void pollsWaitForThePeriod() {
    HudStream stream = stream(IDS);
    stream.poll(frame(1, "20.0", "12.1", "400"), catalog(), 0L);

    Assertions.assertNull(stream.poll(frame(2, "19.0", "12.1", "400"), catalog(), 100L));
    Assertions.assertNotNull(stream.poll(frame(2, "19.0", "12.1", "400"), catalog(), 250L));
  }

  @Test
  void aKeyframeFollowsEveryTenSeconds() {
    HudStream stream = stream(IDS);
    stream.poll(frame(1, "20.0", "12.1", "400"), catalog(), 0L);

    ServerFrame.Hud hud = stream.poll(frame(2, "20.0", "12.1", "400"), catalog(), FrameLimits.HUD_KEYFRAME_MILLIS);

    Assertions.assertNotNull(hud);
    Assertions.assertTrue(hud.keyframe());
    Assertions.assertEquals(3, hud.entries().size());
  }

  @Test
  void theMonitorExpandsToTheMonitorSamplersAndRespectsTheFloor() {
    HudStream stream = new HudStream();
    stream.subscribe(10, List.of(ClientFrame.Subscribe.MONITOR, "tps"), 250, List.of("tps", "chunks"), catalog());

    Assertions.assertEquals(250, stream.period());
    Assertions.assertArrayEquals(new String[]{"tps", "chunks"}, stream.ids());
  }

  @Test
  void overBudgetDoublesThePeriodAndUnderBudgetHalvesItBack() {
    HudStream stream = stream(IDS);
    stream.sent(0L, 30_000, 2048);
    Assertions.assertEquals(500, stream.period());
    stream.sent(100L, 30_000, 2048);
    Assertions.assertEquals(1000, stream.period());

    stream.sent(20_000L, 10, 2048);
    Assertions.assertEquals(500, stream.period());
    stream.sent(21_000L, 10, 2048);
    Assertions.assertEquals(250, stream.period());
    stream.sent(22_000L, 10, 2048);
    Assertions.assertEquals(250, stream.period());
  }

  @Test
  void thePeriodNeverExceedsTheCap() {
    HudStream stream = stream(IDS);
    for (int index = 0; index < 20; index++) {
      stream.sent(index, 1_000_000, 2048);
    }
    Assertions.assertEquals(HudStream.MAX_PERIOD_MILLIS, stream.period());
  }

  @Test
  void steadyPollsAllocateNothing() {
    com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    HudStream stream = stream(IDS);
    HudCatalog catalog = catalog();
    WebMetricsSource.Frame first = frame(1, "20.0", "12.1", "400");
    WebMetricsSource.Frame same = frame(2, "20.0", "12.1", "400");
    stream.poll(first, catalog, 0L);
    long now = 300L;
    for (int warm = 0; warm < 20_000; warm++) {
      stream.poll(same, catalog, now);
      stream.poll(first, catalog, now);
      now += 300L;
    }
    stream.expand(List.of(), catalog);
    Assertions.assertNotNull(stream.poll(first, catalog, now));
    now += 300L;
    long id = Thread.currentThread().getId();
    long before = threads.getThreadAllocatedBytes(id);
    for (int poll = 0; poll < 10_000; poll++) {
      stream.poll((poll & 1) == 0 ? same : first, catalog, now);
    }
    long allocated = threads.getThreadAllocatedBytes(id) - before;
    Assertions.assertTrue(allocated < 512, "allocated " + allocated + " bytes");
  }

  private static HudStream stream(List<String> ids) {
    HudStream stream = new HudStream();
    stream.subscribe(250, ids, 250, List.of(), catalog());
    return stream;
  }

  static HudCatalog catalog() {
    return HudCatalog.of(1, frame(0, "", "", "").values());
  }

  static WebMetricsSource.Frame frame(long sequence, String tps, String mspt, String chunks) {
    List<WebMetricsSource.Value> values = new ArrayList<>();
    values.add(value("tps", tps));
    values.add(value("mspt", mspt));
    values.add(value("chunks", chunks));
    return new WebMetricsSource.Frame(sequence, 1_000L + sequence, values);
  }

  static WebMetricsSource.Value value(String id, String display) {
    double number = display.isEmpty() ? 0D : Double.parseDouble(display);
    return new WebMetricsSource.Value(id, id.toUpperCase(), "", number, display, !display.isEmpty(), 0L, 50L, 0L,
        "MEASURED", "", null, null);
  }

  private static List<Integer> indexes(ServerFrame.Hud hud) {
    List<Integer> indexes = new ArrayList<>();
    for (ServerFrame.HudEntry entry : hud.entries()) {
      indexes.add(entry.index());
    }
    return indexes;
  }
}
