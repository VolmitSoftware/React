package art.arcane.react.client.screen.controls;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.ScrollArea;
import art.arcane.react.client.ui.kit.TextFit;
import art.arcane.react.client.ui.kit.Toggle;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A scrolling list of {@link Tokens#ROW} rows: captions, selectable rows with a value cell at the right, and rows
 * that carry their switch. Hover previews, a click commits, a click on the switch flips it. The keyboard cursor
 * moves with Up and Down and previews the same way; Enter or Right commits it and Space flips its switch.
 */
public final class Rows extends Component {
  private static final int SWATCH = 6;
  private static final int BAR_W = 32;

  /** One row; {@code on} null for no switch, {@code swatch} 0 for none, {@code fraction} negative for no bar. */
  public record Row(String id, String label, String meta, Boolean on, boolean caption, int swatch, float fraction,
      boolean marked, boolean pending, int indent) {
    public static Row caption(String id, String label, String meta) {
      return new Row(id, label.toUpperCase(java.util.Locale.ROOT), meta, null, true, 0, -1.0F, false, false, 0);
    }

    public static Row of(String id, String label, String meta) {
      return new Row(id, label, meta, null, false, 0, -1.0F, false, false, 0);
    }

    public Row on(Boolean value, boolean waiting) {
      return new Row(id, label, meta, value, caption, swatch, fraction, marked, waiting, indent);
    }

    public Row swatch(int argb) {
      return new Row(id, label, meta, on, caption, argb, fraction, marked, pending, indent);
    }

    public Row bar(float value) {
      return new Row(id, label, meta, on, caption, swatch, value, marked, pending, indent);
    }

    public Row marked(boolean value) {
      return new Row(id, label, meta, on, caption, swatch, fraction, value, pending, indent);
    }

    public Row indent(int value) {
      return new Row(id, label, meta, on, caption, swatch, fraction, marked, pending, value);
    }
  }

  /** What the list reports. */
  public interface Listener {
    /** The pointer or cursor is on {@code id}; null when it left the list. */
    void preview(String id);

    void commit(String id);

    void flip(String id, boolean on);
  }

  private final List<Row> rows = new ArrayList<>();
  private final ScrollArea scroll = new ScrollArea();
  private final TextFit labels = new TextFit();
  private final TextFit metas = new TextFit();
  private final Listener listener;
  private String selected;
  private boolean revealSelected;
  private int cursor = -1;
  private int hovered = -1;
  private boolean locked;
  private String empty = "";

  public Rows(Listener listener) {
    this.listener = listener;
  }

  /** Replaces the rows; the selection and scroll stay where their ids are. */
  public void rows(List<Row> next) {
    if (next.equals(rows)) {
      return;
    }
    String cursorId = cursor >= 0 && cursor < rows.size() ? rows.get(cursor).id() : null;
    rows.clear();
    rows.addAll(next);
    cursor = cursorId == null ? -1 : indexOf(cursorId);
    scroll.contentHeight(rows.size() * Tokens.ROW);
  }

  public List<Row> rows() {
    return rows;
  }

  /** Selects {@code id}; a new selection scrolls into view at the next frame. */
  public void select(String id) {
    if (!Objects.equals(selected, id)) {
      revealSelected = true;
    }
    selected = id;
  }

  public String selected() {
    return selected;
  }

  /** Switches take no input and draw locked. */
  public void locked(boolean value) {
    locked = value;
  }

  /** The words shown when there are no rows. */
  public void empty(String text) {
    empty = text == null ? "" : text;
  }

  public String cursorId() {
    return cursor >= 0 && cursor < rows.size() ? rows.get(cursor).id() : null;
  }

  public void cursor(String id) {
    cursor = id == null ? -1 : indexOf(id);
    if (cursor >= 0) {
      scroll.reveal(cursor * Tokens.ROW, (cursor + 1) * Tokens.ROW);
    }
  }

  public int indexOf(String id) {
    for (int index = 0; index < rows.size(); index++) {
      if (Objects.equals(rows.get(index).id(), id)) {
        return index;
      }
    }
    return -1;
  }

  /** The row rectangle of {@code id} in screen units, or null when it is scrolled away. */
  public int[] rect(String id) {
    int index = indexOf(id);
    if (index < 0) {
      return null;
    }
    int top = y + index * Tokens.ROW - scroll.offset();
    return top + Tokens.ROW <= y || top >= y + h ? null : new int[] {x, top, w, Tokens.ROW};
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    scroll.bounds(x, y, w, h);
    scroll.contentHeight(rows.size() * Tokens.ROW);
  }

  @Override
  public boolean focusable() {
    return !rows.isEmpty();
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    if (rows.isEmpty()) {
      if (!empty.isEmpty()) {
        draw.text(labels.fit(draw, -1, empty, Math.max(0, w - 2 * Tokens.GRID), UiFont.BODY, false), x + Tokens.GRID,
            Chrome.middle(draw, y, Tokens.ROW, UiFont.BODY), theme.sub(), UiFont.BODY);
      }
      return;
    }
    if (revealSelected && h > 0) {
      revealSelected = false;
      int index = indexOf(selected);
      if (index >= 0) {
        scroll.reveal(index * Tokens.ROW, (index + 1) * Tokens.ROW);
      }
    }
    int over = hovered(context) ? (int) ((context.mouseY() - y + scroll.offset()) / Tokens.ROW) : -1;
    if (over >= rows.size() || over >= 0 && rows.get(over).caption()) {
      over = -1;
    }
    if (over != hovered) {
      hovered = over;
      listener.preview(over >= 0 ? rows.get(over).id() : null);
    }
    int width = scroll.contentWidth();
    scroll.begin(draw);
    for (int index = 0; index < rows.size(); index++) {
      int top = index * Tokens.ROW;
      if (!scroll.visible(top, top + Tokens.ROW)) {
        continue;
      }
      row(draw, context, rows.get(index), index, top, width);
    }
    scroll.end(draw);
    scroll.render(draw, context);
  }

  private void row(UiDraw draw, RenderContext context, Row row, int index, int top, int width) {
    Theme theme = context.theme();
    int textY = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
    if (row.caption()) {
      int captionY = Chrome.middle(draw, top, Tokens.ROW, UiFont.CAPTION);
      int metaW = draw.textWidth(row.meta(), UiFont.CAPTION);
      draw.text(row.meta(), width - Tokens.GRID - metaW, captionY, theme.sub(), UiFont.CAPTION);
      draw.text(labels.fit(draw, index, row.label(), Math.max(0, width - 3 * Tokens.GRID - metaW), UiFont.CAPTION,
          false), Tokens.GRID, captionY, theme.sub(), UiFont.CAPTION);
      return;
    }
    boolean chosen = row.id() != null && row.id().equals(selected);
    boolean off = Boolean.FALSE.equals(row.on());
    context.skin().row(draw, 0, top, width, Tokens.ROW, theme, index == hovered || index == cursor ? 1.0F : 0.0F,
        chosen ? 1.0F : 0.0F, off ? RowState.OFF : row.pending() ? RowState.PENDING : RowState.NORMAL);
    int left = Tokens.GRID + row.indent();
    if (row.swatch() != 0) {
      draw.fill(left, top + (Tokens.ROW - SWATCH) / 2, left + SWATCH, top + (Tokens.ROW + SWATCH) / 2, row.swatch());
      left += SWATCH + Tokens.GRID;
    }
    if (row.marked()) {
      draw.glyph(Glyph.CHECK, left, top + (Tokens.ROW - 6) / 2, 6, theme.line());
      left += 6 + Tokens.GRID;
    }
    int right = width - Tokens.GRID;
    if (row.on() != null) {
      int trackX = right - Toggle.TRACK_W;
      ControlState state = row.pending() ? ControlState.PENDING : locked ? ControlState.DISABLED : ControlState.NORMAL;
      context.skin().toggle(draw, trackX, top + (Tokens.ROW - Toggle.TRACK_H) / 2, Toggle.TRACK_W, Toggle.TRACK_H,
          theme, row.on() ? 1.0F : 0.0F, index == hovered ? 1.0F : 0.0F, state);
      if (locked) {
        draw.glyph(Glyph.LOCK, trackX - 10, top + (Tokens.ROW - 6) / 2, 6, theme.sub());
      }
      right = trackX - Tokens.PAD;
    }
    if (row.fraction() >= 0.0F) {
      int barX = right - BAR_W;
      int barY = top + Tokens.ROW / 2;
      draw.fill(barX, barY, barX + BAR_W, barY + 2, theme.faint());
      draw.fill(barX, barY, barX + Math.round(BAR_W * Math.min(1.0F, row.fraction())), barY + 2, theme.line());
      right = barX - Tokens.GRID;
    }
    int metaRoom = TextFit.numeric(row.meta()) ? right - left : width / 3;
    String meta = metas.fit(draw, index, row.meta(), metaRoom, UiFont.BODY, false);
    int metaW = meta.isEmpty() ? 0 : draw.textWidth(meta, UiFont.BODY);
    if (metaW > 0) {
      draw.text(meta, right - metaW, textY, theme.sub(), UiFont.BODY);
      right -= metaW + Tokens.GRID;
    }
    int ink = off || row.pending() ? theme.sub() : theme.text();
    draw.text(labels.fit(draw, index, row.label(), Math.max(0, right - left), UiFont.BODY, chosen), left, textY, ink,
        UiFont.BODY, chosen);
    if (index == cursor && focusVisible && focused) {
      context.skin().focus(draw, 0, top, width, Tokens.ROW, theme);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (scroll.mouse(event)) {
      return true;
    }
    if (!pressedInside(event)) {
      return false;
    }
    int index = (int) ((event.y() - y + scroll.offset()) / Tokens.ROW);
    if (index < 0 || index >= rows.size() || rows.get(index).caption()) {
      return true;
    }
    Row row = rows.get(index);
    cursor = index;
    if (row.on() != null && event.x() >= x + scroll.contentWidth() - Tokens.GRID - Toggle.TRACK_W - Tokens.GRID) {
      flip(row);
      return true;
    }
    listener.commit(row.id());
    return true;
  }

  private void flip(Row row) {
    if (!locked && !row.pending() && row.on() != null) {
      listener.flip(row.id(), !row.on());
    }
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return scroll.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event) || rows.isEmpty()) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.UP:
        return step(-1);
      case UiKeys.DOWN:
        return step(1);
      case UiKeys.HOME:
        cursor = -1;
        return step(1);
      case UiKeys.END:
        cursor = rows.size();
        return step(-1);
      case UiKeys.PAGE_UP:
      case UiKeys.PAGE_DOWN:
        return scroll.key(event);
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
      case UiKeys.RIGHT: {
        String id = cursorId();
        if (id == null) {
          return false;
        }
        listener.commit(id);
        return true;
      }
      case UiKeys.SPACE:
        if (cursor >= 0 && cursor < rows.size() && rows.get(cursor).on() != null) {
          flip(rows.get(cursor));
          return true;
        }
        return false;
      default:
        return false;
    }
  }

  private boolean step(int direction) {
    int index = cursor < 0 && direction > 0 ? -1 : cursor;
    if (cursor < 0 && direction < 0) {
      index = rows.size();
    }
    for (int next = index + direction; next >= 0 && next < rows.size(); next += direction) {
      if (!rows.get(next).caption()) {
        cursor = next;
        scroll.reveal(next * Tokens.ROW, (next + 1) * Tokens.ROW);
        listener.preview(rows.get(next).id());
        return true;
      }
    }
    return true;
  }

  public void scrollTo(int offset) {
    scroll.scrollTo(offset);
  }
}
