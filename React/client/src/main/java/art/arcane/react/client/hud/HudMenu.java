package art.arcane.react.client.hud;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FieldState;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A popover list for HUD edit: optional filter field typed into directly, caption and item rows that scroll with the
 * wheel, Up and Down to move and Enter to pick, and an optional foot of buttons with a status line. Rows are set when
 * the menu opens, never per frame.
 */
final class HudMenu extends Component {
  static final int PAD = 4;
  private static final int CAPTION_H = 12;
  private static final int FIELD_H = Tokens.ROW_CONTROL;
  private static final int BUTTON_H = Tokens.ROW;
  private static final int BUTTONS_PER_LINE = 3;

  private final List<Row> rows = new ArrayList<>();
  private final List<Row> visible = new ArrayList<>();
  private final List<Button> buttons = new ArrayList<>();
  private final TextFit fit = new TextFit();
  private final StringBuilder filter = new StringBuilder();
  private boolean filterable;
  private String filterText = "";
  private String status = "";
  private String empty = "";
  private int scroll;
  private int cursor = -1;

  /** One line of the menu; a null action makes it a caption. */
  record Row(String label, String value, boolean selected, Runnable action) {
    boolean caption() {
      return action == null;
    }
  }

  void clear() {
    rows.clear();
    buttons.clear();
    filter.setLength(0);
    filterText = "";
    status = "";
    scroll = 0;
    cursor = -1;
    refilter();
  }

  void filterable(boolean value) {
    filterable = value;
  }

  /** What the list shows when nothing matches. */
  void empty(String text) {
    empty = text;
  }

  void caption(String label) {
    rows.add(new Row(label, "", false, null));
    refilter();
  }

  void item(String label, String value, boolean selected, Runnable action) {
    rows.add(new Row(label, value == null ? "" : value, selected, action));
    refilter();
  }

  Button button(Button button) {
    buttons.add(button);
    return button;
  }

  void status(String text) {
    status = text == null ? "" : text;
  }

  /** The height the menu needs for its rows, at most {@code maxRows} item rows tall. */
  int preferredHeight(int maxRows) {
    int list = 0;
    int shown = 0;
    for (Row row : rows) {
      if (shown >= maxRows) {
        break;
      }
      list += row.caption() ? CAPTION_H : Tokens.ROW;
      shown++;
    }
    return 2 * PAD + (filterable ? FIELD_H + PAD : 0) + Math.max(Tokens.ROW, list) + footHeight();
  }

  private int footHeight() {
    int lines = (buttons.size() + BUTTONS_PER_LINE - 1) / BUTTONS_PER_LINE;
    return (lines > 0 ? PAD + lines * (BUTTON_H + 2) : 0) + (buttons.isEmpty() ? 0 : CAPTION_H);
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    int lines = (buttons.size() + BUTTONS_PER_LINE - 1) / BUTTONS_PER_LINE;
    int top = y + h - PAD - CAPTION_H - lines * (BUTTON_H + 2) + 2;
    int inner = w - 2 * PAD;
    for (int index = 0; index < buttons.size(); index++) {
      int line = index / BUTTONS_PER_LINE;
      int column = index % BUTTONS_PER_LINE;
      int across = Math.min(BUTTONS_PER_LINE, buttons.size() - line * BUTTONS_PER_LINE);
      int cellW = (inner - 2 * (across - 1)) / across;
      int cellX = x + PAD + column * (cellW + 2);
      buttons.get(index).bounds(cellX, top + line * (BUTTON_H + 2), column == across - 1 ? x + PAD + inner - cellX
          : cellW, BUTTON_H);
    }
  }

  private int listTop() {
    return y + PAD + (filterable ? FIELD_H + PAD : 0);
  }

