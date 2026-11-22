package art.arcane.react.client.ui.kit;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Raster;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.SurfaceSlot;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiSurface;

import java.util.Arrays;
import java.util.Locale;

/**
 * One or more series over time; series 0 gets the area fill from the line colour at 28% to nothing. Guides mark the
 * top, middle and bottom of the range and the axis prints its top and bottom once each. An optional budget draws as a
 * dashed hairline at its value, and {@link #scaleToBudget} keeps a healthy trace scaled 0 to the budget instead of to
 * its own noise. Hovering shows a cursor and series 0's value; {@link #scrub} drives the same cursor from outside so
 * several graphs on one time axis share it. Re-rasterizes only when a series moves, the theme or the size changes;
 * glides between samples like {@link Sparkline}.
 */
public final class AreaGraph extends Component {
  public static final int MAX_SERIES = 6;
  private static final float FILL_ALPHA = 0.28F;
  private final FloatRing[] series = new FloatRing[MAX_SERIES];
  private final String[] labels = new String[MAX_SERIES];
  private final SurfaceSlot slot = new SurfaceSlot();
  private final Glide glide = new Glide();
  private final Tooltip tooltip = new Tooltip();
  private int count;
  private float min = Float.NaN;
  private float max = Float.NaN;
  private String unit = "";
  private float[] points = new float[0];
  private Theme rasterTheme;
  private float stepPx;
  private int budgetY = -1;
  private float low;
  private float high;
  private String highText = "";
  private String lowText = "";
  private float budget = Float.NaN;
  private String budgetText = "";
  private boolean toBudget;
  private int scrubX = Integer.MIN_VALUE;
  private int hoverIndex = -1;
  private long hoverRevision = Long.MIN_VALUE;
  private String hoverText = "";
  private int scrubIndex = -1;

  public void series(int index, FloatRing data, String label) {
    series[index] = data;
    labels[index] = label;
    count = Math.max(count, index + 1);
    rasterTheme = null;
  }

  public void clear() {
    Arrays.fill(series, null);
    Arrays.fill(labels, null);
    count = 0;
    glide.reset();
    rasterTheme = null;
  }

  public void range(float low, float high) {
    min = low;
    max = high;
    rasterTheme = null;
  }

  public void unit(String text) {
    unit = text.isEmpty() || text.startsWith("%") ? text : " " + text;
    rasterTheme = null;
  }

  /** A dashed hairline at {@code value} with {@code label} at its right end; NaN removes it. */
  public void budget(float value, String label) {
    budget = value;
    budgetText = label == null ? "" : label;
    rasterTheme = null;
  }

  /** Scales 0 to the budget while every sample stays under it, and 0 to the peak once one passes it. */
  public void scaleToBudget(boolean value) {
    toBudget = value;
    rasterTheme = null;
  }

  /** Puts the shared cursor at screen {@code x}; {@link Integer#MIN_VALUE} removes it. */
  public void scrub(int screenX) {
    scrubX = screenX;
  }

  /** The screen x the pointer scrubs at over this graph, or {@link Integer#MIN_VALUE} when it is elsewhere. */
  public int scrubAt(RenderContext context) {
    return hovered(context) ? context.mouseX() : Integer.MIN_VALUE;
  }

  /** Series 0's value under the cursor, or NaN when there is none. */
  public float scrubValue() {
    FloatRing lead = lead();
    return lead == null || scrubIndex < 0 || scrubIndex >= lead.size() ? Float.NaN : lead.get(scrubIndex);
  }

  private FloatRing lead() {
    return count > 0 ? series[0] : null;
  }

  private long revision() {
    long sum = 0L;
    for (int index = 0; index < count; index++) {
      if (series[index] != null) {
        sum += series[index].revision() * (index + 1L);
      }
    }
    return sum;
  }

  @Override
  public void close() {
    slot.close();
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    FloatRing lead = lead();
    if (lead == null || lead.isEmpty() || w <= 0 || h <= 0) {
      draw.hairlineH(x, x + w, y + h - 1, theme.faint());
      int width = draw.textWidth(Tokens.MISSING, UiFont.BODY);
      draw.text(Tokens.MISSING, x + (w - width) / 2, Chrome.middle(draw, y, h, UiFont.BODY), Chrome.fade(theme.sub(), 0.7F),
          UiFont.BODY);
      return;
    }
    double scale = draw.guiScale();
    float step = (float) (w * scale / (Math.max(2, lead.capacity()) - 1));
    int pixelW = (int) Math.ceil(w * scale + step);
    int pixelH = (int) Math.round(h * scale);
    boolean fresh = slot.ensure(pixelW, pixelH);
    UiSurface surface = slot.surface();
    if (surface == null) {
      return;
    }
    boolean arrived = glide.arrive(revision(), context.nowMs());
    if (fresh || arrived || theme != rasterTheme || step != stepPx) {
      stepPx = step;
      rasterTheme = theme;
      raster(surface, theme, scale);
    }
    float shift = stepPx * glide.progress(context.nowMs());
    draw.pushScissor(x, y, x + w, y + h);
    draw.pushPose();
    draw.translate((float) (x - shift / scale), y);
    draw.scale((float) (1.0 / scale));
    draw.blit(surface, 0, 0, surface.pixelWidth(), surface.pixelHeight(), 1.0F);
    draw.popPose();
    draw.text(highText, x + w - draw.textWidth(highText, UiFont.CAPTION) - 1, y + 1, theme.sub(), UiFont.CAPTION);
    draw.text(lowText, x + w - draw.textWidth(lowText, UiFont.CAPTION) - 1, y + h - draw.lineHeight(UiFont.CAPTION) - 2,
        theme.sub(), UiFont.CAPTION);
    if (budgetY >= 0 && !budgetText.isEmpty()) {
      int labelY = Math.max(y + 1, Math.min(y + h - draw.lineHeight(UiFont.CAPTION), y + budgetY - draw.lineHeight(UiFont.CAPTION)));
      draw.text(budgetText, x + 1, labelY, theme.sub(), UiFont.CAPTION);
    }
    draw.popScissor();
    renderCursor(draw, context, lead, scale, shift);
  }

