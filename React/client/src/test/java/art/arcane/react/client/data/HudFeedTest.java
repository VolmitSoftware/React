package art.arcane.react.client.data;

import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.client.ui.Tokens;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HudFeedTest {
  private final List<ClientFrame> sent = new ArrayList<>();
  private boolean ready = true;
  private int period = 250;
  private final HudFeed feed = new HudFeed((ClientFrame frame) -> sent.add(frame), () -> ready, () -> period);

  @Test
  void streamsTheUnionOfEveryOwnersSet() {
    feed.subscribe(Set.of("ticks-per-second"));
    feed.subscribe("console.overview", Set.of("ticks-per-second", "tick-time"));
    feed.tick(0L);
    ClientFrame.Subscribe subscribe = assertInstanceOf(ClientFrame.Subscribe.class, sent.get(0));
    assertEquals(Set.of("ticks-per-second", "tick-time"), new LinkedHashSet<>(subscribe.samplerIds()));
    assertEquals(250, subscribe.periodMs());
    feed.tick(10L);
    assertEquals(1, sent.size());

    feed.subscribe("console.overview", Set.of());
    feed.tick(20L);
    assertEquals(List.of("ticks-per-second"), ((ClientFrame.Subscribe) sent.get(1)).samplerIds());
  }

  @Test
  void aNewPeriodResubscribes() {
    feed.subscribe(Set.of("tps"));
    feed.tick(0L);
    period = 1_000;
    feed.tick(10L);
    assertEquals(2, sent.size());
    assertEquals(1_000, ((ClientFrame.Subscribe) sent.get(1)).periodMs());
  }

  @Test
  void capsTheSubscriptionAtTheProtocolLimit() {
    Set<String> many = new LinkedHashSet<>();
    for (int index = 0; index < 100; index++) {
      many.add("sampler-" + index);
    }
    feed.subscribe(many);
    feed.tick(0L);
    assertEquals(FrameLimits.MAX_SUBSCRIBED, ((ClientFrame.Subscribe) sent.get(0)).samplerIds().size());
  }

  @Test
  void deltasUpdateInPlaceAndKeyframesClearTheRest() {
    feed.subscribe(Set.of("tps", "mspt"));
    feed.catalog(catalog());
    HudFeed.Sample tps = feed.value("tps");
    assertSame(tps, feed.value("tps"));
    assertEquals(Tokens.MISSING, tps.display);

    feed.hud(new ServerFrame.Hud(1, 100L, ServerFrame.Hud.KEYFRAME, List.of(
        new ServerFrame.HudEntry(0, 19.9F, "19.9", "TPS", true),
        new ServerFrame.HudEntry(1, 6.8F, "6.81", "ms", true))));
    HudFeed.Sample live = feed.value("tps");
    assertEquals("19.9", live.display);
    feed.hud(new ServerFrame.Hud(2, 200L, 0, List.of(new ServerFrame.HudEntry(1, 7.1F, "7.1", "ms", true))));
    assertSame(live, feed.value("tps"));
    assertEquals("19.9", feed.value("tps").display);
    assertEquals("7.1", feed.value("mspt").display);

    feed.hud(new ServerFrame.Hud(3, 300L, ServerFrame.Hud.KEYFRAME, List.of(
        new ServerFrame.HudEntry(1, 7.0F, "7", "ms", true))));
    assertFalse(feed.value("tps").available);
    feed.hud(new ServerFrame.Hud(4, 400L, 0, List.of(new ServerFrame.HudEntry(1, 0.0F, "ignored", "ms", false))));
    assertEquals(Tokens.MISSING, feed.value("mspt").display);
  }

  @Test
  void historyTakesOnePointPerPeriodAndRestartsAfterAGap() {
    feed.subscribe(Set.of("tps"));
    feed.catalog(catalog());
    FloatRing ring = feed.history("tps");
    feed.hud(new ServerFrame.Hud(1, 0L, ServerFrame.Hud.KEYFRAME, List.of(new ServerFrame.HudEntry(0, 20.0F, "20",
        "", true))));
    feed.tick(0L);
    feed.tick(100L);
    feed.tick(250L);
    feed.tick(500L);
    assertEquals(3, ring.size());
    assertSame(ring, feed.history("tps"));
    feed.tick(5_000L);
    assertEquals(1, ring.size());
  }

  @Test
  void monitorGroupsResolveThroughTheCatalog() {
    feed.catalog(catalog());
    feed.monitor(new ServerFrame.Monitor(List.of(new ServerFrame.MonitorGroup("Ticks", "#4ADE80", List.of(0, 1, 9)))));
    HudFeed.Group group = feed.monitorGroups().get(0);
    assertEquals("Ticks", group.name());
    assertEquals(0xFF4ADE80, group.argb());
    assertEquals(List.of("tps", "mspt"), group.samplerIds());
    assertEquals("Ticks Per Second", feed.name("tps"));
    assertEquals("ms", feed.unit("mspt"));
    assertEquals(0, HudFeed.parseColor("green"));
  }

  @Test
  void waitsForTheSessionAndResubscribesAfterIt() {
    ready = false;
    feed.subscribe(Set.of("tps"));
    feed.tick(0L);
    assertTrue(sent.isEmpty());
    ready = true;
    feed.tick(10L);
    assertEquals(1, sent.size());
    feed.sessionChanged();
    feed.tick(20L);
    assertEquals(2, sent.size());
  }

  private static ServerFrame.Catalog catalog() {
    return new ServerFrame.Catalog(1, List.of(
        new ServerFrame.CatalogEntry(0, "tps", "Ticks Per Second", "", 0),
        new ServerFrame.CatalogEntry(1, "mspt", "Tick Time", "ms", 0)));
  }
}
