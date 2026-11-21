package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * A row of tabs along the top edge; one is selected. Selection eases over {@link Tokens#TAB_MS}. A tab too narrow for its
 * glyph and label drops the glyph, then the label. Left and Right move the selection while the row has focus.
 */
public final class Tabs extends Component {
  private static final int PAD = 6;
  private static final int GLYPH_SPACE = 12;
  private static final byte BOTH = 0;
  private static final byte LABEL = 1;
  private static final byte GLYPH = 2;
  private final List<String> labels;
  private final List<Glyph> glyphs;
  private final Fade[] hover;
  private final Fade[] chosen;
  private final int[] left;
  private final int[] width;
  private final byte[] fitted;
  private IntConsumer onSelect = (int index) -> {
  };
  private int selected;
  private int laidW = -1;
  private Style laidStyle;

  public Tabs(List<String> labels, List<Glyph> glyphs) {
    this.labels = List.copyOf(labels);
    this.glyphs = glyphs.isEmpty() ? List.of() : List.copyOf(glyphs);
    int count = this.labels.size();
    this.hover = new Fade[count];
    this.chosen = new Fade[count];
    for (int index = 0; index < count; index++) {
      hover[index] = new Fade(Tokens.HOVER_MS);
      chosen[index] = new Fade(Tokens.TAB_MS);
    }
    this.left = new int[count];
    this.width = new int[count];
    this.fitted = new byte[count];
    if (count > 0) {
      chosen[0].set(true);
    }
  }

  public int selected() {
    return selected;
  }

  public void select(int index) {
    selected = Math.max(0, Math.min(labels.size() - 1, index));
  }

  public void onSelect(IntConsumer listener) {
    onSelect = listener;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    if (w != this.w) {
      laidW = -1;
    }
    super.bounds(x, y, w, h);
  }

  @Override
  public boolean focusable() {
    return !labels.isEmpty();
  }

  /** The tab under GUI column {@code px}, or -1. */
  public int tabAt(double px) {
    for (int index = 0; index < labels.size(); index++) {
      if (px >= x + left[index] && px < x + left[index] + width[index]) {
        return index;
      }
    }
    return -1;
  }

  /** Left edge and width of tab {@code index} after the last render, relative to the row. */
  public int tabLeft(int index) {
    return left[index];
  }

  public int tabWidth(int index) {
    return width[index];
  }

  private Glyph glyph(int index) {
    return index < glyphs.size() ? glyphs.get(index) : null;
  }

  void layout(UiDraw draw, Skin skin) {
    int count = labels.size();
    if (count == 0) {
      return;
    }
    int gap = skin.tabGap();
    if (skin.tabsFill()) {
      int each = (w - gap * (count - 1)) / count;
      int extra = w - gap * (count - 1) - each * count;
      int cursor = 0;
      for (int index = 0; index < count; index++) {
        int size = each + (index < extra ? 1 : 0);
        left[index] = cursor;
        width[index] = size;
        int text = draw.textWidth(labels.get(index), UiFont.BODY, true) + 2 * PAD;
        fitted[index] = glyph(index) == null || text + GLYPH_SPACE <= size ? BOTH : text <= size ? LABEL : GLYPH;
        cursor += size + gap;
      }
      byte row = BOTH;
      for (int index = 0; index < count; index++) {
        row = (byte) Math.max(row, fitted[index]);
      }
      for (int index = 0; index < count; index++) {
        fitted[index] = glyph(index) == null ? BOTH : row;
      }
      return;
    }
    int cursor = 0;
    for (int index = 0; index < count; index++) {
      int size = draw.textWidth(labels.get(index), UiFont.BODY, true) + (glyph(index) == null ? 0 : GLYPH_SPACE);
      left[index] = cursor;
      width[index] = size;
      fitted[index] = BOTH;
      cursor += size + gap;
    }
    if (cursor - gap > w) {
      int each = Math.max(GLYPH_SPACE, (w - gap * (count - 1)) / count);
      for (int index = 0; index < count; index++) {
        fitted[index] = glyph(index) == null ? BOTH : GLYPH;
        left[index] = index * (each + gap);
        width[index] = each;
      }
    }
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Skin skin = context.skin();
    if (laidW != w || laidStyle != context.style()) {
      layout(draw, skin);
      laidW = w;
      laidStyle = context.style();
    }
    skin.tabRule(draw, x, x + w, y + h, context.theme());
    int over = hovered(context) ? tabAt(context.mouseX()) : -1;
    for (int index = 0; index < labels.size(); index++) {
      float lift = hover[index].update(context.nowMs(), index == over);
      float pick = chosen[index].update(context.nowMs(), index == selected);
      byte fit = fitted[index];
      skin.tab(draw, x + left[index], y, width[index], h, context.theme(), fit == GLYPH ? "" : labels.get(index),
          fit == LABEL ? null : glyph(index), lift, pick, false);
    }
    if (showsFocus() && !labels.isEmpty()) {
      Chrome.focusRing(draw, x + left[selected], y, width[selected], h, context.theme());
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!pressedInside(event)) {
      return false;
    }
    int index = tabAt(event.x());
    if (index >= 0) {
      choose(index);
    }
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event) || labels.isEmpty()) {
      return false;
    }
    if (event.key() == UiKeys.LEFT) {
      choose(Math.floorMod(selected - 1, labels.size()));
      return true;
    }
    if (event.key() == UiKeys.RIGHT) {
      choose((selected + 1) % labels.size());
      return true;
    }
    return false;
  }

  private void choose(int index) {
    if (index != selected) {
      selected = index;
      onSelect.accept(index);
    }
  }
}
