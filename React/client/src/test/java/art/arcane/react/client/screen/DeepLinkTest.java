package art.arcane.react.client.screen;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeepLinkTest {
  @Test
  void settingsMenusOpenControls() {
    assertEquals(Route.of("controls", "server"), DeepLink.menu("settings.root", "", null));
    assertEquals(Route.of("controls", "features"), DeepLink.menu("settings.index", "", null));
    assertEquals(Route.parse("controls/features?path=performance"),
        DeepLink.menu("settings.fields", "performance", null));
  }

  @Test
  void monitorMenusOpenTheMonitorPane() {
    assertEquals(Route.parse("controls/client/monitor"), DeepLink.menu("monitor.groups", null, null));
    assertEquals(Route.parse("controls/client/monitor?view=picker"), DeepLink.menu("monitor.picker", null, null));
  }

  @Test
  void languageCarriesItsScope() {
    assertEquals(Route.parse("controls/client/language"), DeepLink.menu("language", null, null));
    assertEquals(Route.parse("controls/client/language?scope=server"), DeepLink.menu("language", null, "server"));
  }

  @Test
  void anyOtherViewOpensTheGenericMenuPane() {
    assertEquals(Route.parse("controls/server/menu"), DeepLink.menu("custom.view", null, null));
    assertEquals(Route.parse("controls/server/menu"), DeepLink.menu(null, null, null));
  }
}
