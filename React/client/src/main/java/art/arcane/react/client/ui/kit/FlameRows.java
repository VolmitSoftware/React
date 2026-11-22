package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.function.IntConsumer;

/**
 * Flame graph rows, root on top: each bar spans {@code start..start+width} of the root as fractions 0..1 and takes its
 * owner's series colour. Bars wide enough carry their label. Left and Right step the selection through the bars.
 */
public final class FlameRows extends Component {
  public static final int ROW_H = 12;
  private static final int LABEL_MIN = 18;
  private final TextFit fit = new TextFit();
  private Bars bars = Bars.EMPTY;
  private int count;
  private int selected = -1;
  private IntConsumer onSelect = (int bar) -> {
  };

  public void bars(int n, Bars source) {
    count = Math.max(0, n);
    bars = source;
    if (selected >= count) {
      selected = -1;
    }
  }

  public int selected() {
    return selected;
  }

  public void select(int bar) {
    selected = bar;
  }

  public void onSelect(IntConsumer listener) {
    onSelect = listener;
  }

  @Override
  public boolean focusable() {
    return count > 0;
  }

  /** The bar under a point, or -1. */
  public int barAt(double px, double py) {
    if (!contains(px, py)) {
      return -1;
    }
    int depth = (int) ((py - y) / ROW_H);
    double fraction = (px - x) / Math.max(1, w);
    for (int bar = 0; bar < count; bar++) {
      if (bars.depth(bar) == depth && fraction >= bars.start(bar) && fraction < bars.start(bar) + bars.width(bar)) {
        return bar;
      }
    }
    return -1;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    int hover = hovered(context) ? barAt(context.mouseX(), context.mouseY()) : -1;
    draw.pushScissor(x, y, x + w, y + h);
    for (int bar = 0; bar < count; bar++) {
      int top = y + bars.depth(bar) * ROW_H;
      if (top >= y + h) {
        continue;
      }
      int left = x + Math.round(bars.start(bar) * w);
      int right = x + Math.round((bars.start(bar) + bars.width(bar)) * w);
      if (right - left < 1) {
        continue;
      }
      int rank = bars.rank(bar);
      int colour = rank < Tokens.SERIES_COUNT ? Tokens.series(theme, rank) : Tokens.seriesOther(theme);
      draw.fill(left, top, right - (right - left > 2 ? 1 : 0), top + ROW_H - 1, colour);
      if (bar == selected || bar == hover) {
        Chrome.outline(draw, left, top, right - left, ROW_H - 1, bar == selected ? theme.text() : theme.sub());
      }
      if (right - left >= LABEL_MIN) {
        int ink = rank <= 2 ? Tokens.INK : theme.text();
        String text = fit.fit(draw, bar, bars.label(bar), right - left - 5, UiFont.CAPTION, false);
        draw.text(text, left + 2, Chrome.middle(draw, top, ROW_H - 1, UiFont.CAPTION), ink, UiFont.CAPTION);
      }
    }
    draw.popScissor();
    if (showsFocus()) {
      context.skin().focus(draw, x, y, w, h, theme);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!pressedInside(event)) {
      return false;
    }
    int bar = barAt(event.x(), event.y());
    if (bar >= 0) {
      choose(bar);
    }
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event) || count == 0) {
      return false;
    }
    if (event.key() == UiKeys.LEFT) {
      choose(selected <= 0 ? count - 1 : selected - 1);
      return true;
    }
    if (event.key() == UiKeys.RIGHT) {
      choose(selected < 0 || selected >= count - 1 ? 0 : selected + 1);
      return true;
    }
    return false;
  }

  private void choose(int bar) {
    if (bar != selected) {
      selected = bar;
      onSelect.accept(bar);
    }
  }

  public interface Bars {
    Bars EMPTY = new Bars() {
      @Override
      public int depth(int bar) {
        return 0;
      }

      @Override
      public float start(int bar) {
        return 0.0F;
      }

      @Override
      public float width(int bar) {
        return 0.0F;
      }

      @Override
      public String label(int bar) {
        return "";
      }
    };

    int depth(int bar);

    float start(int bar);

    float width(int bar);

    String label(int bar);

    /** Series rank of the bar's owner, for its colour. */
    default int rank(int bar) {
      return 0;
    }
  }
}
