package art.arcane.react.util.director.handlers;

import art.arcane.react.platform.CommandTargets;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ReactRendererHandlerTest {
  private static final List<CommandTargets.ReactRenderer> OPTIONS = List.of(
      new CommandTargets.ReactRenderer("sampler-tps"),
      new CommandTargets.ReactRenderer("sampler-tps-graph"),
      new CommandTargets.ReactRenderer("chunk-heatmap"),
      new CommandTargets.ReactRenderer("owner-cost"));

  @Test
  void exactIdWinsOverLongerIdsWithTheSamePrefix() {
    assertEquals("sampler-tps", ReactRendererHandler.pick(OPTIONS, "SAMPLER-TPS").getId());
  }

  @Test
  void aUniquePrefixOrFragmentPicksThatRenderer() {
    assertEquals("chunk-heatmap", ReactRendererHandler.pick(OPTIONS, "chunk").getId());
    assertEquals("owner-cost", ReactRendererHandler.pick(OPTIONS, "cost").getId());
  }

  @Test
  void ambiguousOrMissingInputPicksNothing() {
    assertNull(ReactRendererHandler.pick(OPTIONS, "sampler"));
    assertNull(ReactRendererHandler.pick(OPTIONS, "nothing"));
    assertNull(ReactRendererHandler.pick(OPTIONS, ""));
  }
}
