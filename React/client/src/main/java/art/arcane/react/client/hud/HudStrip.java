package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.Segments;
import art.arcane.react.client.ui.kit.Slider;

import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;

/**
 * The inspector strip: one control row under the selected widget, or above it when there is no room below. Source
 * (the sampler list, the map picker, or the monitor's groups), the graph's line or area segments, and continuous
 * opacity and scale sliders. It keeps clear of the widget's handles, the crosshair and the dock.
 */
final class HudStrip {
  static final int H = Tokens.ROW_CONTROL;
  private static final int PAD = 2;
  private static final int GAP = 6;
  private static final int SOURCE_W = 96;
  private static final int SEGMENT_W = 36;
  private static final int SLIDER_W = 64;
  private static final int SLIDER_MIN = 28;
  private static final int VALUE_W = 30;

  final HudRect rect = new HudRect();
  private final Button source;
  private final Segments variant;
  private final Slider opacity;
  private final Slider scale;
  private final String opacityLabel = Lang.get("react.client.hud.edit.opacity").toUpperCase(Locale.ROOT);
  private final String scaleLabel = Lang.get("react.client.hud.edit.scale").toUpperCase(Locale.ROOT);
  private boolean hasSource;
  private boolean hasVariant;
  private boolean labels;
  /** False on screens too narrow for the percent and scale readouts beside the sliders. */
  private boolean readouts;
  private int opacityLabelX;
  private int scaleLabelX;
  private int opacityValueX;
  private int scaleValueX;
  private double shownOpacity = Double.NaN;
  private double shownScale = Double.NaN;
  private String opacityText = "";
  private String scaleText = "";

  HudStrip(Runnable onSource, IntConsumer onVariant, DoubleConsumer onOpacity, DoubleConsumer onScale) {
    source = new Button("", null, onSource);
    variant = new Segments(List.of(Lang.get("react.client.hud.edit.line"), Lang.get("react.client.hud.edit.area")),
        onVariant);
    opacity = new Slider(HudPlacement.MIN_OPACITY, 1.0, 0.0, 1.0, onOpacity);
    scale = new Slider(HudPlacement.MIN_SCALE, HudPlacement.MAX_SCALE, 0.0, 1.0, onScale);
  }

  boolean dragging() {
    return opacity.dragging() || scale.dragging();
  }

