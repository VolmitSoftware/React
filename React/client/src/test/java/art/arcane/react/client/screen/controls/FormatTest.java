package art.arcane.react.client.screen.controls;

import art.arcane.react.client.data.Format;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class FormatTest {
  @Test
  void generatedDescriptionsShowNothingAndRealOnesLoseTheGeneratedLead() {
    Assertions.assertEquals("", Format.description("Configuration for the Animus Network List Map feature."));
    Assertions.assertEquals("", Format.description("Configuration for Mob Stacking feature. This feature continuously "
        + "monitors server behavior and applies guardrails during runtime."));
    Assertions.assertEquals("", Format.description(null));
    Assertions.assertEquals("Merges nearby XP orbs into larger stacks.",
        Format.description("Configuration for Experience Orb Merge tweak. Merges nearby XP orbs into larger stacks."));
    Assertions.assertEquals("Each mod's share of total server cost.",
        Format.description("Configuration for the Mod Impact Pie Map feature: each mod's share of total server cost."));
    Assertions.assertEquals("Requests JVM garbage collection.", Format.description("Requests JVM garbage collection."));
  }
}
