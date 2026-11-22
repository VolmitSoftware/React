package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.hud.HudConfig;
import art.arcane.react.client.hud.HudConfigCodec;
import art.arcane.react.client.hud.HudConfigException;
import art.arcane.react.client.hud.HudLayout;
import art.arcane.react.client.hud.HudPresets;
import art.arcane.react.client.hud.HudRenderer;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;

import java.util.ArrayList;
import java.util.List;

/**
 * CLIENT > HUD: visibility, the vanilla monitor replacement, the stream period and the widget defaults in the stage,
 * with EDIT HUD at its foot; the layouts and presets in the inspector with copy, delete, reset, import and export.
 */
final class HudView extends ClientView implements Rows.Listener {
  private static final String PRESET = "preset:";
  private static final int EDIT_W = 80;

  private final List<Field> fields = new ArrayList<>();
  private final Field visible;
  private final Field replace;
  private final Field period;
  private final Field scale;
  private final Field opacity;
  private final Rows layouts = new Rows(this);
  private final Button edit = new Button(Lang.get("react.client.controls.hud.edit"), Glyph.MOVE, this::edit);
  private final Button copy = new Button(Lang.get("react.client.controls.hud.copy"), null, this::duplicate);
  private final Button delete = new Button(Lang.get("react.client.controls.hud.delete"), null, this::delete);
  private final Button reset = new Button(Lang.get("react.client.controls.hud.reset"), null, this::reset);
  private final Button importer = new Button(Lang.get("react.client.controls.hud.import"), null, this::importLayout);
  private final Button exporter = new Button(Lang.get("react.client.controls.hud.export"), null, this::exportLayout);
  private final List<Button> buttons = List.of(copy, delete, reset, importer, exporter);
  private HudConfig listedFrom;
  private String picked;

  HudView(ControlsHost host, HudRenderer renderer) {
    super(host, renderer);
    visible = new Field("visible", Lang.get("react.client.controls.hud.visible"), Field.Kind.BOOL, true, List.of(), "",
        true);
    replace = new Field("replace", Lang.get("react.client.controls.hud.replace"), Field.Kind.BOOL, false, List.of(),
        "", true);
    period = new Field("period", Lang.get("react.client.controls.hud.period"), Field.Kind.INT, HudConfig.MIN_PERIOD_MS,
        List.of(), "", true).range(HudConfig.MIN_PERIOD_MS, HudConfig.MAX_PERIOD_MS, HudConfig.PERIOD_STEP_MS,
        Lang.get("react.client.controls.unit.ms"));
    scale = new Field("scale", Lang.get("react.client.controls.hud.scale"), Field.Kind.DOUBLE, 1.0, List.of(), "",
        true).range(0.25, 4.0, 0.05, "x");
    opacity = new Field("opacity", Lang.get("react.client.controls.hud.opacity"), Field.Kind.INT, 100, List.of(), "",
        true).range(10, 100, 5, "%");
    fields.addAll(List.of(visible, replace, period, scale, opacity));
    edit.primary(true);
    delete.weight(ButtonWeight.DESTRUCTIVE);
    delete.confirm(true);
  }

  @Override
  List<Field> fields() {
    return fields;
  }

  @Override
  void reload(HudConfig config) {
    visible.reload(renderer.visible());
    replace.reload(config.replaceVanilla());
    period.reload(config.hudPeriodMs());
    scale.reload(config.defaultScale());
    opacity.reload(Math.round(config.defaultOpacity() * 100.0));
  }

  @Override
  HudConfig applied(HudConfig config, Field field, String text) {
    if (field == visible) {
      if (Boolean.parseBoolean(text) != renderer.visible()) {
        renderer.toggle();
        visible.draft(text);
        visible.accepted();
        host.undo().push(visible.label(), renderer::toggle);
      }
      return config;
    }
    if (field == replace) {
      return config.withReplaceVanilla(Boolean.parseBoolean(text));
    }
    double number = Double.parseDouble(text);
    if (field == period) {
      return config.withPeriod((int) Math.round(number));
    }
    if (field == scale) {
      return config.withDefaults(number, config.defaultOpacity());
    }
    return config.withDefaults(config.defaultScale(), number / 100.0);
  }

  @Override
  String stageTitle() {
    return Lang.get("react.client.controls.node.hud");
  }

  @Override
  String inspectorTitle() {
    return Lang.get("react.client.controls.hud.layouts");
  }

  @Override
  String inspectorMeta() {
    return Integer.toString(renderer.config().layouts().size());
  }

  @Override
  boolean stageFoot() {
    return true;
  }

  @Override
  boolean inspectorFoot() {
    return true;
  }

