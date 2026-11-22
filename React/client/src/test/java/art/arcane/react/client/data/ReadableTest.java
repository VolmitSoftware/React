package art.arcane.react.client.data;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReadableTest {
  @Test
  void cleanSplitsCaseAndSeparatorsAndDropsUnitWords() {
    assertEquals("Tick time", Readable.clean("tickTimeMs"));
    assertEquals("Tick time", Readable.clean("tick-time-ms"));
    assertEquals("Heap used", Readable.clean("heap_used_mb"));
    assertEquals("Tick time p95", Readable.clean("tick-time-p95"));
    assertEquals("GC time", Readable.clean("GC time percent"));
  }

  @Test
  void labelFallsBackToTheCleanedServerName() {
    assertEquals("Entities loaded", Readable.label("no-such-sampler", "entities.loaded"));
    assertEquals("No such sampler", Readable.label("no-such-sampler", ""));
  }

  @Test
  void unitDropsChatBarTags() {
    assertEquals("ms", Readable.unit("tick-time", "ms P95", "ms"));
    assertEquals("", Readable.unit("chunks", "CHK", "count"));
    assertEquals("/m", Readable.unit("redstone", "RBURST /m", ""));
  }
}
