package art.arcane.react.platform.bukkit.command;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BukkitCommandTestLimitsTest {
  @Test
  void acceptsOnlyPositiveBoundedParameters() {
    assertTrue(BukkitCommandTest.validLoadParameters(1, 1));
    assertTrue(BukkitCommandTest.validLoadParameters(1000, 600));
    assertFalse(BukkitCommandTest.validLoadParameters(0, 30));
    assertFalse(BukkitCommandTest.validLoadParameters(10, -1));
    assertFalse(BukkitCommandTest.validLoadParameters(1001, 30));
    assertFalse(BukkitCommandTest.validLoadParameters(10, 601));
  }
}