  /**
   * Fits the strip to {@code spec} beside {@code guard}, the selected widget with its handles: below it, else above,
   * never on it, and clear of the crosshair and the dock. {@code sourceLabel} is null for widgets with no source.
   */
  void layout(UiDraw draw, HudWidgetSpec spec, HudRect guard, String sourceLabel, int screenW, HudKeepOut keepOut,
      HudRect dock) {
    HudPlacement placement = spec.placement();
    hasSource = sourceLabel != null;
    hasVariant = spec.type() == HudWidgetType.GRAPH;
    if (hasSource) {
      source.label(sourceLabel);
      source.glyph(spec.type() == HudWidgetType.MAP ? Glyph.MAP : spec.type() == HudWidgetType.MONITOR
          ? Glyph.CONFIG : Glyph.EXPAND);
    }
    if (hasVariant) {
      variant.selected(HudWidgetSpec.AREA.equals(spec.variant()) ? 1 : 0);
    }
    if (!opacity.dragging()) {
      opacity.value(placement.opacity());
    }
    if (!scale.dragging()) {
      scale.value(placement.scale());
    }
    values(placement);

    int labelW = Math.max(Reserve.text(opacityLabel, UiFont.CAPTION), Reserve.text(scaleLabel, UiFont.CAPTION)) + 4;
    int fixed = 2 * PAD + (hasSource ? SOURCE_W + GAP : 0) + (hasVariant ? 2 * SEGMENT_W + GAP : 0) + 2 * VALUE_W + GAP;
    int room = screenW - 8;
    labels = fixed + 2 * (labelW + SLIDER_W) <= room;
    int sliderW = SLIDER_W;
    int sourceW = SOURCE_W;
    int segmentW = SEGMENT_W;
    if (!labels) {
      labelW = 0;
      sliderW = Math.max(SLIDER_MIN, Math.min(SLIDER_W, (room - fixed) / 2));
      int over = fixed + 2 * sliderW - room;
      if (over > 0 && hasSource) {
        sourceW = Math.max(48, SOURCE_W - over);
        over -= SOURCE_W - sourceW;
      }
      if (over > 0 && hasVariant) {
        segmentW = Math.max(24, SEGMENT_W - (over + 1) / 2);
        over -= 2 * (SEGMENT_W - segmentW);
      }
      readouts = over <= 0;
    } else {
      readouts = true;
    }
    int valueW = readouts ? VALUE_W : 0;
    int width = 2 * PAD + (hasSource ? sourceW + GAP : 0) + (hasVariant ? 2 * segmentW + GAP : 0)
        + 2 * (labelW + sliderW + valueW) + GAP;
    keepOut.place(width, H, guard, dock, 2, rect);
    int x = rect.x + PAD;
    int y = rect.y + PAD;
    int controlH = H - 2 * PAD;
    if (hasSource) {
      source.bounds(x, y, sourceW, controlH);
      x += sourceW + GAP;
    }
    if (hasVariant) {
      variant.bounds(x, y, 2 * segmentW, controlH);
      x += 2 * segmentW + GAP;
    }
    opacityLabelX = x;
    opacity.bounds(x + labelW, y, sliderW, controlH);
    opacityValueX = x + labelW + sliderW + 4;
    x += labelW + sliderW + valueW + GAP;
    scaleLabelX = x;
    scale.bounds(x + labelW, y, sliderW, controlH);
    scaleValueX = x + labelW + sliderW + 4;
  }

  /** Re-formats the slider readouts only when they change. */
  private void values(HudPlacement placement) {
    if (placement.opacity() != shownOpacity) {
      shownOpacity = placement.opacity();
      opacityText = Math.round(shownOpacity * 100.0) + "%";
    }
    if (placement.scale() != shownScale) {
      shownScale = placement.scale();
      scaleText = String.format(Locale.ROOT, "x%.2f", shownScale);
    }
  }

  void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    context.skin().overlay(draw, rect.x, rect.y, rect.w, rect.h, theme, FrameRole.POPOVER);
    if (hasSource) {
      source.render(draw, context);
    }
    if (hasVariant) {
      variant.render(draw, context);
    }
    opacity.render(draw, context);
    scale.render(draw, context);
    int textY = Chrome.middle(draw, rect.y, rect.h, UiFont.CAPTION);
    if (labels) {
      draw.text(opacityLabel, opacityLabelX, textY, theme.sub(), UiFont.CAPTION, true);
      draw.text(scaleLabel, scaleLabelX, textY, theme.sub(), UiFont.CAPTION, true);
    }
    int valueY = Chrome.middle(draw, rect.y, rect.h, UiFont.BODY);
    if (readouts) {
      draw.text(opacityText, opacityValueX, valueY, theme.text(), UiFont.BODY);
      draw.text(scaleText, scaleValueX, valueY, theme.text(), UiFont.BODY);
    }
  }

  boolean mouse(UiMouseEvent event) {
    if (hasSource && source.mouse(event)) {
      return true;
    }
    if (hasVariant && variant.mouse(event)) {
      return true;
    }
    if (opacity.mouse(event) || scale.mouse(event)) {
      return true;
    }
    return event.action() == UiMouseEvent.Action.PRESS && rect.contains(event.x(), event.y());
  }

  boolean scroll(double mouseX, double mouseY, double amount) {
    return opacity.scroll(mouseX, mouseY, amount) || scale.scroll(mouseX, mouseY, amount);
  }

  /** The strip's controls, for the layout parity scenes. */
  List<Component> components() {
    return hasVariant ? List.of(source, variant, opacity, scale) : hasSource ? List.of(source, opacity, scale)
        : List.of(opacity, scale);
  }
}
