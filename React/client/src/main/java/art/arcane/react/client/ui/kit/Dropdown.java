package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FieldState;
import art.arcane.react.client.ui.FrameRole;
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

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

/** An enum pick beyond four options: a field showing the choice, opening a list of {@link Tokens#ROW} rows below it. */
public final class Dropdown extends Component {
  private static final int MAX_ROWS = 9;
  private static final int GLYPH = 6;
  private final List<String> options = new ArrayList<>();
  private final IntConsumer onSelect;
  private final TextFit fit = new TextFit();
  private int selected;
  private int hoverRow = -1;
  private boolean open;

  public Dropdown(List<String> options, int selected, IntConsumer onSelect) {
    this.options.addAll(options);
    this.selected = selected;
    this.onSelect = onSelect;
  }

  public void options(List<String> next) {
    options.clear();
    options.addAll(next);
    selected = Math.min(selected, Math.max(0, options.size() - 1));
  }

  public int selected() {
    return selected;
  }

  public void selected(int index) {
    selected = index;
  }

  public boolean isOpen() {
    return open;
  }

  public void close() {
    open = false;
  }

  @Override
  public boolean focusable() {
    return true;
  }

  @Override
  public boolean activate() {
    open = !open;
    hoverRow = selected;
    return true;
  }

  private int listRows() {
    return Math.min(MAX_ROWS, options.size());
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    context.skin().field(draw, x, y, w, h, theme, hovered(context) ? 1.0F : 0.0F,
        open ? FieldState.EDITING : FieldState.REST);
    String current = selected >= 0 && selected < options.size() ? options.get(selected) : Tokens.MISSING;
    String shown = fit.fit(draw, 0, current, Math.max(0, w - 3 * Tokens.GRID - GLYPH), UiFont.BODY, false);
    draw.text(shown, x + Tokens.GRID, Chrome.middle(draw, y, h, UiFont.BODY), theme.text(), UiFont.BODY);
    draw.glyph(open ? Glyph.COLLAPSE : Glyph.EXPAND, x + w - Tokens.GRID - GLYPH, y + (h - GLYPH) / 2, GLYPH,
        theme.sub());
    if (showsFocus()) {
      context.skin().focus(draw, x, y, w, h, theme);
    }
    if (!open) {
      return;
    }
    int top = y + h;
    int rows = listRows();
    context.skin().overlay(draw, x, top, w, rows * Tokens.ROW, theme, FrameRole.POPOVER);
    for (int index = 0; index < rows; index++) {
      int rowY = top + index * Tokens.ROW;
      context.skin().row(draw, x, rowY, w, Tokens.ROW, theme, index == hoverRow ? 1.0F : 0.0F,
          index == selected ? 1.0F : 0.0F, RowState.NORMAL);
      String option = fit.fit(draw, index + 1, options.get(index), w - 2 * Tokens.GRID, UiFont.BODY,
          index == selected);
      draw.text(option, x + Tokens.GRID, Chrome.middle(draw, rowY, Tokens.ROW, UiFont.BODY),
          index == selected ? theme.text() : theme.sub(), UiFont.BODY, index == selected);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    int top = y + h;
    boolean inList = open && event.x() >= x && event.x() < x + w && event.y() >= top
        && event.y() < top + listRows() * Tokens.ROW;
    if (event.action() == UiMouseEvent.Action.MOVE && inList) {
      hoverRow = (int) ((event.y() - top) / Tokens.ROW);
      return true;
    }
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    if (inList) {
      pick((int) ((event.y() - top) / Tokens.ROW));
      return true;
    }
    if (contains(event.x(), event.y())) {
      return activate();
    }
    if (open) {
      open = false;
      return true;
    }
    return false;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!open || !down(event)) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.ESCAPE:
        open = false;
        return true;
      case UiKeys.UP:
        hoverRow = Math.max(0, hoverRow - 1);
        return true;
      case UiKeys.DOWN:
        hoverRow = Math.min(listRows() - 1, hoverRow + 1);
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        pick(hoverRow);
        return true;
      default:
        return false;
    }
  }

  private void pick(int index) {
    open = false;
    if (index >= 0 && index < options.size()) {
      selected = index;
      onSelect.accept(index);
    }
  }
}
