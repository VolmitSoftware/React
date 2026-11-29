package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.FieldState;
import art.arcane.react.client.ui.Glyph;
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
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Dropdown;
import art.arcane.react.client.ui.kit.ScrollArea;
import art.arcane.react.client.ui.kit.Reserve;
import art.arcane.react.client.ui.kit.Segments;
import art.arcane.react.client.ui.kit.Slider;
import art.arcane.react.client.ui.kit.TextField;
import art.arcane.react.client.ui.kit.TextFit;
import art.arcane.react.client.ui.kit.Toggle;

import java.util.ArrayList;
import java.util.List;

/**
 * One {@link Tokens#ROW_CONTROL} row per field: the label at the left and the editor ending on the right edge, so
 * editors form one column. A switch acts at once; a typed value commits on Enter or when it loses focus and reverts on
 * Escape; numbers also step with the wheel and Up or Down, Shift for ten; an enum is a segmented row up to four
 * options and a dropdown beyond. Read-only values have no box. Pending fields take no input.
 */
public final class Editors extends Component {
  private static final int EDITOR_MIN = 64;
  private static final int EDITOR_MAX = 140;
  private static final int LABEL_MIN = 64;
  private static final int GLYPH = 6;
  private static final int VALUE_W = 44;

  /** What the editors report. */
  public interface Listener {
    /** The player committed {@code text} as the value of {@code field}. */
    void commit(Field field, String text);

    /** A section row was opened. */
    default void open(Field field) {
    }

    /** A language row's button was pressed. */
    default void language(Field field) {
    }
  }

  private final Listener listener;
  private final ScrollArea scroll = new ScrollArea();
  private final TextFit labels = new TextFit();
  private final TextFit values = new TextFit();
  private final List<Editor> editors = new ArrayList<>();
  private final String changeText = Lang.get("react.client.controls.change");
  private List<Field> fields = List.of();
  private boolean locked;
  private int cursor = -1;
  private int editing = -1;

  public Editors(Listener listener) {
    this.listener = listener;
  }

  /** Shows {@code next}; the editors are rebuilt only when the list itself changes. */
  public void fields(List<Field> next) {
    List<Field> shown = next == null ? List.of() : next;
    if (shown == fields) {
      return;
    }
    stopEditing(false);
    fields = shown;
    editors.clear();
    for (Field field : fields) {
      editors.add(new Editor(field));
    }
    cursor = Math.min(cursor, fields.size() - 1);
    scroll.contentHeight(fields.size() * Tokens.ROW_CONTROL);
  }

  public List<Field> fields() {
    return fields;
  }

  /** Editors draw read-only behind a lock. */
  public void locked(boolean value) {
    locked = value;
    if (value) {
      stopEditing(false);
    }
  }

  public boolean editing() {
    return editing >= 0;
  }

  public int height() {
    return fields.size() * Tokens.ROW_CONTROL;
  }

  @Override
  public void bounds(int x, int y, int w, int h) {
    super.bounds(x, y, w, h);
    scroll.bounds(x, y, w, h);
    scroll.contentHeight(fields.size() * Tokens.ROW_CONTROL);
  }

  @Override
  public boolean focusable() {
    return !fields.isEmpty();
  }

  private int editorW() {
    return Math.max(EDITOR_MIN, Math.min(EDITOR_MAX, w * 45 / 100));
  }

  /** Wide enough that no option is cut, when the row leaves {@link #LABEL_MIN} for the field's label. */
  private static int segmentsW(Segments segments, int editorW, int width) {
    int cell = 0;
    for (String label : segments.labels()) {
      cell = Math.max(cell, Reserve.text(label));
    }
    int needed = segments.labels().size() * (cell + 2 * Tokens.GRID);
    return Math.max(editorW, Math.min(needed, width - 2 * Tokens.GRID - LABEL_MIN));
  }

