package art.arcane.react.client.hud;

import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HudConfigCodecTest {
  @TempDir
  Path directory;

  @Test
  void roundTripsEverySetting() throws HudConfigException {
    HudLayout custom = HudPresets.diagnostics().renamed("Mine").replaced(new HudWidgetSpec("graph-2",
        HudWidgetType.GRAPH, "memory-used", HudWidgetSpec.AREA, new HudPlacement(HudAnchor.BOTTOM_RIGHT, -12.0, -7.0,
        180.0, 64.5, 1.5, 0.6, false)));
    HudConfig config = HudConfig.defaults().withLook(new ClientLook(Theme.AMBER, Style.SLAB)).withReducedMotion(true)
        .withReplaceVanilla(true).withPeriod(750).withDefaults(1.25, 0.8).withLayout(custom).withActive("Mine");
    HudConfig read = HudConfigCodec.read(HudConfigCodec.write(config));
    assertEquals(config, read);
  }

  @Test
  void layoutsExportAndImport() throws HudConfigException {
    HudLayout layout = HudPresets.operator();
    assertEquals(layout, HudConfigCodec.readLayout(HudConfigCodec.writeLayout(layout)));
  }

  @Test
  void readsLenientlyAndClamps() throws HudConfigException {
    String json = "{\"version\":1,\"style\":\"nope\",\"theme\":\"cyan\",\"hudPeriodMs\":5,"
        + "\"active\":\"Gone\",\"layouts\":[{\"name\":\"A\",\"widgets\":["
        + "{\"key\":\"m\",\"type\":\"monitor\",\"anchor\":\"sideways\",\"scale\":99,\"opacity\":-1},"
        + "{\"key\":\"x\",\"type\":\"teapot\"},"
        + "{\"key\":\"m\",\"type\":\"graph\"},"
        + "{\"type\":\"gauge\"}]},{\"name\":\"\",\"widgets\":[]},{\"name\":\"A\",\"widgets\":[]}]}";
    HudConfig config = HudConfigCodec.read(json);
    assertEquals(Style.WIRE, config.look().style());
    assertEquals(Theme.CYAN, config.look().theme());
    assertEquals(HudConfig.MIN_PERIOD_MS, config.hudPeriodMs());
    assertEquals(1, config.layouts().size());
    assertEquals("A", config.active());
    List<HudWidgetSpec> widgets = config.activeLayout().widgets();
    assertEquals(1, widgets.size());
    assertEquals(HudAnchor.TOP_LEFT, widgets.get(0).placement().anchor());
    assertEquals(HudPlacement.MAX_SCALE, widgets.get(0).placement().scale());
    assertEquals(HudPlacement.MIN_OPACITY, widgets.get(0).placement().opacity());
  }

  @Test
  void emptyLayoutListFallsBackToPresets() throws HudConfigException {
    HudConfig config = HudConfigCodec.read("{\"version\":1}");
    assertEquals(HudPresets.all(), config.layouts());
    assertEquals(HudPresets.OPERATOR, config.active());
  }

  @Test
  void refusesNewerOrMissingVersionsAndNonJson() {
    assertThrows(HudConfigException.class, () -> HudConfigCodec.read("{\"version\":3,\"layouts\":[]}"));
    assertThrows(HudConfigException.class, () -> HudConfigCodec.read("{\"layouts\":[]}"));
    assertThrows(HudConfigException.class, () -> HudConfigCodec.read("{not json"));
    assertThrows(HudConfigException.class, () -> HudConfigCodec.read("[]"));
    assertThrows(HudConfigException.class, () -> HudConfigCodec.readLayout("{\"version\":1,\"name\":\"x\"}"));
  }

  @Test
  void versionOneWidthsBecomeBoxWidthsAndHeightsFollowTheWidget() throws HudConfigException {
    String json = "{\"version\":1,\"active\":\"Old\",\"layouts\":[{\"name\":\"Old\",\"widgets\":["
        + "{\"key\":\"m\",\"type\":\"monitor\",\"anchor\":\"top_left\",\"x\":6,\"y\":6,\"scale\":1.5,"
        + "\"opacity\":0.8,\"visible\":true,\"width\":160,\"height\":99},"
        + "{\"key\":\"g\",\"type\":\"graph\",\"anchor\":\"bottom_right\",\"x\":-6,\"y\":-6,\"scale\":1,"
        + "\"width\":0}]}]}";
    HudLayout layout = HudConfigCodec.read(json).activeLayout();
    HudPlacement monitor = layout.widget("m").placement();
    assertEquals(new HudPlacement(HudAnchor.TOP_LEFT, 6, 6, 240, 0, 1.5, 0.8, true), monitor);
    assertEquals(HudPlacement.at(HudAnchor.BOTTOM_RIGHT, -6, -6), layout.widget("g").placement());
    String written = HudConfigCodec.write(HudConfig.defaults().withLayout(layout).withActive("Old"));
    assertTrue(written.contains("\"version\" : 2"), written);
    assertEquals(layout, HudConfigCodec.read(written).activeLayout());
  }

  @Test
  void storeSavesAtomicallyAndLoadsBack() throws IOException {
    List<String> warnings = new ArrayList<>();
    HudStore store = new HudStore(directory, warnings::add);
    assertEquals(HudConfig.defaults(), store.load());
    HudConfig config = HudConfig.defaults().withPeriod(1000);
    store.save(config);
    assertTrue(Files.isRegularFile(directory.resolve(HudStore.FILE)));
    assertFalse(Files.exists(directory.resolve(HudStore.FILE + ".tmp")));
    assertEquals(config, store.load());
    assertTrue(warnings.isEmpty());
  }

  @Test
  void corruptFileIsSetAsideAndPresetsLoad() throws IOException {
    Files.write(directory.resolve(HudStore.FILE), "{\"version\":1,".getBytes(StandardCharsets.UTF_8));
    List<String> warnings = new ArrayList<>();
    HudConfig config = new HudStore(directory, warnings::add).load();
    assertEquals(HudConfig.defaults(), config);
    assertEquals(HudPresets.OPERATOR, config.active());
    assertEquals(1, warnings.size());
    assertTrue(Files.exists(directory.resolve(HudStore.FILE + ".corrupt")));
    assertFalse(Files.exists(directory.resolve(HudStore.FILE)));
  }

  @Test
  void configHelpersKeepNamesUnique() {
    HudConfig config = HudConfig.defaults();
    assertEquals("Operator 2", config.freshName(HudPresets.OPERATOR));
    assertEquals("Fresh", config.freshName("Fresh"));
    HudConfig removed = config.withoutLayout(HudPresets.OPERATOR);
    assertEquals(2, removed.layouts().size());
    assertEquals(HudPresets.MINIMAL, removed.active());
    HudConfig single = new HudConfig(ClientLook.DEFAULT, false, false, 250, 1, 1, "Minimal",
        List.of(HudPresets.minimal()));
    assertEquals(1, single.withoutLayout(HudPresets.MINIMAL).layouts().size());
  }
}
