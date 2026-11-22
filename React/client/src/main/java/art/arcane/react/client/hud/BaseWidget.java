package art.arcane.react.client.hud;

import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared drawing for widgets: the skin frame with its status flash, values with units, missing values, right-aligned
 * text and trimmed labels.
 */
abstract class BaseWidget implements HudWidget {
  protected final HudWidgetSpec spec;
  private int flashStatus;
  private boolean flashSeen;
  private long flashAtMs = Long.MIN_VALUE;

  BaseWidget(HudWidgetSpec spec) {
    this.spec = spec;
  }

  @Override
  public String id() {
    return spec.type().id();
  }

  /**
   * The frame's box where it sets one, else the widget's own size; never under {@link #minimum}, and within the screen
   * unless the minimum does not fit. The skin plays no part, so a box takes the same form in every skin.
   */
  @Override
  public void measure(UiDraw draw, HudFrame frame, Size out) {
    minimum(out);
    int minW = out.width;
    int minH = out.height;
    int w = within(frame.boxW() > 0 ? frame.boxW() : naturalWidth(draw, frame), minW, frame.maxW());
    int h = within(frame.boxH() > 0 ? frame.boxH() : naturalHeight(draw, frame, w), minH, frame.maxH());
    out.set(w, h);
  }

  /** The width the widget takes when the placement leaves it open. */
  protected abstract int naturalWidth(UiDraw draw, HudFrame frame);

  /** The height the widget takes at {@code width} when the placement leaves it open. */
  protected abstract int naturalHeight(UiDraw draw, HudFrame frame, int width);

  private static int within(int value, int min, int max) {
    return Math.max(min, Math.min(max, value));
  }

  /** The skin's HUD frame, its accent edge flashing once when {@code status} crosses to a new colour. */
  protected void frame(UiDraw draw, HudFrame frame, int w, int h, int status) {
    frame.look().style().skin().frame(draw, 0, 0, w, h, frame.theme(), FrameRole.HUD, 1.0F, flash(frame, status));
  }

  /**
   * {@code status} for {@link Tokens#PULSE_MS} after it changes to a non-zero colour, else 0; nothing under reduced
   * motion, and nothing for the first reading.
   */
  protected int flash(HudFrame frame, int status) {
    if (status != flashStatus) {
      if (flashSeen && status != 0 && !Motion.reduced()) {
        flashAtMs = frame.nowMs();
      }
      flashStatus = status;
      flashSeen = true;
    }
    return flashAtMs != Long.MIN_VALUE && frame.nowMs() - flashAtMs < Tokens.PULSE_MS ? status : 0;
  }

  /**
   * Draws sampler {@code id}'s value in {@code font} with its unit one size down, bottoms aligned; a missing value
   * draws {@link Tokens#MISSING} dim. A unit that only repeats the label is left out. Returns the drawn width.
   */
  protected static int value(UiDraw draw, HudFrame frame, String id, int x, int y, UiFont font, int argb) {
    HudData data = frame.data();
    HudFeed.Sample sample = data.sample(id);
    boolean strong = frame.look().style().skin().strongValues();
    Theme theme = frame.theme();
    if (!sample.available) {
      draw.text(Tokens.MISSING, x, y, theme.dim(), font, strong);
      return draw.textWidth(Tokens.MISSING, font, strong);
    }
    draw.text(sample.display, x, y, argb, font, strong);
    int width = draw.textWidth(sample.display, font, strong);
    String unit = data.unit(id);
    if (unit.isEmpty() || unit.equalsIgnoreCase(data.label(id))) {
      return width;
    }
    UiFont small = unit(font);
    int gap = Math.max(1, font.size() / 6);
    draw.text(unit, x + width + gap, y + font.size() - small.size(), theme.sub(), small);
    return width + gap + draw.textWidth(unit, small);
  }

  /** Size of the status glyph that goes with every status colour. */
  protected static final int GLYPH = 7;

  /** The glyph for a status colour, so the colour never carries the meaning alone; null for no status. */
  protected static Glyph statusGlyph(int status) {
    int rgb = status & 0xFFFFFF;
    if (status == 0) {
      return null;
    }
    if (rgb == (Tokens.GOOD & 0xFFFFFF)) {
      return Glyph.GOOD;
    }
    return rgb == (Tokens.WARN & 0xFFFFFF) ? Glyph.WARN : Glyph.BAD;
  }

  /** Draws the status glyph for {@code status} at {@code x}, {@code y}; returns the width taken, 0 for no status. */
  protected static int statusMark(UiDraw draw, int status, int x, int y) {
    Glyph glyph = statusGlyph(status);
    if (glyph == null) {
      return 0;
    }
    draw.glyph(glyph, x, y, GLYPH, status);
    return GLYPH + 3;
  }

  /** The width {@link #value} draws. */
  protected static int valueWidth(UiDraw draw, HudFrame frame, String id, UiFont font) {
    HudData data = frame.data();
    HudFeed.Sample sample = data.sample(id);
    boolean strong = frame.look().style().skin().strongValues();
    if (!sample.available) {
      return draw.textWidth(Tokens.MISSING, font, strong);
    }
    int width = draw.textWidth(sample.display, font, strong);
    String unit = data.unit(id);
    if (unit.isEmpty() || unit.equalsIgnoreCase(data.label(id))) {
      return width;
    }
    return width + Math.max(1, font.size() / 6) + draw.textWidth(unit, unit(font));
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

  /** {@code text} broken at spaces into lines no wider than {@code width}; allocates, so cache the result. */
  protected static List<String> wrap(UiDraw draw, String text, int width, UiFont font) {
    List<String> lines = new ArrayList<>();
    String line = "";
    for (String word : text.split(" ")) {
      if (word.isEmpty()) {
        continue;
      }
      if (line.isEmpty()) {
        line = fit(draw, word, width, font, false);
      } else if (draw.textWidth(line + " " + word, font) > width) {
        lines.add(line);
        line = fit(draw, word, width, font, false);
      } else {
        line = line + " " + word;
      }
    }
    if (!line.isEmpty()) {
      lines.add(line);
    }
    return lines;
  }

  /** A dashed horizontal line, {@code dash} on and {@code gap} off. */
  protected static void dashed(UiDraw draw, int x0, int x1, int y, int dash, int gap, int argb) {
    for (int x = x0; x < x1; x += dash + gap) {
      draw.hairlineH(x, Math.min(x1, x + dash), y, argb);
    }
  }
}