  @Override
  void layout() {
    editors.bounds(sx, sy, sw, sh);
    edit.bounds(sx + sw - EDIT_W - Tokens.GRID, sFoot + (Tokens.ROW_CONTROL - Tokens.ROW) / 2, EDIT_W, Tokens.ROW);
    layouts.bounds(ix, iy, iw, ih);
    int extra = 12;
    int each = (iw - Tokens.GRID - extra) / buttons.size();
    int cursor = ix + Tokens.GRID / 2;
    for (Button button : buttons) {
      int width = button == delete ? each + extra : each;
      button.bounds(cursor, iFoot + (Tokens.ROW_CONTROL - Tokens.ROW) / 2, width - 2, Tokens.ROW);
      cursor += width;
    }
  }

  private void list() {
    HudConfig config = renderer.config();
    if (config == listedFrom) {
      return;
    }
    listedFrom = config;
    if (picked == null || config.layout(picked) == null) {
      picked = config.active();
    }
    List<Rows.Row> list = new ArrayList<>();
    for (HudLayout layout : config.layouts()) {
      list.add(Rows.Row.of(layout.name(), layout.name(), Integer.toString(layout.widgets().size()))
          .marked(layout.name().equals(config.active())));
    }
    list.add(Rows.Row.caption("presets", Lang.get("react.client.controls.hud.presets"), ""));
    for (String name : HudPresets.NAMES) {
      list.add(Rows.Row.of(PRESET + name, name, ""));
    }
    layouts.rows(list);
    layouts.select(picked);
    boolean preset = HudPresets.named(picked) != null;
    delete.enabled(config.layouts().size() > 1);
    reset.enabled(preset || config.layout(picked) != null);
  }

  @Override
  void renderStage(UiDraw draw, RenderContext context) {
    renderEditors(draw, context);
    edit.render(draw, context);
  }

  @Override
  void renderInspector(UiDraw draw, RenderContext context) {
    list();
    layouts.render(draw, context);
    for (Button button : buttons) {
      button.render(draw, context);
    }
  }

  private void apply(HudConfig next) {
    HudConfig before = renderer.config();
    renderer.apply(next);
    host.undo().push(Lang.get("react.client.controls.node.hud"), () -> renderer.apply(before));
  }

  private void edit() {
    host.shell().closeConsole();
    renderer.openEditor();
  }

  void duplicate() {
    HudConfig config = renderer.config();
    HudLayout source = config.layout(picked);
    if (source == null) {
      return;
    }
    String name = config.freshName(picked);
    apply(config.withLayout(source.renamed(name)));
    picked = name;
  }

  void delete() {
    apply(renderer.config().withoutLayout(picked));
    picked = renderer.config().active();
  }

  void reset() {
    HudLayout preset = HudPresets.named(picked);
    HudLayout widgets = preset == null ? HudPresets.operator() : preset;
    apply(renderer.config().withLayout(widgets.renamed(picked)));
  }

  void exportLayout() {
    HudLayout layout = renderer.config().layout(picked);
    if (layout != null) {
      ReactClient.host().clipboard(HudConfigCodec.writeLayout(layout));
      host.shell().slip().ok(Lang.get("react.client.controls.hud.copied"));
    }
  }

  void importLayout() {
    try {
      HudLayout layout = HudConfigCodec.readLayout(ReactClient.host().clipboard());
      HudConfig config = renderer.config();
      String name = config.freshName(layout.name());
      apply(config.withLayout(layout.renamed(name)));
      picked = name;
      host.shell().slip().ok(Lang.get("react.client.controls.hud.imported"));
    } catch (HudConfigException exception) {
      host.shell().slip().error(Lang.get("react.client.controls.hud.invalid"));
    }
  }

  String picked() {
    return picked;
  }

  @Override
  public void preview(String id) {
  }

  @Override
  public void commit(String id) {
    if (id.startsWith(PRESET)) {
      String name = id.substring(PRESET.length());
      apply(renderer.config().withLayout(HudPresets.named(name)).withActive(name));
      picked = name;
      return;
    }
    picked = id;
    if (!id.equals(renderer.config().active())) {
      apply(renderer.config().withActive(id));
    }
  }

  @Override
  public void flip(String id, boolean on) {
  }

  @Override
  boolean mouse(UiMouseEvent event) {
    if (edit.mouse(event)) {
      return true;
    }
    for (Button button : buttons) {
      if (button.mouse(event)) {
        return true;
      }
    }
    return layouts.mouse(event) || super.mouse(event);
  }

  @Override
  boolean scroll(double mouseX, double mouseY, double amount) {
    return layouts.scroll(mouseX, mouseY, amount) || super.scroll(mouseX, mouseY, amount);
  }

  @Override
  boolean key(UiKeyEvent event, int pane) {
    if (pane == PANE_INSPECTOR) {
      return delete.key(event) || layouts.key(event);
    }
    return super.key(event, pane);
  }

  @Override
  boolean back() {
    if (delete.confirming()) {
      delete.cancelConfirm();
      return true;
    }
    return super.back();
  }

}
