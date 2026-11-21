package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

/** An arc filled to {@code fraction} with a hero value in the middle. */
public final class Gauge extends Component {
  private final String label;
  private float fraction;
  private String display = "";
  private String suffix = "";
  private int status;

  public Gauge(String label) {
    this.label = label;
  }

  public void value(float fill, String displayText, String suffixText, int statusArgb) {
    fraction = Math.max(0.0F, Math.min(1.0F, fill));
    display = displayText;
    suffix = suffixText;
    status = statusArgb;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
