package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Icon;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * Rows from a {@link Cells} source under a caption header, scrolling inside its bounds. Strings are preformatted by the
 * caller when data arrives and handed back as the same instances until it changes. Up, Down, Page and Home/End move
 * the selection while focused.
 */
public final class Table extends Component {
  public static final int GAP = 6;
  public static final int ICON = 9;
  private final List<Column> columns;
  private final String[] titles;
  private final int[] columnX;
  private final int[] columnW;
  private final ScrollArea body = new ScrollArea();
  private final TextFit fit = new TextFit();
  private final Fade hoverFade = new Fade(Tokens.HOVER_MS);
  private Cells cells = Cells.EMPTY;
  private int rows;
  private int selected = -1;
  private int hoverRow = -1;
  private IntConsumer onSelect = (int row) -> {
  };
  private int laidW = -1;

  public Table(List<Column> columns) {
    this.columns = List.copyOf(columns);
    this.titles = new String[this.columns.size()];
    for (int index = 0; index < titles.length; index++) {
      titles[index] = this.columns.get(index).title().toUpperCase(Locale.ROOT);
    }
    this.columnX = new int[titles.length];
    this.columnW = new int[titles.length];
  }

  public List<Column> columns() {
    return columns;
  }

  public void rows(int count, Cells source) {
    rows = Math.max(0, count);
    cells = source;
    if (selected >= rows) {
      selected = rows - 1;
    }
    body.contentHeight(rows * Tokens.ROW);
  }

  public int rows() {
    return rows;
  }

  public int selected() {
    return selected;
  }

  public void select(int row) {
    selected = row;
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
    body.bounds(x, y + Tokens.ROW, w, Math.max(0, h - Tokens.ROW));
    body.contentHeight(rows * Tokens.ROW);
  }

  /**
   * Splits {@code width} between columns: fixed columns take their size, weighted columns share the rest, and
   * {@code gap} separates neighbours. Rounding leftovers go to the last weighted column.
   */
  public static void layout(List<Column> columns, int width, int gap, int[] outX, int[] outW) {
    int count = columns.size();
    int fixed = 0;
    int weights = 0;
    int lastWeighted = -1;
    for (int index = 0; index < count; index++) {
      Column column = columns.get(index);
      if (column.fixed() > 0) {
        fixed += column.fixed();
      } else {
        weights += Math.max(0, column.weight());
        lastWeighted = index;
      }
    }
    int free = Math.max(0, width - fixed - gap * Math.max(0, count - 1));
    int given = 0;
    for (int index = 0; index < count; index++) {
      Column column = columns.get(index);
      if (column.fixed() > 0) {
        outW[index] = column.fixed();
      } else {
        outW[index] = weights == 0 ? 0 : free * Math.max(0, column.weight()) / weights;
        given += outW[index];
      }
    }
    if (lastWeighted >= 0) {
      outW[lastWeighted] += free - given;
    }
    int cursor = 0;
    for (int index = 0; index < count; index++) {
      outX[index] = cursor;
      cursor += outW[index] + gap;
    }
  }

  @Override
  public boolean focusable() {
    return rows > 0;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    int contentW = body.contentWidth();
    if (laidW != contentW) {
      layout(columns, contentW, GAP, columnX, columnW);
      laidW = contentW;
    }
    int captionY = Chrome.middle(draw, y, Tokens.ROW, UiFont.CAPTION);
    for (int column = 0; column < titles.length; column++) {
      String title = fit.fit(draw, column, titles[column], columnW[column], UiFont.CAPTION, true);
      draw.text(title, alignX(draw, column, title, UiFont.CAPTION, true, 0), captionY, theme.sub(), UiFont.CAPTION, true);
    }
    context.skin().divider(draw, x, x + w, y + Tokens.ROW - 1, theme);
    boolean overBody = body.contains(context.mouseX(), context.mouseY()) && context.mouseX() < x + contentW;
    int over = overBody ? (int) ((context.mouseY() - body.y() + body.offset()) / Tokens.ROW) : -1;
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
    int last = Math.min(rows, (body.offset() + body.h()) / Tokens.ROW + 1);
    for (int row = first; row < last; row++) {
      renderRow(draw, theme, row, row * Tokens.ROW, contentW, row == hoverRow ? lift : 0.0F);
    }
    body.end(draw);
    body.render(draw, context);
    if (showsFocus()) {
      Chrome.focusRing(draw, x, y, w, h, theme);
    }
  }

