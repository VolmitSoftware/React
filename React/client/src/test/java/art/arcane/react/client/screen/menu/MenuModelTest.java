package art.arcane.react.client.screen.menu;

import art.arcane.react.client.protocol.ScreenClickKind;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuModelTest {
  @Test
  void tilesKeepTheirSlotsIconsAndClicks() {
    MenuModel model = MenuModel.parse(7, MenuTestSupport.menu());

    assertEquals(7, model.screenId);
    assertEquals("React Settings", model.title.plain);
    assertEquals(3, model.rows);
    assertEquals(9, model.columns);
    assertEquals(4, model.tiles.size());
    MenuModel.Tile preset = model.at(12);
    assertEquals("lime_dye", preset.icon());
    assertTrue(preset.enchanted());
    assertEquals("preset", preset.actions().get(ScreenClickKind.SHIFT_RIGHT));
    assertEquals(0xFF3CDFFF, model.at(14).dye());
    assertFalse(model.at(22).clickable());
    assertNull(model.at(11));
  }

  @Test
  void malformedJsonGivesAnEmptyMenuAndBadSlotsAreSkipped() {
    assertTrue(MenuModel.parse(1, "nope".getBytes(StandardCharsets.UTF_8)).tiles.isEmpty());
    MenuModel model = MenuModel.parse(1, ("{\"rows\":1,\"columns\":3,\"tiles\":[{\"slot\":99},{\"slot\":2,\"icon\":\"a\"},"
        + "{\"slot\":2,\"icon\":\"b\"}]}").getBytes(StandardCharsets.UTF_8));
    assertEquals(3, model.columns);
    assertEquals(3, model.rows);
    assertEquals(1, model.tiles.size());
    assertEquals("a", model.at(2).icon());
  }

  @Test
  void colourCodesBecomeStatusAndThemeRoles() {
    LegacyText text = LegacyText.parse("§aOn §7(§lbold§r) §cOff §bline §ewarn", LegacyText.Role.TEXT);

    assertEquals("On (bold) Off line warn", text.plain);
    List<LegacyText.Run> runs = text.runs;
    assertEquals(LegacyText.Role.GOOD, runs.get(0).role());
    assertEquals(LegacyText.Role.SUB, runs.get(1).role());
    assertTrue(runs.get(2).strong());
    assertEquals(LegacyText.Role.TEXT, runs.get(3).role());
    assertEquals(LegacyText.Role.BAD, runs.get(4).role());
    assertEquals(LegacyText.Role.LINE, runs.get(5).role());
    assertEquals(LegacyText.Role.WARN, runs.get(6).role());
  }

  @Test
  void hexColoursFoldToTheLineRole() {
    LegacyText text = LegacyText.parse("§x§1§2§3§4§5§6hex", LegacyText.Role.SUB);
    assertEquals("hex", text.plain);
    assertEquals(LegacyText.Role.LINE, text.runs.get(0).role());
  }
}
