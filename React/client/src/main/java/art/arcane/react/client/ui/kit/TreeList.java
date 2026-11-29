package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Icon;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.function.IntConsumer;

/**
 * A flattened tree: the caller supplies visible rows with depths and toggles expansion. Rows hang from their parent on
 * an elbow line. Right expands, Left collapses or climbs to the parent, Enter toggles.
 */
public final class TreeList extends Component {
  public static final int INDENT = 10;
  public static final int GLYPH = 8;
  public static final int VALUE_W = 48;
  public static final int BAR_W = 36;
  private final ScrollArea body = new ScrollArea();
  private final TextFit fit = new TextFit();
  private final Fade hoverFade = new Fade(Tokens.HOVER_MS);
  private Rows source = Rows.EMPTY;
  private int rows;
  private int selected = -1;
  private int hoverRow = -1;
  private IntConsumer onToggle = (int row) -> {
  };
  private IntConsumer onSelect = (int row) -> {
  };

  public void rows(int count, Rows rowSource) {
    rows = Math.max(0, count);
    source = rowSource;
    if (selected >= rows) {
      selected = rows - 1;
    }
    body.contentHeight(rows * Tokens.ROW);
  }

  public int selected() {
    return selected;
  }

  public void select(int row) {
    selected = row;
  }

  public void onToggle(IntConsumer listener) {
    onToggle = listener;
  }

  public void onSelect(IntConsumer listener) {
    onSelect = listener;
  }

  public ScrollArea body() {
    return body;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    body.bounds(x, y, w, h);
    body.contentHeight(rows * Tokens.ROW);
  }

  @Override
  public boolean focusable() {
    return rows > 0;
  }

  /** The left edge of row content at {@code depth}, relative to the list. */
  public static int indent(int depth) {
    return depth * INDENT;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    int contentW = body.contentWidth();
    int over = body.contains(context.mouseX(), context.mouseY()) && context.mouseX() < x + contentW
        ? (int) ((context.mouseY() - y + body.offset()) / Tokens.ROW) : -1;
    if (over >= rows) {
      over = -1;
    }
    if (over != hoverRow) {
      hoverRow = over;
      hoverFade.set(false);
    }
    float lift = hoverFade.update(context.nowMs(), hoverRow >= 0);
    body.begin(draw);
    int first = Math.max(0, body.offset() / Tokens.ROW);
    int last = Math.min(rows, (body.offset() + h) / Tokens.ROW + 1);
    for (int row = first; row < last; row++) {
      renderRow(draw, context, theme, row, contentW, row == hoverRow ? lift : 0.0F);
    }
    body.end(draw);
    body.render(draw, context);
    if (showsFocus()) {
      context.skin().focus(draw, x, y, w, h, theme);
    }
  }

  private void renderRow(UiDraw draw, RenderContext context, Theme theme, int row, int contentW, float lift) {
    int top = row * Tokens.ROW;
    boolean chosen = row == selected;
    context.skin().row(draw, 0, top, contentW, Tokens.ROW, theme, lift, chosen ? 1.0F : 0.0F, RowState.NORMAL);
    int depth = source.depth(row);
    int left = indent(depth);
    int middle = top + Tokens.ROW / 2;
    if (depth > 0) {
      int elbow = left - INDENT / 2 - 1;
      draw.hairlineV(elbow, top, middle, theme.dim());
      draw.hairlineH(elbow, left - 1, middle, theme.dim());
      if (row + 1 < rows && source.depth(row + 1) >= depth) {
        draw.hairlineV(elbow, middle, top + Tokens.ROW, theme.dim());
      }
    }
    if (source.expandable(row)) {
      Glyph glyph = source.expanded(row) ? Glyph.COLLAPSE : Glyph.EXPAND;
      draw.glyph(glyph, left, top + (Tokens.ROW - GLYPH) / 2, GLYPH, Motion.mix(theme.sub(), theme.text(), lift));
    }
    int cursor = left + GLYPH + 2;
    Icon icon = source.icon(row);
    if (icon != null) {
      draw.icon(icon, cursor, top + (Tokens.ROW - Table.ICON) / 2, Table.ICON, theme.sub());
      cursor += Table.ICON + 3;
    }
    String value = source.value(row);
    String shownValue = value == null ? "" : TextFit.numeric(value) ? value
        : fit.fit(draw, row * 2 + 1, value, VALUE_W, UiFont.BODY, false);
    int valueLeft = contentW - Math.max(VALUE_W, shownValue.isEmpty() ? 0 : draw.textWidth(shownValue, UiFont.BODY));
    float share = source.share(row);
    if (share >= 0.0F) {
      int barLeft = valueLeft - BAR_W - 4;
      int barTop = middle - 1;
      draw.fill(barLeft, barTop, barLeft + BAR_W, barTop + 2, theme.faint());
      draw.fill(barLeft, barTop, barLeft + Math.round(BAR_W * Math.min(1.0F, share)), barTop + 2, theme.dim());
      valueLeft = barLeft;
    }
    int textY = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
    String label = fit.fit(draw, row * 2, source.label(row), Math.max(0, valueLeft - cursor - 4), UiFont.BODY, chosen);
    draw.text(label, cursor, textY, theme.text(), UiFont.BODY, chosen);
    if (!shownValue.isEmpty()) {
      int status = source.status(row);
      draw.text(shownValue, contentW - draw.textWidth(shownValue, UiFont.BODY), textY, status != 0 ? status : theme.sub(),
          UiFont.BODY);
    }
  }

