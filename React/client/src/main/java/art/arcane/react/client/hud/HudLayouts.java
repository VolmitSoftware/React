package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;

/** Named layouts: switch, duplicate, delete, reset, the three presets, and clipboard import and export. */
final class HudLayouts {
  private final HudRenderer renderer;
  private String status = "";

  HudLayouts(HudRenderer renderer) {
    this.renderer = renderer;
  }

  /** The outcome of the last import or export, empty until one runs. */
  String status() {
    return status;
  }

  void use(String name) {
    if (renderer.config().layout(name) != null) {
      renderer.apply(renderer.config().withActive(name));
      status = "";
    }
  }

  /** Copies the active layout under a fresh name and switches to the copy. */
  void duplicate() {
    HudConfig config = renderer.config();
    HudLayout source = config.activeLayout();
    String name = config.freshName(source.name());
    renderer.apply(config.withLayout(source.renamed(name)).withActive(name));
    status = "";
  }

  /** Deletes the active layout; the config keeps at least one. */
  void delete() {
    HudConfig config = renderer.config();
    if (config.layouts().size() > 1) {
      renderer.apply(config.withoutLayout(config.active()));
    }
    status = "";
  }

  /** Puts a preset back as it ships; any other layout takes the Operator preset's widgets. */
  void reset() {
    String name = renderer.config().active();
    HudLayout preset = HudPresets.named(name);
    HudLayout widgets = preset == null ? HudPresets.operator() : preset;
    renderer.apply(renderer.config().withLayout(widgets.renamed(name)));
    status = "";
  }

  void preset(String name) {
    HudLayout preset = HudPresets.named(name);
    if (preset != null) {
      renderer.apply(renderer.config().withLayout(preset).withActive(name));
      status = "";
    }
  }

  void exportActive() {
    ReactClient.host().clipboard(HudConfigCodec.writeLayout(renderer.config().activeLayout()));
    status = Lang.get("react.client.hud.layouts.copied");
  }

  /** Reads a layout from the clipboard, adds it under a fresh name and switches to it. */
  void importClipboard() {
    try {
      HudLayout layout = HudConfigCodec.readLayout(ReactClient.host().clipboard());
      HudConfig config = renderer.config();
      String name = config.freshName(layout.name());
      renderer.apply(config.withLayout(layout.renamed(name)).withActive(name));
      status = Lang.get("react.client.hud.layouts.imported");
    } catch (HudConfigException exception) {
      status = Lang.get("react.client.hud.layouts.invalid");
    }
  }
}
