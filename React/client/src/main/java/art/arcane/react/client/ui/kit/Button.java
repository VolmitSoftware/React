package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiState;

/** A pressable label with an optional glyph; {@code glyph} may be null. Fires on release over the button. */
public final class Button extends Component {
  private final Runnable action;
  private final Fade hover = new Fade(Tokens.HOVER_MS);
  private String label;
  private Glyph glyph;
  private boolean enabled = true;
  private boolean primary;
  private boolean pressed;

  public Button(String label, Glyph glyph, Runnable action) {
    this.label = label;
    this.glyph = glyph;
    this.action = action;
  }

  public void label(String text) {
    label = text;
  }

  public void glyph(Glyph value) {
    glyph = value;
  }

  public void enabled(boolean value) {
    enabled = value;
    if (!value) {
      pressed = false;
    }
  }

  public boolean enabled() {
    return enabled;
  }

  /** Marks the screen's main action. */
  public void primary(boolean value) {
    primary = value;
  }

  public boolean pressed() {
    return pressed;
  }

  @Override
  public boolean focusable() {
    return enabled;
  }

  @Override
  public boolean activate() {
    if (!enabled) {
      return false;
    }
    action.run();
    return true;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    boolean over = enabled && hovered(context);
    float lift = hover.update(context.nowMs(), over || showsFocus());
    UiState state = !enabled ? UiState.DISABLED : pressed && over ? UiState.PRESSED : over ? UiState.HOVER
        : showsFocus() ? UiState.FOCUSED : UiState.IDLE;
    context.skin().button(draw, x, y, w, h, context.theme(), label, glyph, state, lift, primary);
    if (showsFocus()) {
      Chrome.focusRing(draw, x, y, w, h, context.theme());
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!enabled || event.button() != 0) {
      return false;
    }
    if (event.action() == UiMouseEvent.Action.PRESS && contains(event.x(), event.y())) {
      pressed = true;
      return true;
    }
    if (event.action() == UiMouseEvent.Action.RELEASE && pressed) {
      pressed = false;
      if (contains(event.x(), event.y())) {
        action.run();
      }
      return true;
    }
    return event.action() == UiMouseEvent.Action.DRAG && pressed;
  }
}