  private void layout() {
    scroll.step(Motion.now());
    int width = scroll.contentWidth();
    int editorW = editorW();
    for (int index = 0; index < editors.size(); index++) {
      Editor editor = editors.get(index);
      int top = y + index * Tokens.ROW_CONTROL - scroll.offset();
      editor.top = top;
      int editorX = x + width - Tokens.GRID - editorW;
      int editorY = top + (Tokens.ROW_CONTROL - Tokens.ROW) / 2;
      if (editor.text != null) {
        editor.text.bounds(editorX, editorY, editorW, Tokens.ROW);
      }
      if (editor.slider != null) {
        int valueW = Math.min(editor.valueW, editorW / 2);
        editor.slider.bounds(editorX + valueW, editorY, editorW - valueW, Tokens.ROW);
      }
      if (editor.segments != null) {
        int segmentsW = segmentsW(editor.segments, editorW, width);
        editor.segments.bounds(x + width - Tokens.GRID - segmentsW, editorY, segmentsW, Tokens.ROW);
      }
      if (editor.dropdown != null) {
        editor.dropdown.bounds(editorX, editorY, editorW, Tokens.ROW);
      }
    }
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    layout();
    Theme theme = context.theme();
    int width = scroll.contentWidth();
    Editor open = null;
    draw.pushScissor(x, y, x + w, y + h);
    for (int index = 0; index < editors.size(); index++) {
      Editor editor = editors.get(index);
      if (editor.top + Tokens.ROW_CONTROL <= y || editor.top >= y + h) {
        continue;
      }
      row(draw, context, editor, index, width);
      if (editor.dropdown != null && editor.dropdown.isOpen()) {
        open = editor;
      }
    }
    draw.popScissor();
    scroll.render(draw, context);
    if (open != null) {
      open.dropdown.render(draw, context);
    }
  }

