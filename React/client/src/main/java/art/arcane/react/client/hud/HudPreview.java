package art.arcane.react.client.hud;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.ui.UiDraw;

/**
 * Draws a live HUD widget inside a rectangle of another surface: the monitor pane, the add popover. One widget per
 * spec is kept and reused while the spec stays the same, so a steady frame allocates nothing.
 */
public final class HudPreview {
  private static HudWidgetSpec cachedSpec;
  private static HudWidget cachedWidget;
  private static HudWidgetType cachedType;
  private static final HudFrame FRAME = new HudFrame();
  private static final Size SIZE = new Size();

  private HudPreview() {
  }

  /** Draws {@code spec} as a widget of {@code type}, fitted into the rectangle and scaled down when it is larger. */
  public static void render(UiDraw draw, HudWidgetType type, HudWidgetSpec spec, int x, int y, int w, int h,
      long nowMs) {
    if (w <= 0 || h <= 0) {
      return;
    }
    HudWidget widget = widget(type, spec);
    HudData data = ReactClient.hud().data();
    if (data == null) {
      return;
    }
    FRAME.set(nowMs, data, spec.placement(), draw.guiScale(), false);
    FRAME.box(w, h, w, h);
    widget.measure(draw, FRAME, SIZE);
    if (SIZE.width <= 0 || SIZE.height <= 0) {
      return;
    }
    float scale = Math.min(1.0F, Math.min(w / (float) SIZE.width, h / (float) SIZE.height));
    draw.pushPose();
    draw.translate(x, y);
    draw.scale(scale);
    widget.render(draw, FRAME, SIZE);
    draw.popPose();
  }

  private static synchronized HudWidget widget(HudWidgetType type, HudWidgetSpec spec) {
    if (cachedWidget == null || !spec.equals(cachedSpec) || type != cachedType) {
      if (cachedWidget != null) {
        cachedWidget.close();
      }
      HudWidgetSpec typed = spec.type() == type ? spec
          : new HudWidgetSpec(spec.key(), type, spec.source(), spec.variant(), spec.placement());
      cachedSpec = spec;
      cachedType = type;
      cachedWidget = type.create(typed);
    }
    return cachedWidget;
  }
}
