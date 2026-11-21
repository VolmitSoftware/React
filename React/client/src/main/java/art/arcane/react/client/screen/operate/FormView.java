package art.arcane.react.client.screen.operate;

import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;

/** Draws a {@link Form} as label and editor rows, one editor per field kind, and routes typing to the focused field. */
final class FormView {
  static final int FOCUS = 900;
  static final int TOGGLE = 901;
  static final int PREVIOUS = 902;
  static final int NEXT = 903;
  private static final int SCROLL_STEP = 24;

  private final Fitter labels = new Fitter();
  private final Fitter values = new Fitter();
  private final Fitter docs = new Fitter();
  private Form form = Form.EMPTY;
  private int scroll;
  private int contentHeight;
  private int areaX;
  private int areaY;
  private int areaW;
  private int areaH;

  Form form() {
    return form;
  }

  void form(Form value) {
    if (value != form) {
      form = value;
      scroll = 0;
    }
  }

  /** Rows of fields; the bottom line shows the hovered field's doc. */
  void render(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h, boolean editable) {
    areaX = x;
    areaY = y;
    areaW = w;
    areaH = h;
    Theme theme = context.theme();
    Style style = context.style();
    int docH = draw.lineHeight(UiFont.CAPTION) + 4;
    int listH = h - docH;
    int rowH = style == Style.STRIP ? 14 : 16;
    int gap = style == Style.SLAB ? 3 : 0;
    int editorW = Math.min(150, w * 45 / 100);
    int hovered = -1;
    draw.pushScissor(x, y, x + w, y + listH);
    for (int index = 0; index < form.size(); index++) {
      FormField field = form.field(index);
      int ry = y + index * (rowH + gap) - scroll;
      if (ry + rowH < y || ry > y + listH) {
        continue;
      }
      if (Paint.hover(context, x, ry, w, rowH)) {
        hovered = index;
      }
      if (style == Style.SLAB) {
        context.skin().tile(draw, x, ry, w, rowH, theme, 0);
      }
      int pad = style == Style.SLAB ? 4 : 0;
      int ty = Paint.textY(draw, ry, rowH, UiFont.BODY);
      if (field.dirty()) {
        draw.fill(x + pad, ry + rowH / 2 - 2, x + pad + 3, ry + rowH / 2 + 1, theme.line());
      }
      String label = labels.fit(draw, field.label(), w - editorW - 16 - pad, UiFont.BODY, false, style);
      draw.text(label, x + pad + 6, ty, field.dirty() ? theme.line() : theme.text(), UiFont.BODY);
      int editorX = x + w - editorW - pad;
      if (style == Style.WIRE) {
        Paint.leader(draw, theme, x + pad + 10 + draw.textWidth(label, UiFont.BODY, false), editorX - 4,
            ty + draw.lineHeight(UiFont.BODY) - 2);
      }
      editor(draw, context, hits, field, index, editorX, ry + 2, editorW, rowH - 4, editable);
      if (style == Style.STRIP) {
        draw.hairlineH(x, x + w, ry + rowH - 1, theme.faint());
      }
    }
    draw.popScissor();
    contentHeight = form.size() * (rowH + gap);
    context.skin().divider(draw, x, x + w, y + h - docH + 1, theme);
    if (hovered >= 0 && !form.field(hovered).doc().isEmpty()) {
      draw.text(docs.fit(draw, form.field(hovered).doc(), w, UiFont.CAPTION, false, style), x, y + h - docH + 4,
          theme.sub(), UiFont.CAPTION);
    }
  }

  private void editor(UiDraw draw, RenderContext context, Hits hits, FormField field, int index, int x, int y, int w,
                      int h, boolean editable) {
    Theme theme = context.theme();
    boolean enabled = editable && field.editable();
    switch (field.kind()) {
      case BOOL:
        Paint.toggle(draw, context, hits, x + w - Paint.SWITCH_W, y + (h - Paint.SWITCH_H) / 2,
            "true".equals(field.draft()), enabled, TOGGLE, index);
        break;
      case ENUM: {
        int stepW = 12;
        Paint.button(draw, context, hits, x, y, stepW, h, "", Glyph.MINUS, enabled, false, PREVIOUS, index);
        Paint.button(draw, context, hits, x + w - stepW, y, stepW, h, "", Glyph.PLUS, enabled, false, NEXT, index);
        String value = values.fit(draw, field.draft(), w - 2 * stepW - 8, UiFont.BODY, true, context.style());
        int valueW = draw.textWidth(value, UiFont.BODY, true);
        draw.text(value, x + (w - valueW) / 2, Paint.textY(draw, y, h, UiFont.BODY), enabled ? theme.text() : theme.sub(),
            UiFont.BODY, true);
        break;
      }
      case OTHER:
        Paint.rightText(draw, values.fit(draw, field.draft(), w, UiFont.BODY, false, context.style()), x + w,
            Paint.textY(draw, y, h, UiFont.BODY), theme.sub(), UiFont.BODY, false);
        break;
      default:
        Paint.input(draw, context, hits, x, y, w, h, field.draft(), form.focused() == index, field.valid(), enabled,
            values, FOCUS, index);
        break;
    }
  }

  /** Handles this view's hit codes; false for codes it does not own. */
  boolean act(int code, int arg) {
    if (arg < 0 || arg >= form.size()) {
      return code >= FOCUS && code <= NEXT;
    }
    FormField field = form.field(arg);
    switch (code) {
      case FOCUS:
        form.focus(arg);
        return true;
      case TOGGLE:
        form.focus(-1);
        field.toggle();
        return true;
      case PREVIOUS:
        form.focus(-1);
        field.cycle(-1);
        return true;
      case NEXT:
        form.focus(-1);
        field.cycle(1);
        return true;
      default:
        return false;
    }
  }

  /** Clicking outside every editor drops focus. */
  void blur() {
    form.focus(-1);
  }

  boolean key(UiKeyEvent event) {
    FormField field = form.focusedField();
    if (field == null || event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    switch (event.key()) {
      case UiKeys.BACKSPACE:
        field.backspace();
        return true;
      case UiKeys.ENTER:
      case UiKeys.KP_ENTER:
      case UiKeys.ESCAPE:
        form.focus(-1);
        return true;
      case UiKeys.TAB:
        focusNext(event.shift() ? -1 : 1);
        return true;
      default:
        return true;
    }
  }

  boolean character(int codePoint) {
    FormField field = form.focusedField();
    if (field == null) {
      return false;
    }
    field.append(codePoint);
    return true;
  }

  boolean scroll(double mouseX, double mouseY, double amount) {
    if (mouseX < areaX || mouseY < areaY || mouseX >= areaX + areaW || mouseY >= areaY + areaH) {
      return false;
    }
    int max = Math.max(0, contentHeight - areaH + 16);
    scroll = Math.max(0, Math.min(max, scroll - (int) Math.round(amount * SCROLL_STEP)));
    return true;
  }

  private void focusNext(int direction) {
    int size = form.size();
    int start = form.focused();
    for (int step = 1; step <= size; step++) {
      int candidate = Math.floorMod(start + step * direction, size);
      if (form.field(candidate).kind().typed()) {
        form.focus(candidate);
        return;
      }
    }
  }
}