  private void row(UiDraw draw, RenderContext context, Editor editor, int index, int width) {
    Theme theme = context.theme();
    Field field = editor.field;
    int top = editor.top;
    boolean over = hovered(context) && context.mouseY() >= top && context.mouseY() < top + Tokens.ROW_CONTROL;
    boolean live = !locked && !field.pending() && field.editable();
    context.skin().row(draw, x, top, width, Tokens.ROW_CONTROL, theme, over || index == cursor ? 1.0F : 0.0F, 0.0F,
        field.pending() ? RowState.PENDING : RowState.NORMAL);
    int textY = Chrome.middle(draw, top, Tokens.ROW_CONTROL, UiFont.BODY);
    int editorW = editorW();
    int editorX = x + width - Tokens.GRID - editorW;
    int controlX = editor.segments != null ? editor.segments.x() : editorX;
    int labelRight = field.kind() == Field.Kind.BOOL ? x + width - Tokens.GRID - Toggle.TRACK_W - Tokens.PAD
        : controlX - Tokens.GRID;
    int ink = field.kind() == Field.Kind.BOOL && !"true".equals(field.draft()) ? theme.sub() : theme.text();
    draw.text(labels.fit(draw, index, field.label(), Math.max(0, labelRight - x - Tokens.GRID), UiFont.BODY, false),
        x + Tokens.GRID, textY, ink, UiFont.BODY);
    if (editor.slider != null) {
      if (!editor.slider.dragging()) {
        editor.slider.value(parse(field.draft()));
      }
      editor.slider.enabled(live);
      editor.slider.render(draw, context);
      String shown = field.unit().isEmpty() ? field.draft() : field.draft() + " " + field.unit();
      draw.text(shown, editorX, textY, theme.text(), UiFont.BODY);
      return;
    }
    switch (field.kind()) {
      case BOOL: {
        int trackX = x + width - Tokens.GRID - Toggle.TRACK_W;
        ControlState state = field.pending() ? ControlState.PENDING : live ? ControlState.NORMAL
            : ControlState.DISABLED;
        context.skin().toggle(draw, trackX, top + (Tokens.ROW_CONTROL - Toggle.TRACK_H) / 2, Toggle.TRACK_W,
            Toggle.TRACK_H, theme, "true".equals(field.draft()) ? 1.0F : 0.0F, over ? 1.0F : 0.0F, state);
        break;
      }
      case INT:
      case DOUBLE:
      case STRING:
        if (live || editing == index) {
          editor.text.enabled(true);
          editor.text.render(draw, context);
        } else {
          context.skin().field(draw, editor.text.x(), editor.text.y(), editorW, Tokens.ROW, theme, 0.0F,
              field.pending() || !field.editable() ? FieldState.READ_ONLY : FieldState.REST);
          draw.text(values.fit(draw, index, field.draft(), editorW - 2 * Tokens.GRID, UiFont.BODY, false),
              editor.text.x() + Tokens.GRID, Chrome.middle(draw, editor.text.y(), Tokens.ROW, UiFont.BODY), theme.sub(),
              UiFont.BODY);
        }
        if (!field.valid()) {
          Chrome.outline(draw, editor.text.x(), editor.text.y(), editorW, Tokens.ROW, Tokens.BAD);
          draw.glyph(Glyph.CLOSE, editor.text.x() + editorW - GLYPH - 3, editor.text.y() + (Tokens.ROW - GLYPH) / 2,
              GLYPH, Tokens.BAD);
        }
        break;
      case ENUM:
        if (editor.segments != null) {
          editor.segments.selected(Math.max(0, field.options().indexOf(field.draft())));
          editor.segments.render(draw, context);
        } else {
          editor.dropdown.selected(Math.max(0, field.options().indexOf(field.draft())));
          editor.dropdown.render(draw, context);
        }
        break;
      case SECTION: {
        String count = field.value();
        int glyphX = x + width - Tokens.GRID - 8;
        draw.glyph(Glyph.EXPAND, glyphX, top + (Tokens.ROW_CONTROL - 8) / 2, 8, over ? theme.text() : theme.sub());
        int countW = draw.textWidth(count, UiFont.BODY);
        draw.text(count, glyphX - Tokens.GRID - countW, textY, theme.sub(), UiFont.BODY);
        break;
      }
      case LANGUAGE: {
        int buttonW = draw.textWidth(changeText, UiFont.BODY, true) + 2 * Tokens.GRID;
        int buttonX = x + width - Tokens.GRID - buttonW;
        draw.text(changeText, buttonX + Tokens.GRID, textY, live ? theme.text() : theme.sub(), UiFont.BODY, true);
        draw.hairlineH(buttonX + Tokens.GRID, buttonX + buttonW - Tokens.GRID, textY + UiFont.BODY.size() + 1,
            theme.dim());
        String value = values.fit(draw, index, field.value(), Math.max(0, buttonX - editorX - Tokens.GRID),
            UiFont.BODY, false);
        draw.text(value, buttonX - Tokens.GRID - draw.textWidth(value, UiFont.BODY), textY, theme.text(),
            UiFont.BODY);
        break;
      }
      default: {
        String value = values.fit(draw, index, field.value().isEmpty() ? Tokens.MISSING : field.value(), editorW,
            UiFont.BODY, false);
        draw.text(value, x + width - Tokens.GRID - draw.textWidth(value, UiFont.BODY), textY, theme.sub(),
            UiFont.BODY);
        break;
      }
    }
    if (locked && field.editable()) {
      draw.glyph(Glyph.LOCK, editorX - Tokens.GRID - GLYPH, top + (Tokens.ROW_CONTROL - GLYPH) / 2, GLYPH,
          theme.sub());
    }
    if (index == cursor && focused && focusVisible && editing < 0) {
      context.skin().focus(draw, x, top, width, Tokens.ROW_CONTROL, theme);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    layout();
    for (Editor editor : editors) {
      if (editor.dropdown != null && editor.dropdown.isOpen()) {
        return editor.dropdown.mouse(event);
      }
    }
    if (editing >= 0 && editors.get(editing).text.mouse(event)) {
      return true;
    }
    for (Editor editor : editors) {
      if (editor.slider != null && editor.slider.dragging()) {
        editor.slider.mouse(event);
        if (!editor.slider.dragging()) {
          listener.commit(editor.field, editor.field.draft());
        }
        return true;
      }
    }
    if (scroll.mouse(event)) {
      return true;
    }
    if (event.action() != UiMouseEvent.Action.PRESS || event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    if (!contains(event.x(), event.y())) {
      stopEditing(true);
      return false;
    }
    int index = (int) ((event.y() - y + scroll.offset()) / Tokens.ROW_CONTROL);
    if (index < 0 || index >= editors.size()) {
      stopEditing(true);
      return true;
    }
    cursor = index;
    Editor editor = editors.get(index);
    if (editing >= 0 && editing != index) {
      stopEditing(true);
    }
    if (locked || editor.field.pending()) {
      return true;
    }
    if (editor.slider != null) {
      editor.slider.mouse(event);
      return true;
    }
    switch (editor.field.kind()) {
      case BOOL:
        listener.commit(editor.field, "true".equals(editor.field.draft()) ? "false" : "true");
        return true;
      case INT:
      case DOUBLE:
      case STRING:
        if (editor.text.contains(event.x(), event.y())) {
          startEditing(index);
          editor.text.mouse(event);
        }
        return true;
      case ENUM:
        if (editor.segments != null) {
          return editor.segments.mouse(event);
        }
        return editor.dropdown.mouse(event);
      case SECTION:
        listener.open(editor.field);
        return true;
      case LANGUAGE:
        if (event.x() >= x + scroll.contentWidth() / 2) {
          listener.language(editor.field);
        }
        return true;
      default:
        return true;
    }
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    layout();
    for (Editor editor : editors) {
      if (editor.slider != null && editor.slider.contains(mouseX, mouseY)) {
        if (!locked && !editor.field.pending()) {
          editor.slider.scroll(mouseX, mouseY, amount);
        }
        return true;
      }
    }
    for (int index = 0; index < editors.size(); index++) {
      Editor editor = editors.get(index);
      if (editor.text != null && editor.field.kind().numeric() && editor.text.contains(mouseX, mouseY)) {
        if (!locked && !editor.field.pending()) {
          String next = editor.field.stepped(editor.field.draft(), amount > 0 ? 1 : -1);
          if (editing == index) {
            editor.text.value(next);
            editor.field.draft(next);
          } else {
            listener.commit(editor.field, next);
          }
        }
        return true;
      }
    }
    return scroll.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event)) {
      return editing >= 0;
    }
    for (Editor editor : editors) {
      if (editor.dropdown != null && editor.dropdown.isOpen()) {
        return editor.dropdown.key(event);
      }
    }
    if (editing >= 0) {
      Editor editor = editors.get(editing);
      switch (event.key()) {
        case UiKeys.ENTER:
        case UiKeys.KP_ENTER:
          stopEditing(true);
          return true;
        case UiKeys.ESCAPE:
          stopEditing(false);
          return true;
        case UiKeys.TAB:
          stopEditing(true);
          return false;
        case UiKeys.UP:
        case UiKeys.DOWN:
          if (editor.field.kind().numeric()) {
            int steps = (event.key() == UiKeys.UP ? 1 : -1) * (event.shift() ? 10 : 1);
            String next = editor.field.stepped(editor.text.value(), steps);
            editor.text.value(next);
            editor.field.draft(next);
          }
          return true;
        default:
          editor.text.key(event);
          return true;
      }
    }
    switch (event.key()) {
      case UiKeys.UP:
        if (cursor > 0) {
          cursor--;
          reveal();
          return true;
        }
        return false;
      case UiKeys.DOWN:
        if (cursor < editors.size() - 1) {
          cursor++;
          reveal();
          return true;
        }
        return false;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
      case UiKeys.SPACE:
        return activate(event.key() == UiKeys.SPACE);
      case UiKeys.LEFT:
      case UiKeys.RIGHT: {
        Editor editor = cursor >= 0 ? editors.get(cursor) : null;
        if (editor != null && editor.segments != null && !locked && !editor.field.pending()) {
          return editor.segments.key(event);
        }
        if (editor != null && editor.slider != null && !locked && !editor.field.pending()) {
          editor.slider.nudge(event.key() == UiKeys.RIGHT ? 1 : -1);
          return true;
        }
        return false;
      }
      default:
        return scroll.key(event);
    }
  }

