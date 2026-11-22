package art.arcane.react.client.screen.controls;

import art.arcane.react.client.protocol.ScreenClickKind;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuModelTest {
  @Test
  void tilesKeepTheirViewDataAndNamedActions() {
    MenuModel model = MenuModel.parse(7, MenuTestSupport.menu("monitor-group"));

    assertEquals(7, model.screenId);
    assertEquals("monitor.group", model.view);
    assertEquals("CPU", model.text("group"));
    MenuModel.Tile mspt = model.key("sample-mspt");
    assertEquals("sampler", mspt.role());
    assertEquals(ScreenClickKind.SHIFT_RIGHT, mspt.ops().get("remove"));
    assertEquals(ScreenClickKind.RIGHT, mspt.ops().get("up"));
    assertTrue(model.key("sample-tps").data().path("head").asBoolean());
    assertEquals(0xFF48F06F, model.key("recolorgroup").dye());
    assertEquals(4, model.role("sampler").size());
    assertEquals("back", model.first("back").role());
  }

  @Test
  void malformedJsonGivesAnEmptyMenuAndDuplicateSlotsAreSkipped() {
    assertTrue(MenuModel.parse(1, "nope".getBytes(StandardCharsets.UTF_8)).tiles.isEmpty());
    MenuModel model = MenuModel.parse(1, ("{\"tiles\":[{\"slot\":-1},{\"slot\":40,\"icon\":\"a\",\"ops\":{\"open\":\"LEFT\","
        + "\"bad\":\"MIDDLE\"}},{\"slot\":40,\"icon\":\"b\"}]}").getBytes(StandardCharsets.UTF_8));
    assertEquals(1, model.tiles.size());
    assertEquals("a", model.tiles.get(0).icon());
    assertTrue(model.tiles.get(0).has("open"));
    assertFalse(model.tiles.get(0).has("bad"));
    assertNull(model.key("missing"));
  }

  @Test
  void namesLoseTheirColourCodes() {
    assertEquals("On (bold) Off", MenuModel.plain("§aOn §7(§lbold§r) §cOff "));
    assertEquals("hex", MenuModel.plain("§x§1§2§3§4§5§6hex"));
  }

  @Test
  void dashPlaceholdersShowAsMissingValues() {
    assertEquals("--", MonitorView.value("qa-unknown", "--- "));
    assertEquals("--", MonitorView.value("qa-unknown", ""));
    assertEquals("--", MonitorView.value("qa-unknown", null));
    assertEquals("-3 ms", MonitorView.value("qa-unknown", "-3 ms"));
  }
}
