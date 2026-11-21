package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.function.Consumer;

/**
 * A single-line text input with a caret, a selection, clipboard keys and horizontal scrolling. The caret is solid; it
 * does not blink.
 */
public final class TextField extends Component {
  private static final int INSET = 3;
  private final Consumer<String> onChange;
  private final Fade hover = new Fade(Tokens.HOVER_MS);
  private String value;
  private String placeholder = "";
  private int maxLength = 256;
  private boolean enabled = true;
  private int caret;
  private int anchor;
  private int scroll;
  private boolean selecting;
  private boolean measured;
  private int caretPx;
  private int anchorPx;
  private UiDraw lastDraw;

  public TextField(String value, Consumer<String> onChange) {
    this.value = value;
    this.onChange = onChange;
    this.caret = value.length();
    this.anchor = caret;
  }

  public String value() {
    return value;
  }

  public void value(String next) {
    value = next.length() > maxLength ? next.substring(0, maxLength) : next;
    caret = Math.min(caret, value.length());
    anchor = Math.min(anchor, value.length());
    measured = false;
  }

  /** Faint text shown while the field is empty and unfocused. */
  public void placeholder(String text) {
    placeholder = text;
  }

  public void maxLength(int length) {
    maxLength = length;
  }

  public void focused(boolean next) {
    focus(next, next);
  }

  public void enabled(boolean next) {
    enabled = next;
    if (!next) {
      focus(false, false);
    }
  }

  public int caret() {
    return caret;
  }

  public int selectionStart() {
    return Math.min(caret, anchor);
  }

  public int selectionEnd() {
    return Math.max(caret, anchor);
  }

  /** Places the caret; with {@code extend} the selection keeps its anchor. */
  public void caret(int position, boolean extend) {
    caret = Math.max(0, Math.min(value.length(), position));
    if (!extend) {
      anchor = caret;
    }
    measured = false;
  }

  @Override
  public boolean focusable() {
    return enabled;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    lastDraw = draw;
    Theme theme = context.theme();
    float lift = hover.update(context.nowMs(), enabled && hovered(context));
    int border = !enabled ? theme.faint() : focused ? theme.line() : Motion.mix(theme.dim(), theme.sub(), lift);
    draw.fill(x, y, x + w, y + h, Chrome.fade(theme.faint(), enabled ? 0.6F + 0.4F * lift : 0.3F));
    Chrome.outline(draw, x, y, w, h, border);
    int inner = Math.max(0, w - 2 * INSET);
    if (!measured) {
      caretPx = draw.textWidth(value.substring(0, caret), UiFont.BODY);
      anchorPx = draw.textWidth(value.substring(0, anchor), UiFont.BODY);
      if (caretPx - scroll > inner - 1) {
        scroll = caretPx - inner + 1;
      } else if (caretPx < scroll) {
        scroll = caretPx;
      }
      scroll = Math.max(0, scroll);
      measured = true;
    }
    int textY = Chrome.middle(draw, y, h, UiFont.BODY);
    int left = x + INSET - scroll;
    draw.pushScissor(x + 1, y + 1, x + w - 1, y + h - 1);
    if (value.isEmpty() && !focused) {
      draw.text(placeholder, x + INSET, textY, Chrome.fade(theme.sub(), 0.7F), UiFont.BODY);
    } else {
      if (focused && caret != anchor) {
        int from = Math.min(caretPx, anchorPx);
        int to = Math.max(caretPx, anchorPx);
        draw.fill(left + from, y + 2, left + to, y + h - 2, Tokens.alpha(theme.lineRgb(), 0.28F));
      }
      draw.text(value, left, textY, enabled ? theme.text() : Chrome.fade(theme.sub(), 0.5F), UiFont.BODY);
    }
    if (focused && enabled) {
      draw.fill(left + caretPx, y + 2, left + caretPx + 1, y + h - 2, theme.line());
    }
    draw.popScissor();
    if (showsFocus()) {
      Chrome.focusRing(draw, x, y, w, h, theme);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!enabled || event.button() != 0) {
      return false;
    }
    if (event.action() == UiMouseEvent.Action.PRESS) {
      if (!contains(event.x(), event.y())) {
        return false;
      }
      selecting = true;
      caret(offsetAt(event.x()), (event.modifiers() & UiKeys.MOD_SHIFT) != 0);
      return true;
    }
    if (event.action() == UiMouseEvent.Action.DRAG && selecting) {
      caret(offsetAt(event.x()), true);
      return true;
    }
    if (event.action() == UiMouseEvent.Action.RELEASE && selecting) {
      selecting = false;
      return true;
    }
    return false;
  }

