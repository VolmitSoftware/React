package art.arcane.react.content.sampler;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class SamplerIncidentScoreUnitTest {
  @Test
  void evidenceReadsLikeTheWebPanelWithoutInGameTags() {
    Assertions.assertEquals("1.17 ms", SamplerIncidentScore.withUnit("1.17", SamplerIncidentScore.unit("ms P95")));
    Assertions.assertEquals("0 /min", SamplerIncidentScore.withUnit("0", SamplerIncidentScore.unit("SPIKE/m")));
    Assertions.assertEquals("0 /min", SamplerIncidentScore.withUnit("0", SamplerIncidentScore.unit("RBURST/m")));
    Assertions.assertEquals("0 /s", SamplerIncidentScore.withUnit("0", SamplerIncidentScore.unit("BACKLOG/s")));
    Assertions.assertEquals("2", SamplerIncidentScore.withUnit("2", SamplerIncidentScore.unit("BACKLOG")));
    Assertions.assertEquals("0%", SamplerIncidentScore.withUnit("0", SamplerIncidentScore.unit("% GC")));
    Assertions.assertEquals("0 ms", SamplerIncidentScore.withUnit("0", SamplerIncidentScore.unit("ms P95PING")));
    Assertions.assertEquals("0.94 ms", SamplerIncidentScore.withUnit("0.94", SamplerIncidentScore.unit("ms TOPC")));
    Assertions.assertEquals("3 MB/s", SamplerIncidentScore.withUnit("3", SamplerIncidentScore.unit("MB/s")));
    Assertions.assertEquals("5", SamplerIncidentScore.withUnit("5", SamplerIncidentScore.unit(null)));
  }
}
