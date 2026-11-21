package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.Locale;

/**
 * A caption label over a value and unit on the skin's tile; a missing value shows {@link Tokens#MISSING}. A status
 * change settles its colour over {@link Tokens#SETTLE_MS}; an optional bar shows a fraction under the value.
 */
public final class StatChip extends Component {
  private static final int GLYPH = 7;
  private static final int INSET = 6;
  private final String label;
  private final Glyph glyph;
  private final TextFit fit = new TextFit();
  private String display = Tokens.MISSING;
  private String suffix = "";
  private int status;
  private int fromStatus;
  private long statusAtMs = Long.MIN_VALUE;
  private float bar = Float.NaN;
  private boolean rendered;

  public StatChip(String label, Glyph glyph) {
    this.label = label.toUpperCase(Locale.ROOT);
    this.glyph = glyph;
  }

  /** {@code statusArgb} is 0 or a status colour from {@link Tokens}. */
  public void value(String displayText, String suffixText, int statusArgb) {
    display = displayText;
    suffix = suffixText;
    if (statusArgb != status) {
      fromStatus = status;
      status = statusArgb;
      statusAtMs = rendered ? Motion.now() : Long.MIN_VALUE;
    }
  }

  public void missing() {
    value(Tokens.MISSING, "", 0);
  }

  /** A fraction 0..1 drawn as a bar under the value; NaN hides it. */
  public void bar(float fraction) {
    bar = Float.isNaN(fraction) ? Float.NaN : Math.max(0.0F, Math.min(1.0F, fraction));
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    rendered = true;
    Theme theme = context.theme();
    Skin skin = context.skin();
    skin.tile(draw, x, y, w, h, theme, status);
    boolean missing = Tokens.MISSING.equals(display);
    int inset = skin.valueFont(h) == UiFont.HERO || context.style() != Style.WIRE ? INSET : 0;
    int left = x + inset;
    int room = w - 2 * inset;
    int top = y + (inset > 0 ? 4 : 0);
    int labelX = left;
    if (glyph != null) {
      draw.glyph(glyph, left, top, GLYPH, theme.sub());
      labelX += GLYPH + 3;
    }
    draw.text(fit.fit(draw, 0, label, Math.max(0, left + room - labelX), UiFont.CAPTION, true), labelX, top, theme.sub(),
        UiFont.CAPTION, true);
    UiFont font = skin.valueFont(h);
    int valueY = top + draw.lineHeight(UiFont.CAPTION) + 2;
    int ink = missing ? Chrome.fade(theme.sub(), 0.7F) : valueColour(theme);
    String shown = fit.fit(draw, 1, display, room, font, font != UiFont.HERO);
    draw.text(shown, left, valueY, ink, font, font != UiFont.HERO);
    if (!missing && !suffix.isEmpty()) {
      int after = left + draw.textWidth(shown, font, font != UiFont.HERO) + 2;
      UiFont unit = font.smaller();
      int unitY = valueY + draw.lineHeight(font) - draw.lineHeight(unit);
      draw.text(fit.fit(draw, 2, suffix, Math.max(0, left + room - after), unit, false), after, unitY, theme.sub(), unit);
    }
    if (!Float.isNaN(bar)) {
      int barY = Math.min(valueY + draw.lineHeight(font) + 3, y + h - 3);
      draw.fill(left, barY, left + room, barY + 2, theme.faint());
      int fillColour = status != 0 ? status : theme.line();
      draw.fill(left, barY, left + Math.round(room * bar), barY + 2, fillColour);
    }
  }

  private int valueColour(Theme theme) {
    int to = status != 0 ? status : theme.text();
    if (statusAtMs == Long.MIN_VALUE) {
      return to;
    }
    float t = Motion.progress(statusAtMs, Tokens.SETTLE_MS);
    if (t >= 1.0F) {
      return to;
    }
    return Motion.mix(fromStatus != 0 ? fromStatus : theme.text(), to, t);
  }
}