  /** The character offset nearest GUI column {@code px}, measured with the last frame's draw. */
  private int offsetAt(double px) {
    UiDraw metrics = lastDraw;
    if (metrics == null) {
      return value.length();
    }
    double local = px - (x + INSET - scroll);
    int best = 0;
    double bestDistance = Math.abs(local);
    for (int index = 1; index <= value.length(); index++) {
      double distance = Math.abs(local - metrics.textWidth(value.substring(0, index), UiFont.BODY));
      if (distance < bestDistance) {
        bestDistance = distance;
        best = index;
      }
    }
    return best;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!enabled || !focused || !down(event)) {
      return false;
    }
    boolean shift = event.shift();
    boolean control = event.control() || (event.modifiers() & UiKeys.MOD_SUPER) != 0;
    switch (event.key()) {
      case UiKeys.LEFT:
        caret(caret == anchor || shift ? caret - 1 : selectionStart(), shift);
        return true;
      case UiKeys.RIGHT:
        caret(caret == anchor || shift ? caret + 1 : selectionEnd(), shift);
        return true;
      case UiKeys.HOME:
        caret(0, shift);
        return true;
      case UiKeys.END:
        caret(value.length(), shift);
        return true;
      case UiKeys.BACKSPACE:
        if (caret != anchor) {
          replace("");
        } else if (caret > 0) {
          anchor = caret - 1;
          replace("");
        }
        return true;
      case UiKeys.DELETE:
        if (caret != anchor) {
          replace("");
        } else if (caret < value.length()) {
          anchor = caret + 1;
          replace("");
        }
        return true;
      case UiKeys.A:
        if (control) {
          anchor = 0;
          caret(value.length(), true);
          return true;
        }
        return false;
      case UiKeys.C:
        if (control && caret != anchor) {
          ReactClient.host().clipboard(value.substring(selectionStart(), selectionEnd()));
          return true;
        }
        return false;
      case UiKeys.X:
        if (control && caret != anchor) {
          ReactClient.host().clipboard(value.substring(selectionStart(), selectionEnd()));
          replace("");
          return true;
        }
        return false;
      case UiKeys.V:
        if (control) {
          replace(ReactClient.host().clipboard());
          return true;
        }
        return false;
      default:
        return false;
    }
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    if (!enabled || !focused || codePoint < 32 || codePoint == 127) {
      return false;
    }
    replace(new String(Character.toChars(codePoint)));
    return true;
  }

  /** Replaces the selection with {@code text}, cut to fit {@link #maxLength(int)}, and reports the change. */
  public void replace(String text) {
    StringBuilder clean = new StringBuilder(text.length());
    for (int index = 0; index < text.length(); index++) {
      char c = text.charAt(index);
      if (c >= 32 && c != 127) {
        clean.append(c);
      }
    }
    int start = selectionStart();
    int end = selectionEnd();
    int room = maxLength - (value.length() - (end - start));
    String insert = clean.length() > room ? clean.substring(0, Math.max(0, room)) : clean.toString();
    String next = value.substring(0, start) + insert + value.substring(end);
    boolean changed = !next.equals(value);
    value = next;
    caret(start + insert.length(), false);
    if (changed) {
      onChange.accept(value);
    }
  }
}
