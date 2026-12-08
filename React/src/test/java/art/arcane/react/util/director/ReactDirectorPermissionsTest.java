package art.arcane.react.util.director;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReactDirectorPermissionsTest {
  @Test
  void grantsTheViewerPermissionOnlyToHelpPersonalLanguageAndMonitoringCommands() {
    assertPermission("react.use");
    assertPermission("react.use", "help");
    assertPermission("react.use", "languages", "self");
    assertPermission("react.use", "monitor");
    assertPermission("react.use", "MON");
    assertPermission("react.use", "map");
    assertPermission("react.admin", "web", "pair");
    assertPermission("react.admin", "monitoring-only");
    assertPermission("react.admin", "test", "loadtest");
    assertPermission("react.admin", "config");
    assertPermission("react.admin", "debug", "entity-data");
    assertPermission("react.debugdump", "debug", "dump");
  }

  private void assertPermission(String expected, String... arguments) {
    assertEquals(expected, ReactDirector.requiredPermission(arguments));
  }
}
