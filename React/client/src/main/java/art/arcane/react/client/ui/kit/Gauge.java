package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Raster;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.SurfaceSlot;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;

import java.util.Locale;

/**
 * A 270 degree arc filled to {@code fraction} with a hero value in the middle. The fill tweens over
 * {@link Tokens#TWEEN_MS}; WIRE adds a ruler of ticks outside the arc. Re-rasterizes only while the fill moves or the
 * theme, style or size changes.
 */
public final class Gauge extends Component {
  private static final float PI = (float) Math.PI;
  private static final float START = 1.25F * PI;
  private static final float SWEEP = 1.5F * PI;
  private static final int TICKS = 20;
  private final String label;
  private final SurfaceSlot slot = new SurfaceSlot();
  private float fraction;
  private float from;
  private long changedAtMs = Long.MIN_VALUE;
  private String display = Tokens.MISSING;
  private String suffix = "";
  private int status;
  private float rasterFill = -1.0F;
  private Theme rasterTheme;
  private Style rasterStyle;
  private int rasterStatus;

  public Gauge(String label) {
    this.label = label.toUpperCase(Locale.ROOT);
  }

  public void value(float fill, String displayText, String suffixText, int statusArgb) {
    float next = Math.max(0.0F, Math.min(1.0F, fill));
    if (next != fraction) {
      from = shown(Motion.now());
      fraction = next;
      changedAtMs = Motion.now();
    }
    display = displayText;
    suffix = suffixText;
    status = statusArgb;
  }

  /** The fill drawn at {@code nowMs}, part way through a tween. */
  public float shown(long nowMs) {
    if (changedAtMs == Long.MIN_VALUE) {
      return fraction;
    }
    float t = Motion.Ease.outCubic(Motion.progress(changedAtMs, Tokens.TWEEN_MS));
    return from + (fraction - from) * t;
  }

  @Override
  public void close() {
    slot.close();
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    Style style = context.style();
    double scale = draw.guiScale();
    int side = Math.min(w, h);
    boolean fresh = slot.ensure((int) Math.round(side * scale), (int) Math.round(side * scale));
    UiSurface surface = slot.surface();
    if (surface == null) {
      return;
    }
    float fill = shown(context.nowMs());
    if (fresh || fill != rasterFill || theme != rasterTheme || style != rasterStyle || status != rasterStatus) {
      raster(surface, theme, style, scale, fill);
      rasterFill = fill;
      rasterTheme = theme;
      rasterStyle = style;
      rasterStatus = status;
    }
    int left = x + (w - side) / 2;
    int top = y + (h - side) / 2;
    draw.pushPose();
    draw.translate(left, top);
    draw.scale((float) (1.0 / scale));
    draw.blit(surface, 0, 0, surface.pixelWidth(), surface.pixelHeight(), 1.0F);
    draw.popPose();
    boolean missing = Tokens.MISSING.equals(display);
    UiFont font = side >= 56 ? UiFont.HERO : UiFont.TITLE;
    boolean strong = font != UiFont.HERO;
    int valueW = draw.textWidth(display, font, strong);
    UiFont unitFont = font.smaller();
    int unitW = missing || suffix.isEmpty() ? 0 : draw.textWidth(suffix, unitFont) + 1;
    int middle = left + side / 2;
    int valueY = top + side / 2 - draw.lineHeight(font) / 2;
    int ink = missing ? Chrome.fade(theme.sub(), 0.7F) : status != 0 ? status : theme.text();
    draw.text(display, middle - (valueW + unitW) / 2, valueY, ink, font, strong);
    if (unitW > 0) {
      draw.text(suffix, middle - (valueW + unitW) / 2 + valueW + 1, valueY + draw.lineHeight(font) - draw.lineHeight(unitFont),
          theme.sub(), unitFont);
    }
    int labelW = draw.textWidth(label, UiFont.CAPTION, true);
    draw.text(label, middle - labelW / 2, top + side - draw.lineHeight(UiFont.CAPTION) - 1, theme.sub(), UiFont.CAPTION, true);
  }

  private void raster(UiSurface surface, Theme theme, Style style, double scale, float fill) {
    Raster.clear(surface, 0);
    float size = surface.pixelWidth();
    float centre = size / 2.0F;
    float tick = style == Style.WIRE ? (float) (3.0 * scale) : 0.0F;
    float thickness = size * (style == Style.WIRE ? 0.045F : style == Style.STRIP ? 0.07F : 0.10F);
    float radius = centre - tick - thickness / 2.0F - (float) scale;
    Raster.arc(surface, centre, centre, radius, START, START + SWEEP, thickness, theme.faint());
    if (fill > 0.0F) {
      Raster.arc(surface, centre, centre, radius, START, START + SWEEP * fill, thickness, status != 0 ? status : theme.line());
    }
    if (tick > 0.0F) {
      float outerTick = centre - (float) scale;
      for (int index = 0; index <= TICKS; index++) {
        float angle = START + SWEEP * index / TICKS;
        float sin = (float) Math.sin(angle);
        float cos = (float) -Math.cos(angle);
        float length = index % 5 == 0 ? tick : tick * 0.5F;
        Raster.line(surface, centre + sin * (outerTick - length), centre + cos * (outerTick - length),
            centre + sin * outerTick, centre + cos * outerTick, 1.0F, theme.dim());
      }
    }
    surface.markDirty();
  }
}
