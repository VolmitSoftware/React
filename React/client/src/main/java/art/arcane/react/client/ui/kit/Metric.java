package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

/**
 * A label and a value with its unit: the label at the left, the value right-aligned in fixed digit cells so it never
 * shifts, the unit one size down in {@code theme.sub}. A status colour comes with its glyph.
 */
public final class Metric extends Component {
  private static final int GLYPH = 6;
  private final TextFit fit = new TextFit();
  private final NumberTween tween = new NumberTween();
  private String label;
  private String value = Tokens.MISSING;
  private String unit = "";
  private String tooltip = "";
  private int status;
  private int valueCells = 6;

  public Metric(String label) {
    this.label = label == null ? "" : label;
    tween.set(value, Motion.now());
  }

  public void label(String text) {
    label = text == null ? "" : text;
  }

  /** {@code text} preformatted; null or empty shows {@link Tokens#MISSING}. */
  public void value(String text, String unitText) {
    value = text == null || text.isEmpty() ? Tokens.MISSING : text;
    unit = unitText == null ? "" : unitText;
    tween.set(value, Motion.now());
  }


  public String value() {
    return value;
  }

  public void status(int argb) {
    status = argb;
  }

  /** The widest value the metric can print, in characters; the value column keeps that room. */
  public void cells(int count) {
    valueCells = count;
  }

  public void tooltip(String text) {
    tooltip = text == null ? "" : text;
  }

  public String tooltip() {
    return tooltip;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    boolean strong = context.skin().strongValues();
    int unitW = unit.isEmpty() ? 0 : Reserve.text(unit, UiFont.CAPTION) + 2;
    int right = x + w - unitW;
    int textY = Chrome.middle(draw, y, h, UiFont.BODY);
    int length = tween.frame(context.nowMs());
    Digits.draw(draw, tween.chars(), length, right, textY, status != 0 ? status : theme.text(), UiFont.BODY, strong);
    if (!unit.isEmpty()) {
      draw.text(unit, right + 2, Chrome.middle(draw, y, h, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    }
    int valueLeft = right - Reserve.digits(valueCells);
    if (status != 0) {
      Glyph glyph = status == Tokens.BAD ? Glyph.BAD : status == Tokens.WARN ? Glyph.WARN : Glyph.GOOD;
      valueLeft -= GLYPH + 2;
      draw.glyph(glyph, valueLeft, y + (h - GLYPH) / 2, GLYPH, status);
    }
    String shown = fit.fit(draw, 0, label, Math.max(0, valueLeft - x - 2 * Tokens.GRID), UiFont.BODY, false);
    draw.text(shown, x, textY, theme.sub(), UiFont.BODY);
  }
}
