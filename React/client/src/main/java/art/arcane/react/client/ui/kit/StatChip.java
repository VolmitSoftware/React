package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;

/** A label over a value and unit; a missing value shows {@link Tokens#MISSING}. */
public final class StatChip extends Component {
  private final String label;
  private final Glyph glyph;
  private String display = Tokens.MISSING;
  private String suffix = "";
  private int status;

  public StatChip(String label, Glyph glyph) {
    this.label = label;
    this.glyph = glyph;
  }

  /** {@code statusArgb} is 0 or a status colour from {@link Tokens}. */
  public void value(String displayText, String suffixText, int statusArgb) {
    display = displayText;
    suffix = suffixText;
    status = statusArgb;
  }

  public void missing() {
    value(Tokens.MISSING, "", 0);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
