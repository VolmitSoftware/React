package art.arcane.react.client.hud;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.ui.UiDraw;

import java.util.EnumMap;
import java.util.Map;

/**
 * Draws a live HUD widget inside a rectangle of another surface: the monitor pane, the add popover. One widget per type
 * is kept and reused while its spec stays the same, so several previews can share a frame and a steady frame allocates
 * nothing. Empty widgets still show, as in the editor.
 */
public final class HudPreview {
  private static final Map<HudWidgetType, Slot> SLOTS = new EnumMap<>(HudWidgetType.class);

  private HudPreview() {
  }

  /** Draws {@code spec} as a widget of {@code type}, fitted into the rectangle and scaled down when it is larger. */
  public static void render(UiDraw draw, HudWidgetType type, HudWidgetSpec spec, int x, int y, int w, int h,
      long nowMs) {
    HudData data = ReactClient.hud().data();
    if (data != null) {
      render(draw, data, type, spec, x, y, w, h, nowMs);
    }
  }

  static void render(UiDraw draw, HudData data, HudWidgetType type, HudWidgetSpec spec, int x, int y, int w, int h,
      long nowMs) {
    if (w <= 0 || h <= 0) {
      return;
    }
    Slot slot = slot(type, spec);
    slot.frame.set(nowMs, data, spec.placement(), draw.guiScale(), true);
    slot.frame.box(w, h, w, h);
    slot.widget.measure(draw, slot.frame, slot.size);
    if (slot.size.width <= 0 || slot.size.height <= 0) {
      return;
    }
    float scale = Math.min(1.0F, Math.min(w / (float) slot.size.width, h / (float) slot.size.height));
    draw.pushPose();
    draw.translate(x + (w - slot.size.width * scale) / 2.0F, y + (h - slot.size.height * scale) / 2.0F);
    draw.scale(scale);
    slot.widget.render(draw, slot.frame, slot.size);
    draw.popPose();
  }

  private static synchronized Slot slot(HudWidgetType type, HudWidgetSpec spec) {
    Slot slot = SLOTS.get(type);
    if (slot == null || !spec.equals(slot.spec)) {
      if (slot != null) {
        slot.widget.close();
      }
      HudWidgetSpec typed = spec.type() == type ? spec
          : new HudWidgetSpec(spec.key(), type, spec.source(), spec.variant(), spec.placement());
      slot = new Slot(spec, type.create(typed));
      SLOTS.put(type, slot);
    }
    return slot;
  }

  /** One cached preview widget and its reused frame and size. */
  private static final class Slot {
    final HudWidgetSpec spec;
    final HudWidget widget;
    final HudFrame frame = new HudFrame();
    final Size size = new Size();

    Slot(HudWidgetSpec spec, HudWidget widget) {
      this.spec = spec;
      this.widget = widget;
    }
  }
}
