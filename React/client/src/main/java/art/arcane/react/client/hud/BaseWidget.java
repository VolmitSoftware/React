package art.arcane.react.client.hud;

import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

/** Shared drawing for widgets: values with units, missing values, right-aligned text and trimmed labels. */
abstract class BaseWidget implements HudWidget {
  protected final HudWidgetSpec spec;

  BaseWidget(HudWidgetSpec spec) {
    this.spec = spec;
  }

  @Override
  public String id() {
    return spec.type().id();
  }

  /** The widget's width: the placement's when set, else {@code natural}. */
  protected int width(HudFrame frame, int natural) {
    double width = frame.placement() == null ? 0.0 : frame.placement().width();
    return width > 0.0 ? (int) Math.round(width) : natural;
  }

  /**
   * Draws a sample's display in {@code font} and its suffix one size down, bottoms aligned; a missing sample draws
   * {@link Tokens#MISSING} faint. Returns the drawn width.
   */
  protected static int value(UiDraw draw, Theme theme, HudFeed.Sample sample, int x, int y, UiFont font,
      boolean strong, int argb) {
    return value(draw, theme, sample, x, y, font, strong, argb, unit(font));
  }

  protected static int value(UiDraw draw, Theme theme, HudFeed.Sample sample, int x, int y, UiFont font,
      boolean strong, int argb, UiFont unit) {
    return value(draw, theme, sample, x, y, font, strong, argb, unit, null);
  }

  /** As above, leaving out the suffix when it only repeats {@code label}. */
  protected static int value(UiDraw draw, Theme theme, HudFeed.Sample sample, int x, int y, UiFont font,
      boolean strong, int argb, UiFont unit, String label) {
    if (!sample.available) {
      draw.text(Tokens.MISSING, x, y, theme.dim(), font, strong);
      return draw.textWidth(Tokens.MISSING, font, strong);
    }
    draw.text(sample.display, x, y, argb, font, strong);
    int width = draw.textWidth(sample.display, font, strong);
    if (sample.suffix == null || sample.suffix.isEmpty() || sample.suffix.equalsIgnoreCase(label)) {
      return width;
    }
    int gap = Math.max(1, font.size() / 6);
    draw.text(sample.suffix, x + width + gap, y + font.size() - unit.size(), theme.sub(), unit);
    return width + gap + draw.textWidth(sample.suffix, unit);
  }

  protected static int valueWidth(UiDraw draw, HudFeed.Sample sample, UiFont font, boolean strong) {
    return valueWidth(draw, sample, font, strong, unit(font));
  }

  protected static int valueWidth(UiDraw draw, HudFeed.Sample sample, UiFont font, boolean strong, UiFont unit) {
    return valueWidth(draw, sample, font, strong, unit, null);
  }

  protected static int valueWidth(UiDraw draw, HudFeed.Sample sample, UiFont font, boolean strong, UiFont unit,
      String label) {
    if (!sample.available) {
      return draw.textWidth(Tokens.MISSING, font, strong);
    }
    int width = draw.textWidth(sample.display, font, strong);
    if (sample.suffix == null || sample.suffix.isEmpty() || sample.suffix.equalsIgnoreCase(label)) {
      return width;
    }
    return width + Math.max(1, font.size() / 6) + draw.textWidth(sample.suffix, unit);
  }

  /** One size down; {@link UiFont#smaller()} clones the values array, which the HUD must not do per frame. */
  protected static UiFont unit(UiFont font) {
    switch (font) {
      case HERO:
        return UiFont.TITLE;
      case TITLE:
        return UiFont.BODY;
      default:
        return UiFont.CAPTION;
    }
  }

  protected static void right(UiDraw draw, String text, int rightX, int y, int argb, UiFont font, boolean strong) {
    draw.text(text, rightX - draw.textWidth(text, font, strong), y, argb, font, strong);
  }

  /** {@code argb} unless it is 0, then {@code fallback}. */
  protected static int or(int argb, int fallback) {
    return argb == 0 ? fallback : argb;
  }

  /** {@code text} cut with an ellipsis to fit {@code width}; allocates, so cache the result. */
  protected static String fit(UiDraw draw, String text, int width, UiFont font, boolean strong) {
    if (draw.textWidth(text, font, strong) <= width) {
      return text;
    }
    String ellipsis = "...";
    int end = text.length();
    while (end > 0 && draw.textWidth(text.substring(0, end) + ellipsis, font, strong) > width) {
      end--;
    }
    return text.substring(0, end) + ellipsis;
  }

  /** A dashed horizontal line, {@code dash} on and {@code gap} off. */
  protected static void dashed(UiDraw draw, int x0, int x1, int y, int dash, int gap, int argb) {
    for (int x = x0; x < x1; x += dash + gap) {
      draw.hairlineH(x, Math.min(x1, x + dash), y, argb);
    }
  }
}
