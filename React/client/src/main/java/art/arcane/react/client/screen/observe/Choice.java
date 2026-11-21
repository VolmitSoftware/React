package art.arcane.react.client.screen.observe;

import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** A row of skinned buttons with one selected, sized to their labels; it scrolls nothing and wraps nothing. */
final class Choice {
  static final int HEIGHT = 14;
  static final int PAD = 6;

  private final List<String> labels = new ArrayList<>();
  private final List<Glyph> glyphs = new ArrayList<>();
  private final IntConsumer onSelect;
  private int[] offsets = new int[0];
  private int[] widths = new int[0];
  private int selected;
  private int x;
  private int y;
  private int maxW;
  private boolean measured;
  private Style measuredStyle;

  Choice(IntConsumer onSelect) {
    this.onSelect = onSelect;
  }

  /** Replaces the options; the selection stays when still in range. */
  void options(List<String> values, List<Glyph> icons) {
    labels.clear();
    labels.addAll(values);
    glyphs.clear();
    glyphs.addAll(icons);
    selected = Math.min(selected, Math.max(0, labels.size() - 1));
    measured = false;
  }

  void options(List<String> values) {
    List<Glyph> none = new ArrayList<>(values.size());
    for (int index = 0; index < values.size(); index++) {
      none.add(null);
    }
    options(values, none);
  }

  int size() {
    return labels.size();
  }

  int selected() {
    return selected;
  }

  void select(int index) {
    selected = Math.max(0, Math.min(labels.size() - 1, index));
  }

  void bounds(int left, int top, int width) {
    x = left;
    y = top;
    maxW = width;
    measured = false;
  }

  /** The width the buttons take, once rendered. */
  int width() {
    return offsets.length == 0 ? 0 : offsets[offsets.length - 1] + widths[widths.length - 1];
  }

  void render(UiDraw draw, RenderContext context) {
    if (!measured || measuredStyle != context.style()) {
      measuredStyle = context.style();
      measure(draw);
    }
    for (int index = 0; index < labels.size(); index++) {
      if (offsets[index] + widths[index] > maxW) {
        break;
      }
      UiState state = index == selected ? UiState.SELECTED
          : ObserveTab.inside(context.mouseX(), context.mouseY(), x + offsets[index], y, widths[index], HEIGHT)
              ? UiState.HOVER : UiState.IDLE;
      context.skin().button(draw, x + offsets[index], y, widths[index], HEIGHT, context.theme(), labels.get(index),
          glyphs.get(index), state);
    }
  }

  boolean mouse(UiMouseEvent event) {
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    for (int index = 0; index < offsets.length; index++) {
      if (offsets[index] + widths[index] <= maxW
          && ObserveTab.inside(event.x(), event.y(), x + offsets[index], y, widths[index], HEIGHT)) {
        if (index != selected) {
          selected = index;
          onSelect.accept(index);
        }
        return true;
      }
    }
    return false;
  }

  private void measure(UiDraw draw) {
    offsets = new int[labels.size()];
    widths = new int[labels.size()];
    int cursor = 0;
    for (int index = 0; index < labels.size(); index++) {
      int glyphW = glyphs.get(index) == null ? 0 : ObserveTab.ICON;
      int textW = labels.get(index).isEmpty() ? 0 : draw.textWidth(labels.get(index), UiFont.CAPTION, true);
      offsets[index] = cursor;
      widths[index] = 2 * PAD + glyphW + textW + (glyphW > 0 && textW > 0 ? 4 : 0);
      cursor += widths[index] + 2;
    }
    measured = true;
  }
}
