package art.arcane.react.client.ui.kit;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

/**
 * A pressable label with an optional glyph; {@code glyph} may be null. Fires on press. With {@link #confirm} set, the
 * first press turns the button's own slot into CONFIRM and CANCEL halves; a press on CONFIRM fires, anything else
 * cancels.
 */
public final class Button extends Component {
  private static final int GLYPH = 8;
  private static final int GAP = 4;
  private final Runnable action;
  private final Fade hover = new Fade(Tokens.HOVER_MS);
  private final Fade press = new Fade(Tokens.PRESS_MS);
  private final TextFit fit = new TextFit();
  private String label;
  private Glyph glyph;
  private ButtonWeight weight = ButtonWeight.NORMAL;
  private ControlState state = ControlState.NORMAL;
  private boolean pressed;
  private boolean confirmable;
  private boolean confirming;
  private String confirmLabel = "";
  private String cancelLabel = "";

  public Button(String label, Glyph glyph, Runnable action) {
    this.label = label;
    this.glyph = glyph;
    this.action = action;
  }

  public String label() {
    return label;
  }

  public void label(String text) {
    label = text;
  }

  public void glyph(Glyph value) {
    glyph = value;
  }

  public ButtonWeight weight() {
    return weight;
  }

  public void weight(ButtonWeight value) {
    weight = value;
  }

  /** Marks the screen's main action; the same as weight PRIMARY. */
  public void primary(boolean value) {
    weight = value ? ButtonWeight.PRIMARY : ButtonWeight.NORMAL;
  }

  public ControlState state() {
    return state;
  }

  public void state(ControlState value) {
    state = value;
    if (value != ControlState.NORMAL) {
      pressed = false;
      confirming = false;
    }
  }

  public void enabled(boolean value) {
    state(value ? ControlState.NORMAL : ControlState.DISABLED);
  }

  public boolean enabled() {
    return state == ControlState.NORMAL;
  }

  /** Asks for an inline confirmation in the button's own slot before firing. */
  public void confirm(boolean value) {
    confirmable = value;
    confirmLabel = Lang.get("react.client.ui.confirm");
    cancelLabel = Lang.get("react.client.ui.cancel");
    if (!value) {
      confirming = false;
    }
  }

  public boolean confirming() {
    return confirming;
  }

  public void cancelConfirm() {
    confirming = false;
  }

  public boolean pressed() {
    return pressed;
  }

  @Override
  public boolean focusable() {
    return enabled();
  }

  @Override
  public boolean activate() {
    if (!enabled()) {
      return false;
    }
    if (confirmable && !confirming) {
      confirming = true;
      return true;
    }
    confirming = false;
    action.run();
    return true;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    long now = context.nowMs();
    boolean over = enabled() && hovered(context);
    float lift = hover.update(now, over);
    float sink = press.update(now, pressed);
    if (confirming) {
      int half = w / 2;
      context.skin().button(draw, x, y, half, h, theme, ButtonWeight.DESTRUCTIVE, lift, sink, state);
      context.skin().button(draw, x + half, y, w - half, h, theme, ButtonWeight.NORMAL, 0.0F, 0.0F, state);
      content(draw, context, x, half, confirmLabel, null,
          context.skin().buttonInk(theme, ButtonWeight.DESTRUCTIVE, lift, state), sink);
      content(draw, context, x + half, w - half, cancelLabel, null,
          context.skin().buttonInk(theme, ButtonWeight.NORMAL, 0.0F, state), 0.0F);
    } else {
      context.skin().button(draw, x, y, w, h, theme, weight, lift, sink, state);
      int ink = context.skin().buttonInk(theme, weight, lift, state);
      Glyph shownGlyph = weight == ButtonWeight.DESTRUCTIVE && glyph == null ? Glyph.CLOSE : glyph;
      content(draw, context, x, w, label, shownGlyph, ink, sink);
    }
    if (showsFocus()) {
      context.skin().focus(draw, x, y, w, h, theme);
    }
  }

  private void content(UiDraw draw, RenderContext context, int left, int width, String text, Glyph mark, int ink,
      float sink) {
    int offset = sink > 0.5F ? 1 : 0;
    int glyphW = mark == null ? 0 : text.isEmpty() ? GLYPH : GLYPH + GAP;
    String shown = fit.fit(draw, text == confirmLabel ? 1 : text == cancelLabel ? 2 : 0, text,
        Math.max(0, width - 2 * GAP - glyphW), UiFont.BODY, true);
    int textW = draw.textWidth(shown, UiFont.BODY, true);
    int start = left + (width - textW - glyphW) / 2;
    if (mark != null) {
      draw.glyph(mark, start, y + offset + (h - GLYPH) / 2, GLYPH, ink);
    }
    draw.text(shown, start + glyphW, Chrome.middle(draw, y + offset, h, UiFont.BODY), ink, UiFont.BODY, true);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!enabled() || event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    if (event.action() == UiMouseEvent.Action.PRESS) {
      if (!contains(event.x(), event.y())) {
        confirming = false;
        return false;
      }
      pressed = true;
      if (confirming && event.x() >= x + w / 2) {
        confirming = false;
        return true;
      }
      activate();
      return true;
    }
    if (event.action() == UiMouseEvent.Action.RELEASE && pressed) {
      pressed = false;
      return true;
    }
    return event.action() == UiMouseEvent.Action.DRAG && pressed;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (confirming && down(event) && event.key() == UiKeys.ESCAPE) {
      confirming = false;
      return true;
    }
    return false;
  }
}