  private void renderCursor(UiDraw draw, RenderContext context, FloatRing lead, double scale, float shift) {
    boolean own = hovered(context);
    int cursorX = own ? context.mouseX() : scrubX;
    if (cursorX == Integer.MIN_VALUE || cursorX < x || cursorX >= x + w) {
      tooltip.hide();
      hoverIndex = -1;
      scrubIndex = -1;
      return;
    }
    int n = lead.size();
    float fromRight = (float) ((x + w - cursorX) * scale - (stepPx - shift));
    int index = n - 1 - Math.round(fromRight / stepPx);
    scrubIndex = index;
    if (index < 0 || index >= n) {
      tooltip.hide();
      return;
    }
    draw.hairlineV(cursorX, y, y + h, context.theme().dim());
    if (!own) {
      tooltip.hide();
      return;
    }
    if (index != hoverIndex || lead.revision() != hoverRevision) {
      hoverIndex = index;
      hoverRevision = lead.revision();
      hoverText = format(lead.get(index)) + unit;
    }
    tooltip.show(hoverText, context.mouseX(), context.mouseY());
    tooltip.render(draw, context);
  }

  private void raster(UiSurface surface, Theme theme, double scale) {
    Raster.clear(surface, 0);
    low = Float.isNaN(min) ? Float.MAX_VALUE : min;
    high = Float.isNaN(max) ? -Float.MAX_VALUE : max;
    for (int index = 0; index < count; index++) {
      FloatRing ring = series[index];
      if (ring == null || ring.isEmpty()) {
        continue;
      }
      if (Float.isNaN(min)) {
        low = Math.min(low, ring.min());
      }
      if (Float.isNaN(max)) {
        high = Math.max(high, ring.max());
      }
    }
    if (Float.isNaN(min) && low >= 0.0F && low < high * 0.5F) {
      low = 0.0F;
    }
    boolean budgetTop = false;
    if (toBudget && !Float.isNaN(budget) && Float.isNaN(max)) {
      low = Math.min(0.0F, low);
      if (high <= budget) {
        high = budget;
        budgetTop = true;
      }
    }
    if (!(high > low)) {
      high = low + 1.0F;
    }
    if (Float.isNaN(max) && !budgetTop) {
      high += (high - low) * 0.1F;
    }
    boolean precise = format(high).equals(format(low));
    highText = axis(high, precise) + unit;
    lowText = axis(low, precise) + unit;
    int pixelW = surface.pixelWidth();
    int pixelH = surface.pixelHeight();
    float width = (float) Math.max(1.25, 0.75 * scale);
    float pad = width + 1.0F;
    int dash = (int) Math.max(2, Math.round(2 * scale));
    for (int guide = 0; guide <= 2; guide++) {
      int guideY = Math.round(pad + (pixelH - 2.0F * pad) * guide / 2.0F);
      Raster.dashH(surface, 0, pixelW, guideY, dash, dash * 2, theme.faint());
    }
    budgetY = -1;
    if (!Float.isNaN(budget) && budget >= low && budget <= high) {
      int lineY = Math.round(pad + (pixelH - 2.0F * pad) * (1.0F - (budget - low) / (high - low)));
      Raster.dashH(surface, 0, pixelW, lineY, dash * 2, dash * 3, theme.sub());
      budgetY = (int) Math.round(lineY / scale);
    }
    for (int index = count - 1; index >= 0; index--) {
      FloatRing ring = series[index];
      if (ring == null || ring.isEmpty()) {
        continue;
      }
      int n = ring.size();
      if (points.length < n * 2) {
        points = new float[ring.capacity() * 2];
      }
      float span = pixelH - 2.0F * pad;
      for (int sample = 0; sample < n; sample++) {
        points[sample * 2] = pixelW - 1.0F - (n - 1 - sample) * stepPx;
        float t = (ring.get(sample) - low) / (high - low);
        points[sample * 2 + 1] = pad + (1.0F - Math.max(0.0F, Math.min(1.0F, t))) * span;
      }
      int colour = Tokens.series(theme, index);
      if (index == 0) {
        Raster.area(surface, points, n, pixelH, Tokens.alpha(theme.lineRgb(), FILL_ALPHA), Tokens.alpha(theme.lineRgb(), 0.0F));
      }
      Raster.polyline(surface, points, n, width, colour);
    }
    surface.markDirty();
  }

  /** A value with up to two decimals, trimmed. */
  static String format(float value) {
    float magnitude = Math.abs(value);
    String text = magnitude >= 100.0F ? String.format(Locale.ROOT, "%.0f", value)
        : magnitude >= 10.0F ? String.format(Locale.ROOT, "%.1f", value) : String.format(Locale.ROOT, "%.2f", value);
    return trim(text);
  }

  /** An axis bound; {@code precise} keeps two decimals so a narrow range does not print one value twice. */
  static String axis(float value, boolean precise) {
    return precise ? trim(String.format(Locale.ROOT, "%.2f", value)) : format(value);
  }

  private static String trim(String text) {
    if (text.indexOf('.') >= 0) {
      int end = text.length();
      while (text.charAt(end - 1) == '0') {
        end--;
      }
      if (text.charAt(end - 1) == '.') {
        end--;
      }
      text = text.substring(0, end);
    }
    return text;
  }
}
