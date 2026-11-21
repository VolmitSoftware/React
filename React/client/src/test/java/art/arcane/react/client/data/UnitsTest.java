package art.arcane.react.client.data;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class UnitsTest {
  @Test
  void catalogUnitReplacesChatBarTags() {
    Assertions.assertEquals("", Units.shown("CHK", "count"));
    Assertions.assertEquals("ms", Units.shown("ms P95", "ms"));
    Assertions.assertEquals("/min", Units.shown("RBURST/m", "/min"));
    Assertions.assertEquals("%", Units.shown("% GC", "%"));
    Assertions.assertEquals("", Units.shown("TPS", "ticks/s"));
  }

  @Test
  void serverSuffixStaysWhenTheUnitIsUnknown() {
    Assertions.assertEquals("GB", Units.shown("GB", ""));
    Assertions.assertEquals("MB", Units.shown("MB", "bytes"));
    Assertions.assertEquals("", Units.shown(null, null));
  }
}