  private void reveal() {
    scroll.reveal(cursor * Tokens.ROW_CONTROL, (cursor + 1) * Tokens.ROW_CONTROL);
  }

  @Override
  public boolean activate() {
    return activate(false);
  }

  private boolean activate(boolean space) {
    if (cursor < 0 || cursor >= editors.size()) {
      cursor = editors.isEmpty() ? -1 : 0;
      return cursor >= 0;
    }
    Editor editor = editors.get(cursor);
    if (locked || editor.field.pending()) {
      return true;
    }
    switch (editor.field.kind()) {
      case BOOL:
        listener.commit(editor.field, "true".equals(editor.field.draft()) ? "false" : "true");
        return true;
      case INT:
      case DOUBLE:
      case STRING:
        if (!space) {
          startEditing(cursor);
        }
        return !space;
      case ENUM:
        if (editor.dropdown != null) {
          editor.dropdown.activate();
        }
        return true;
      case SECTION:
        listener.open(editor.field);
        return true;
      case LANGUAGE:
        listener.language(editor.field);
        return true;
      default:
        return false;
    }
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    if (editing < 0) {
      return false;
    }
    Editor editor = editors.get(editing);
    if (editor.field.accepts(codePoint)) {
      editor.text.character(codePoint, modifiers);
    }
    return true;
  }

