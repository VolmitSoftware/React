package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

/** A pressable label with an optional glyph; {@code glyph} may be null. */
public final class Button extends Component {
  private final Runnable action;
  private String label;
  private Glyph glyph;
  private boolean enabled = true;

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
  }

  public boolean enabled() {
    return enabled;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