  private void renderRow(UiDraw draw, Theme theme, int row, int top, int contentW, float lift) {
    boolean chosen = row == selected;
    if (chosen) {
      draw.fill(0, top, contentW, top + Tokens.ROW, theme.faint());
    } else if (lift > 0.0F) {
      draw.fill(0, top, contentW, top + Tokens.ROW, Chrome.fade(theme.faint(), 0.6F * lift));
    }
    draw.hairlineH(0, contentW, top + Tokens.ROW - 1, theme.faint());
    int textY = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
    for (int column = 0; column < titles.length; column++) {
      int cellX = columnX[column];
      int room = columnW[column];
      Icon icon = cells.icon(row, column);
      if (icon != null) {
        draw.icon(icon, cellX, top + (Tokens.ROW - ICON) / 2, ICON, theme.sub());
        cellX += ICON + 3;
        room -= ICON + 3;
      }
      String raw = cells.text(row, column);
      String text = fit.fit(draw, titles.length + row * titles.length + column, raw, Math.max(0, room), UiFont.BODY, chosen);
      if (text.isEmpty()) {
        continue;
      }
      int status = cells.status(row, column);
      int ink = status != 0 ? status : column == 0 || chosen ? theme.text() : Motion.mix(theme.sub(), theme.text(), lift);
      int textX = columns.get(column).align() == Align.RIGHT ? cellX + room - draw.textWidth(text, UiFont.BODY, chosen) : cellX;
      draw.text(text, textX, textY, ink, UiFont.BODY, chosen);
    }
  }

  private int alignX(UiDraw draw, int column, String text, UiFont font, boolean strong, int base) {
    int cellX = x + base + columnX[column];
    if (columns.get(column).align() == Align.RIGHT) {
      return cellX + columnW[column] - draw.textWidth(text, font, strong);
    }
    return cellX;
  }

  /** The row under {@code py}, or -1. */
  public int rowAt(double px, double py) {
    if (!body.contains(px, py)) {
      return -1;
    }
    int row = (int) ((py - body.y() + body.offset()) / Tokens.ROW);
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
    if (row >= 0) {
      choose(row);
    }
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return body.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event) || rows == 0) {
      return false;
    }
    int page = Math.max(1, body.h() / Tokens.ROW - 1);
    switch (event.key()) {
      case UiKeys.UP:
        choose(Math.max(0, selected - 1));
        return true;
      case UiKeys.DOWN:
        choose(Math.min(rows - 1, selected + 1));
        return true;
      case UiKeys.PAGE_UP:
        choose(Math.max(0, selected - page));
        return true;
      case UiKeys.PAGE_DOWN:
        choose(Math.min(rows - 1, selected + page));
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

  private void choose(int row) {
    body.reveal(row * Tokens.ROW, (row + 1) * Tokens.ROW);
    if (row != selected) {
      selected = row;
      onSelect.accept(row);
    }
  }

  public enum Align {
    LEFT,
    RIGHT
  }

  /** {@code weight} shares the width left after fixed columns; {@code fixed} is in GUI units, 0 for weighted. */
  public record Column(String title, int weight, int fixed, Align align) {
  }

  public interface Cells {
    Cells EMPTY = (int row, int column) -> "";

    String text(int row, int column);

    /** 0 for the default text colour, else a status colour from {@code Tokens}. */
    default int status(int row, int column) {
      return 0;
    }

    /** An icon before the text, or null. */
    default Icon icon(int row, int column) {
      return null;
    }
  }
}