  /** Starts typing into field {@code index}, the whole value selected. */
  public void startEditing(int index) {
    if (index < 0 || index >= editors.size() || editors.get(index).text == null || locked
        || editors.get(index).field.pending()) {
      return;
    }
    stopEditing(true);
    editing = index;
    cursor = index;
    Editor editor = editors.get(index);
    editor.text.value(editor.field.draft());
    editor.text.focus(true, true);
    editor.text.caret(0, false);
    editor.text.caret(editor.field.draft().length(), true);
  }

  /** Ends typing: {@code commit} sends a changed valid value, otherwise the draft returns to the server's. */
  public void stopEditing(boolean commit) {
    if (editing < 0 || editing >= editors.size()) {
      editing = -1;
      return;
    }
    Editor editor = editors.get(editing);
    editing = -1;
    editor.text.focus(false, false);
    String text = editor.text.value().strip();
    if (commit && !text.equals(editor.field.value()) && editor.field.valid(text)) {
      listener.commit(editor.field, text);
    } else {
      editor.field.revert();
      editor.text.value(editor.field.draft());
    }
  }

  private static double parse(String text) {
    try {
      return Double.parseDouble(text.strip());
    } catch (NumberFormatException invalid) {
      return 0.0;
    }
  }

  public void cursor(int index) {
    cursor = Math.max(-1, Math.min(index, fields.size() - 1));
  }

  /** Types {@code text} into field {@code key} the way a player would and commits it; false when it cannot. */
  public boolean type(String key, String text) {
    for (int index = 0; index < fields.size(); index++) {
      if (fields.get(index).key().equals(key) && editors.get(index).text != null) {
        startEditing(index);
        if (editing != index) {
          return false;
        }
        TextField field = editors.get(index).text;
        field.caret(0, false);
        field.caret(field.value().length(), true);
        field.replace("");
        text.codePoints().forEach((int codePoint) -> character(codePoint, 0));
        stopEditing(true);
        return true;
      }
    }
    return false;
  }

  /** Presses the editor of {@code key}: a switch flips, an enum takes {@code option}. */
  public boolean press(String key, String option) {
    for (Field field : fields) {
      if (!field.key().equals(key) || locked || field.pending()) {
        continue;
      }
      if (field.kind() == Field.Kind.BOOL) {
        listener.commit(field, "true".equals(field.draft()) ? "false" : "true");
        return true;
      }
      if (field.kind() == Field.Kind.ENUM && option != null && field.options().contains(option)) {
        listener.commit(field, option);
        return true;
      }
    }
    return false;
  }

  private static int valueW(Field field) {
    String unit = field.unit().isEmpty() ? "" : " " + field.unit();
    int widest = 0;
    for (double sample : new double[] {field.min(), field.max(), field.min() + field.step(), field.max() - field.step()}) {
      widest = Math.max(widest, Reserve.text(field.format(sample) + unit));
    }
    return Math.max(VALUE_W, widest + Tokens.GRID);
  }

  /** The editor of one field. */
  private final class Editor {
    private final Field field;
    private final TextField text;
    private final Segments segments;
    private final Dropdown dropdown;
    private final Slider slider;
    /** Room before the slider for the widest value of the range with its unit. */
    private final int valueW;
    private int top;

    private Editor(Field field) {
      this.field = field;
      this.slider = field.ranged() ? new Slider(field.min(), field.max(), field.step(), parse(field.draft()),
          this::slid) : null;
      this.valueW = slider == null ? 0 : valueW(field);
      this.text = field.kind().typed() && slider == null ? new TextField(field.draft(), field::draft) : null;
      if (text != null) {
        text.maxLength(Field.MAX_LENGTH);
      }
      boolean enumKind = field.kind() == Field.Kind.ENUM;
      int selected = Math.max(0, field.options().indexOf(field.draft()));
      this.segments = enumKind && field.options().size() <= 4 && !field.options().isEmpty()
          ? new Segments(field.options(), this::pick) : null;
      this.dropdown = enumKind && segments == null ? new Dropdown(field.options(), selected, this::pick) : null;
      if (segments != null) {
        segments.selected(selected);
      }
    }

    private void slid(double number) {
      String text = field.format(number);
      if (text.equals(field.draft())) {
        return;
      }
      field.draft(text);
      if (!slider.dragging() && !locked) {
        listener.commit(field, text);
      }
    }

    private void pick(int index) {
      if (index >= 0 && index < field.options().size() && !field.options().get(index).equals(field.draft())
          && !locked && !field.pending()) {
        listener.commit(field, field.options().get(index));
      }
    }
  }
}
