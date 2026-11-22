package art.arcane.react.client.data;

import art.arcane.react.client.Lang;
import art.arcane.react.client.testing.English;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The names pass against metric catalogs captured from burners: no surface may print a raw id or a chat-bar tag. */
class ReadableNamesTest {
  private static final Set<String> UNITS = Set.of("", "ms", "%", "ms/s", "/s", "/min", "/h", "/tick", "us", "ticks",
      "chunks", "B", "KB", "MB", "GB", "TB", "B/s", "KB/s", "MB/s", "GB/s");
  private static final List<String> FAMILIES = List.of("mod-", "plugin-", "network-in-", "network-out-",
      "packets-in-", "packets-out-", "world-tick-", "worldgen-mod-");

  @BeforeEach
  void english() {
    English.install();
  }

  @Test
  void everyCapturedSamplerHasALabelAndOneUnit() throws IOException {
    List<String> problems = new ArrayList<>();
    for (String platform : List.of("paper", "neoforge")) {
      for (JsonNode metric : fixture(platform, "06-metrics-catalog.json").path("data")) {
        String id = metric.path("id").asText();
        String name = metric.path("name").asText();
        String label = Readable.label(id, name);
        boolean family = FAMILIES.stream().anyMatch(id::startsWith) && !id.startsWith("plugin-api-");
        boolean named = !Lang.get("react.client.metric." + id).equals("react.client.metric." + id);
        if (!named && !family) {
          problems.add(id + " falls through to \"" + label + "\"");
        }
        if (label.isEmpty() || label.equals(id) || label.contains(":") || label.contains("_")) {
          problems.add(id + " reads \"" + label + "\"");
        }
        String unit = Readable.unit(id, metric.path("suffix").asText(), metric.path("unit").asText());
        if (!UNITS.contains(unit)) {
          problems.add(id + " unit \"" + unit + "\"");
        }
      }
    }
    assertTrue(problems.isEmpty(), String.join("\n", problems));
  }

  @Test
  void incidentSignalsPrintTheirMeasureNotTheirTag() throws IOException {
    for (JsonNode contributor : fixture("paper", "01-incidents.json").path("data").path("contributors")) {
      String display = contributor.path("display").asText();
      String suffix = display.substring(display.indexOf(' ') + 1);
      String unit = Readable.unit(contributor.path("id").asText(), suffix, "");
      assertTrue(UNITS.contains(unit), display + " -> " + unit);
    }
    assertEquals("ms", Readable.unit("player-ping-p95", "ms P95PING", ""));
    assertEquals("", Readable.unit("scheduler-backlog", "BACKLOG", ""));
    assertEquals("/min", Readable.unit("tick-spike-rate", "SPIKE/m", ""));
    assertEquals("/s", Readable.unit("backlog-growth-rate", "BACKLOG/s", ""));
    assertEquals("Tick time p95", Readable.label("tick-ms-p95", "Tick Ms P95"));
  }

  @Test
  void memoryIsNamedForWhatItReads() {
    assertEquals("Heap used", Readable.label("memory-used", "Memory Used"));
    assertEquals("Heap after GC", Readable.label("memory-used-after-gc", "Memory Used After Gc"));
    assertEquals("Heap limit", Readable.label("jvm-heap-max", "JVM Heap Max"));
    assertEquals("GB", Readable.unit("memory-used", "GB", ""));
    assertEquals("MB/s", Readable.unit("memory-pressure", "MB/s", "bytes/s"));
  }

  @Test
  void runtimeFamiliesTakeTheOwnerOrWorldName() {
    assertEquals("NeoForge", Readable.label("mod-neoforge", "NeoForge"));
    assertEquals("Iris", Readable.label("plugin-iris", "Iris"));
    assertEquals("The nether tick time", Readable.label("world-tick-minecraft-the_nether", "minecraft:the_nether"));
    assertEquals("NeoForge network in", Readable.label("network-in-neoforge", "NeoForge Network In"));
    assertEquals("ms", Readable.unit("world-tick-minecraft-overworld", "ms/t", "ms"));
    assertEquals("B/s", Readable.unit("network-in-neoforge", " Bytes/s", "bytes/s"));
  }

  private static JsonNode fixture(String platform, String file) throws IOException {
    try (InputStream stream = ReadableNamesTest.class.getResourceAsStream("/fixtures/" + platform + "/" + file)) {
      return Json.MAPPER.readTree(stream);
    }
  }
}