  private int listBottom() {
    return y + h - PAD - footHeight();
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    int inner = w - 2 * PAD;
    if (filterable) {
      context.skin().field(draw, x + PAD, y + PAD, inner, FIELD_H, theme, 0.0F, FieldState.EDITING);
      draw.text(filterText, x + PAD + 4, Chrome.middle(draw, y + PAD, FIELD_H, UiFont.BODY), theme.text(),
          UiFont.BODY);
      int caretX = x + PAD + 5 + draw.textWidth(filterText, UiFont.BODY);
      draw.fill(caretX, y + PAD + 5, caretX + 1, y + PAD + FIELD_H - 5, theme.line());
    }
    int top = listTop();
    int bottom = listBottom();
    if (visible.isEmpty()) {
      draw.text(empty, x + PAD + 4, top + 4, theme.sub(), UiFont.BODY);
    }
    int rowY = top;
    for (int index = scroll; index < visible.size(); index++) {
      Row row = visible.get(index);
      int rowH = row.caption() ? CAPTION_H : Tokens.ROW;
      if (rowY + rowH > bottom) {
        break;
      }
      if (row.caption()) {
        draw.text(row.label().toUpperCase(Locale.ROOT), x + PAD + 4, rowY + 3, theme.sub(), UiFont.CAPTION, true);
      } else {
        boolean over = context.mouseX() >= x + PAD && context.mouseX() < x + w - PAD && context.mouseY() >= rowY
            && context.mouseY() < rowY + rowH;
        float hover = over || index == cursor ? 1.0F : 0.0F;
        context.skin().row(draw, x + PAD, rowY, inner, rowH, theme, hover, row.selected() ? 1.0F : 0.0F,
            RowState.NORMAL);
        int valueW = row.value().isEmpty() ? 0 : draw.textWidth(row.value(), UiFont.BODY) + 6;
        if (valueW > 0) {
          draw.text(row.value(), x + w - PAD - 4 - draw.textWidth(row.value(), UiFont.BODY),
              Chrome.middle(draw, rowY, rowH, UiFont.BODY), theme.sub(), UiFont.BODY);
        }
        draw.text(fit.fit(draw, index, row.label(), inner - 8 - valueW, UiFont.BODY, row.selected()), x + PAD + 4,
            Chrome.middle(draw, rowY, rowH, UiFont.BODY), theme.text(), UiFont.BODY, row.selected());
      }
      rowY += rowH;
    }
    for (Button button : buttons) {
      button.render(draw, context);
    }
    if (!status.isEmpty()) {
      draw.text(status, x + PAD + 4, y + h - PAD - CAPTION_H + 3, theme.sub(), UiFont.CAPTION);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    for (Button button : buttons) {
      if (button.mouse(event)) {
        return true;
      }
    }
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT
        || !contains(event.x(), event.y())) {
      return contains(event.x(), event.y());
    }
    int rowY = listTop();
    for (int index = scroll; index < visible.size(); index++) {
      Row row = visible.get(index);
      int rowH = row.caption() ? CAPTION_H : Tokens.ROW;
      if (rowY + rowH > listBottom()) {
        break;
      }
      if (!row.caption() && event.y() >= rowY && event.y() < rowY + rowH) {
        row.action().run();
        return true;
      }
      rowY += rowH;
    }
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (!contains(mouseX, mouseY)) {
      return false;
    }
    scroll = Math.max(0, Math.min(Math.max(0, visible.size() - 1), scroll + (amount > 0 ? -1 : 1)));
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event)) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.DOWN:
        moveCursor(1);
        return true;
      case UiKeys.UP:
        moveCursor(-1);
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
        if (cursor >= 0 && cursor < visible.size() && !visible.get(cursor).caption()) {
          visible.get(cursor).action().run();
        }
        return true;
      case UiKeys.BACKSPACE:
        if (filterable && filter.length() > 0) {
          filter.setLength(filter.length() - 1);
          refilter();
          return true;
        }
        return false;
      default:
        return false;
    }
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    if (!filterable || Character.isISOControl(codePoint)) {
      return false;
    }
    filter.appendCodePoint(codePoint);
    refilter();
    return true;
  }

  private void moveCursor(int direction) {
    int next = cursor;
    for (int step = 0; step < visible.size(); step++) {
      next = Math.floorMod(next + direction, visible.size());
      if (!visible.get(next).caption()) {
        cursor = next;
        break;
      }
    }
    if (cursor < scroll) {
      scroll = cursor;
    }
  }

  /** Rows whose label starts with the filter come first, then rows containing it anywhere. */
  private void refilter() {
    filterText = filter.toString();
    visible.clear();
    String query = filterText.toLowerCase(Locale.ROOT);
    if (query.isEmpty()) {
      visible.addAll(rows);
    } else {
      for (Row row : rows) {
        if (!row.caption() && row.label().toLowerCase(Locale.ROOT).startsWith(query)) {
          visible.add(row);
        }
      }
      for (Row row : rows) {
        String label = row.label().toLowerCase(Locale.ROOT);
        if (!row.caption() && !label.startsWith(query) && label.contains(query)) {
          visible.add(row);
        }
      }
    }
    scroll = 0;
    cursor = query.isEmpty() ? -1 : 0;
  }
}
