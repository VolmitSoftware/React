package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.hud.HudConfig;
import art.arcane.react.client.hud.HudLayout;
import art.arcane.react.client.hud.HudPresets;
import art.arcane.react.client.hud.HudPreview;
import art.arcane.react.client.hud.HudRenderer;
import art.arcane.react.client.hud.HudWidgetSpec;
import art.arcane.react.client.hud.HudWidgetType;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.Toggle;

import java.util.ArrayList;
import java.util.List;

/** CLIENT > Look: skin, theme and reduced motion, beside a live sample drawn in the chosen skin and theme. */
final class LookView extends ClientView {
  private static final int SAMPLE_H = 96;

  private final List<Field> fields = new ArrayList<>();
  private final Field skin;
  private final Field theme;
  private final Field motion;
  private final String sampleRow = Lang.get("react.client.place.health");
  private final String sampleOff = Lang.get("react.client.place.load");
  private HudWidgetSpec graph;

  LookView(ControlsHost host, HudRenderer renderer) {
    super(host, renderer);
    List<String> skins = new ArrayList<>();
    for (Style style : Style.values()) {
      skins.add(Lang.get("react.client.style." + style.id()));
    }
    List<String> themes = new ArrayList<>();
    for (Theme value : Theme.ALL) {
      themes.add(Lang.get("react.client.theme." + value.id()));
    }
    skin = new Field("skin", Lang.get("react.client.controls.look.skin"), Field.Kind.ENUM, skins.get(0), skins, "",
        true);
    theme = new Field("theme", Lang.get("react.client.controls.look.theme"), Field.Kind.ENUM, themes.get(0), themes,
        "", true);
    motion = new Field("motion", Lang.get("react.client.controls.look.motion"), Field.Kind.BOOL, false, List.of(), "",
        true);
    fields.add(skin);
    fields.add(theme);
    fields.add(motion);
  }

  @Override
  List<Field> fields() {
    return fields;
  }

  @Override
  void reload(HudConfig config) {
    skin.reload(skin.options().get(config.look().style().ordinal()));
    theme.reload(theme.options().get(Math.max(0, Theme.ALL.indexOf(config.look().theme()))));
    motion.reload(config.reducedMotion());
  }

  @Override
  HudConfig applied(HudConfig config, Field field, String text) {
    if (field == skin) {
      int index = skin.options().indexOf(text);
      return index < 0 ? config : config.withLook(new ClientLook(config.look().theme(), Style.values()[index]));
    }
    if (field == theme) {
      int index = theme.options().indexOf(text);
      return index < 0 ? config : config.withLook(new ClientLook(Theme.ALL.get(index), config.look().style()));
    }
    return config.withReducedMotion(Boolean.parseBoolean(text));
  }

  @Override
  String stageTitle() {
    return Lang.get("react.client.controls.node.look");
  }

  @Override
  String inspectorTitle() {
    return Lang.get("react.client.controls.look.sample");
  }

  @Override
  void layout() {
    editors.bounds(sx, sy, sw, sh);
  }

  @Override
  void renderStage(UiDraw draw, RenderContext context) {
    renderEditors(draw, context);
  }

  @Override
  void renderInspector(UiDraw draw, RenderContext context) {
    Theme colours = context.theme();
    int h = Math.min(SAMPLE_H, ih);
    context.skin().frame(draw, ix, iy, iw, h, colours, FrameRole.DIALOG, 1.0F, 0);
    int rowX = ix + Tokens.GRID;
    int rowW = iw - 2 * Tokens.GRID;
    int top = iy + Tokens.GRID;
    context.skin().row(draw, rowX, top, rowW, Tokens.ROW, colours, 0.0F, 1.0F, RowState.NORMAL);
    draw.text(sampleRow, rowX + Tokens.GRID, top + 4, colours.text(), UiFont.BODY, true);
    context.skin().row(draw, rowX, top + Tokens.ROW, rowW, Tokens.ROW, colours, 0.0F, 0.0F, RowState.OFF);
    draw.text(sampleOff, rowX + Tokens.GRID, top + Tokens.ROW + 4, colours.sub(), UiFont.BODY);
    int trackY = top + (Tokens.ROW - Toggle.TRACK_H) / 2;
    context.skin().toggle(draw, rowX + rowW - Toggle.TRACK_W - Tokens.GRID, trackY, Toggle.TRACK_W, Toggle.TRACK_H,
        colours, 1.0F, 0.0F, ControlState.NORMAL);
    context.skin().toggle(draw, rowX + rowW - Toggle.TRACK_W - Tokens.GRID, trackY + Tokens.ROW, Toggle.TRACK_W,
        Toggle.TRACK_H, colours, 0.0F, 0.0F, ControlState.NORMAL);
    int chartY = top + 2 * Tokens.ROW + Tokens.GRID;
    HudPreview.render(draw, HudWidgetType.GRAPH, graph(), rowX, chartY, rowW, iy + h - Tokens.GRID - chartY,
        context.nowMs());
  }

  private HudWidgetSpec graph() {
    if (graph == null) {
      for (HudLayout layout : HudPresets.all()) {
        for (HudWidgetSpec spec : layout.widgets()) {
          if (graph == null && spec.type() == HudWidgetType.GRAPH) {
            graph = spec;
          }
        }
      }
    }
    return graph;
  }
}