  /** The row under the pointer, or -1. */
  public int rowAt(double px, double py) {
    if (!body.contains(px, py)) {
      return -1;
    }
    int row = (int) ((py - y + body.offset()) / Tokens.ROW);
    return row < rows ? row : -1;
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (body.mouse(event)) {
      return true;
    }
    if (!pressedInside(event)) {
      return false;
    }
    int row = rowAt(event.x(), event.y());
    if (row < 0) {
      return true;
    }
    int left = x + indent(source.depth(row));
    if (source.expandable(row) && event.x() >= left - 2 && event.x() < left + GLYPH + 2) {
      onToggle.accept(row);
    }
    choose(row);
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return body.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean activate() {
    if (selected >= 0 && source.expandable(selected)) {
      onToggle.accept(selected);
      return true;
    }
    return false;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event) || rows == 0) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.UP:
        choose(Math.max(0, selected - 1));
        return true;
      case UiKeys.DOWN:
        choose(Math.min(rows - 1, selected + 1));
        return true;
      case UiKeys.RIGHT:
        if (selected >= 0 && source.expandable(selected) && !source.expanded(selected)) {
          onToggle.accept(selected);
        } else if (selected + 1 < rows && selected >= 0 && source.depth(selected + 1) > source.depth(selected)) {
          choose(selected + 1);
        }
        return true;
      case UiKeys.LEFT:
        if (selected >= 0 && source.expandable(selected) && source.expanded(selected)) {
          onToggle.accept(selected);
        } else {
          choose(parent(selected));
        }
        return true;
      case UiKeys.HOME:
        choose(0);
        return true;
      case UiKeys.END:
        choose(rows - 1);
        return true;
      default:
        return false;
    }
  }

  /** The nearest row above {@code row} with a smaller depth, or {@code row} when it is a root. */
  public int parent(int row) {
    if (row <= 0) {
      return Math.max(0, row);
    }
    int depth = source.depth(row);
    for (int index = row - 1; index >= 0; index--) {
      if (source.depth(index) < depth) {
        return index;
      }
    }
    return row;
  }

  private void choose(int row) {
    body.reveal(row * Tokens.ROW, (row + 1) * Tokens.ROW);
    if (row != selected) {
      selected = row;
      onSelect.accept(row);
    }
  }

  public interface Rows {
    Rows EMPTY = new Rows() {
      @Override
      public int depth(int row) {
        return 0;
      }

      @Override
      public String label(int row) {
        return "";
      }
    };

    int depth(int row);

    String label(int row);

    default String value(int row) {
      return "";
    }

    /** Fraction 0..1 drawn as a bar behind the value, or negative for none. */
    default float share(int row) {
      return -1.0F;
    }

    default boolean expandable(int row) {
      return false;
    }

    default boolean expanded(int row) {
      return false;
    }

    default Icon icon(int row) {
      return null;
    }

    /** 0 for the default value colour, else a status colour from {@code Tokens}. */
    default int status(int row) {
      return 0;
    }
  }
}
