package art.arcane.react.client.hud;

import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiState;

import java.util.ArrayList;
import java.util.List;

/**
 * Skinned buttons, labels and value cells for the HUD screens. Screens rebuild the set when their state changes, not
 * per frame; rendering only draws.
 */
public final class HudControls {
  public static final int HEIGHT = 14;
  private static final int GLYPH = 7;

  private final List<Control> controls = new ArrayList<>();
  private Control pressed;

  public void clear() {
    controls.clear();
    pressed = null;
  }

  public Control button(int x, int y, int w, String label, Glyph glyph, Runnable action) {
    Control control = new Control(x, y, w, HEIGHT, label, glyph, action, Kind.BUTTON);
    controls.add(control);
    return control;
  }

  /** Plain text; {@code muted} draws it in the theme's secondary colour. */
  public Control text(int x, int y, int w, String label, boolean muted) {
    Control control = new Control(x, y, w, HEIGHT, label, null, null, muted ? Kind.LABEL : Kind.VALUE);
    controls.add(control);
    return control;
  }

  /** A button showing a theme's line colour, for the theme chip. */
  public Control chip(int x, int y, int w, String label, int swatchArgb, Runnable action) {
    Control control = button(x, y, w, label, Glyph.THEME, action);
    control.swatch = swatchArgb;
    return control;
  }

  /** Remembers the button under a press; true when there is one. */
  public boolean press(double x, double y) {
    pressed = null;
    for (int index = controls.size() - 1; index >= 0; index--) {
      Control control = controls.get(index);
      if (control.kind == Kind.BUTTON && control.enabled && control.contains(x, y)) {
        pressed = control;
        return true;
      }
    }
    return false;
  }

  /** Runs the pressed button when the release lands on it; true when a press was pending. */
  public boolean release(double x, double y) {
    Control control = pressed;
    pressed = null;
    if (control == null) {
      return false;
    }
    if (control.contains(x, y) && control.action != null) {
      control.action.run();
    }
    return true;
  }

  public void render(UiDraw draw, Skin skin, Theme theme, int mouseX, int mouseY) {
    for (int index = 0; index < controls.size(); index++) {
      Control control = controls.get(index);
      switch (control.kind) {
        case LABEL:
          draw.text(control.label, control.x, control.y + (control.h - UiFont.CAPTION.size()) / 2, theme.sub(),
              UiFont.CAPTION, true);
          break;
        case VALUE:
          int width = draw.textWidth(control.label, UiFont.BODY);
          draw.text(control.label, control.x + (control.w - width) / 2, control.y + (control.h - UiFont.BODY.size()) / 2,
              theme.text(), UiFont.BODY);
          break;
        default:
          skin.button(draw, control.x, control.y, control.w, control.h, theme, control.label, control.glyph,
              state(control, mouseX, mouseY));
          if (control.swatch != 0) {
            draw.fill(control.x + control.w - 7, control.y + 4, control.x + control.w - 3, control.y + control.h - 4,
                control.swatch);
          }
          break;
      }
    }
  }

  /** The width a button needs for {@code label} and an optional glyph. */
  public static int width(UiDraw draw, String label, Glyph glyph) {
    int text = label.isEmpty() ? 0 : draw.textWidth(label, UiFont.BODY);
    return text + (glyph == null ? 0 : GLYPH + (text > 0 ? 4 : 0)) + 10;
  }

  private UiState state(Control control, int mouseX, int mouseY) {
    if (!control.enabled) {
      return UiState.DISABLED;
    }
    if (control == pressed) {
      return UiState.PRESSED;
    }
    if (control.selected) {
      return UiState.SELECTED;
    }
    return control.contains(mouseX, mouseY) ? UiState.HOVER : UiState.IDLE;
  }

  enum Kind {
    BUTTON,
    LABEL,
    VALUE
  }

  /** One placed control. */
  public static final class Control {
    final int x;
    final int y;
    final int w;
    final int h;
    final String label;
    final Glyph glyph;
    final Runnable action;
    final Kind kind;
    boolean selected;
    boolean enabled = true;
    int swatch;

    Control(int x, int y, int w, int h, String label, Glyph glyph, Runnable action, Kind kind) {
      this.x = x;
      this.y = y;
      this.w = w;
      this.h = h;
      this.label = label;
      this.glyph = glyph;
      this.action = action;
      this.kind = kind;
    }

    public Control selected(boolean value) {
      selected = value;
      return this;
    }

    public Control enabled(boolean value) {
      enabled = value;
      return this;
    }

    public boolean contains(double px, double py) {
      return px >= x && py >= y && px < x + w && py < y + h;
    }
  }
}
