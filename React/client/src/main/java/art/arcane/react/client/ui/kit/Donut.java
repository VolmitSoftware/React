package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Raster;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.SurfaceSlot;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiSurface;

import java.util.function.IntConsumer;

/**
 * Ranked shares as a ring; slices past {@link Tokens#SERIES_COUNT} fold into one "other" slice. SLAB draws the ring as
 * an upper half, the others as a full circle. The hovered or selected slice stands out; Left and Right move the
 * selection.
 */
public final class Donut extends Component {
  private static final float TAU = (float) (Math.PI * 2.0);
  private static final int SLICES = Tokens.SERIES_COUNT + 1;
  private final SurfaceSlot slot = new SurfaceSlot();
  private final float[] start = new float[SLICES];
  private final float[] sweep = new float[SLICES];
  private float[] values = new float[0];
  private int count;
  private String centerValue = "";
  private String centerLabel = "";
  private int selected = -1;
  private int hovered = -1;
  private IntConsumer onSelect = (int slice) -> {
  };
  private boolean dirty = true;
  private Theme rasterTheme;
  private Style rasterStyle;
  private int rasterHighlight = -2;
  private int shown;
  private float cx;
  private float cy;
  private float outer;
  private float inner;

  /** {@code values} sorted largest first; the array is read, not copied. Call again when its contents change. */
  public void data(float[] sliceValues, int n) {
    values = sliceValues;
    count = Math.max(0, Math.min(n, sliceValues.length));
    dirty = true;
  }

  public void center(String value, String label) {
    centerValue = value;
    centerLabel = label;
  }

  public int selected() {
    return selected;
  }

  public void select(int slice) {
    selected = slice;
  }

  public void onSelect(IntConsumer listener) {
    onSelect = listener;
  }

  /** Slices drawn: up to {@link Tokens#SERIES_COUNT} ranked ones plus "other". */
  public int slices() {
    return shown;
  }

  @Override
  public boolean focusable() {
    return count > 0;
  }

  private boolean half(Style style) {
    return style == Style.SLAB;
  }

  private void geometry(Style style, double scale) {
    float pw = (float) (w * scale);
    float ph = (float) (h * scale);
    float grow = (float) (2.0 * scale);
    if (half(style)) {
      outer = Math.min(pw / 2.0F, ph - grow) - grow;
      cx = pw / 2.0F;
      cy = ph - 1.0F;
      inner = outer * 0.70F;
    } else {
      outer = Math.min(pw, ph) / 2.0F - grow;
      cx = pw / 2.0F;
      cy = ph / 2.0F;
      inner = outer * (style == Style.WIRE ? 0.80F : 0.70F);
    }
  }

  private void slices(Style style) {
    float total = 0.0F;
    for (int index = 0; index < count; index++) {
      total += Math.max(0.0F, values[index]);
    }
    shown = 0;
    if (total <= 0.0F) {
      return;
    }
    float origin = half(style) ? 1.5F * (float) Math.PI : 0.0F;
    float range = half(style) ? (float) Math.PI : TAU;
    float cursor = origin;
    float other = 0.0F;
    for (int index = 0; index < count; index++) {
      float share = Math.max(0.0F, values[index]) / total;
      if (index < Tokens.SERIES_COUNT) {
        start[shown] = cursor;
        sweep[shown] = share * range;
        cursor += sweep[shown];
        shown++;
      } else {
        other += share;
      }
    }
    if (other > 0.0F) {
      start[shown] = cursor;
      sweep[shown] = other * range;
      shown++;
    }
  }

  /** The slice at a point in GUI units, or -1. */
  public int sliceAt(double px, double py, double scale) {
    double dx = (px - x) * scale - cx;
    double dy = (py - y) * scale - cy;
    double distance = Math.sqrt(dx * dx + dy * dy);
    if (distance < inner || distance > outer + 2.0 * scale) {
      return -1;
    }
    double angle = (Math.atan2(dx, -dy) + TAU) % TAU;
    for (int index = 0; index < shown; index++) {
      double relative = ((angle - start[index]) % TAU + TAU) % TAU;
      if (relative <= sweep[index]) {
        return index;
      }
    }
    return -1;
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
    boolean fresh = slot.ensure((int) Math.round(w * scale), (int) Math.round(h * scale));
    UiSurface surface = slot.surface();
    if (surface == null) {
      return;
    }
    if (fresh || dirty || style != rasterStyle) {
      geometry(style, scale);
      slices(style);
    }
    hovered = hovered(context) ? sliceAt(context.mouseX(), context.mouseY(), scale) : -1;
    int highlight = hovered >= 0 ? hovered : selected;
    if (fresh || dirty || theme != rasterTheme || style != rasterStyle || highlight != rasterHighlight) {
      raster(surface, theme, style, scale, highlight);
      dirty = false;
      rasterTheme = theme;
      rasterStyle = style;
      rasterHighlight = highlight;
    }
    draw.pushPose();
    draw.translate(x, y);
    draw.scale((float) (1.0 / scale));
    draw.blit(surface, 0, 0, surface.pixelWidth(), surface.pixelHeight(), 1.0F);
    draw.popPose();
    renderCenter(draw, theme, style, scale);
    if (showsFocus()) {
      Chrome.focusRing(draw, x, y, w, h, theme);
    }
  }

  private void renderCenter(UiDraw draw, Theme theme, Style style, double scale) {
    boolean empty = shown == 0;
    String value = empty ? Tokens.MISSING : centerValue;
    UiFont font = half(style) ? UiFont.HERO : UiFont.TITLE;
    boolean strong = font != UiFont.HERO;
    int valueW = draw.textWidth(value, font, strong);
    int labelW = draw.textWidth(centerLabel, UiFont.CAPTION);
    int middleX = x + (int) Math.round(cx / scale);
    int valueH = draw.lineHeight(font);
    int labelH = centerLabel.isEmpty() ? 0 : draw.lineHeight(UiFont.CAPTION) + 1;
    int top = half(style) ? y + h - valueH - labelH - 1 : y + (int) Math.round(cy / scale) - (valueH + labelH) / 2;
    draw.text(value, middleX - valueW / 2, top, empty ? Chrome.fade(theme.sub(), 0.7F) : theme.text(), font, strong);
    if (!centerLabel.isEmpty()) {
      draw.text(centerLabel, middleX - labelW / 2, top + valueH + 1, theme.sub(), UiFont.CAPTION);
    }
  }

  private void raster(UiSurface surface, Theme theme, Style style, double scale, int highlight) {
    Raster.clear(surface, 0);
    if (shown == 0) {
      Raster.arc(surface, cx, cy, (outer + inner) / 2.0F, half(style) ? 1.5F * (float) Math.PI : 0.0F,
          half(style) ? 2.5F * (float) Math.PI : TAU, outer - inner, theme.faint());
      surface.markDirty();
      return;
    }
    float gap = (float) (1.5 * scale);
    for (int index = 0; index < shown; index++) {
      boolean folded = index == Tokens.SERIES_COUNT;
      int colour = folded ? Tokens.seriesOther(theme) : Tokens.series(theme, index);
      float pad = Math.min(sweep[index] * 0.3F, gap / outer);
      float a0 = start[index] + pad / 2.0F;
      float a1 = start[index] + sweep[index] - pad / 2.0F;
      float reach = index == highlight ? outer + (float) (2.0 * scale) : outer;
      float floor = index == highlight ? inner - (float) scale : inner;
      Raster.wedge(surface, cx, cy, floor, reach, a0, a1, colour);
    }
    surface.markDirty();
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!pressedInside(event)) {
      return false;
    }
    if (hovered >= 0) {
      selected = hovered;
      onSelect.accept(hovered);
      dirty = true;
    }
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event) || shown == 0) {
      return false;
    }
    if (event.key() == UiKeys.LEFT || event.key() == UiKeys.RIGHT) {
      int direction = event.key() == UiKeys.LEFT ? -1 : 1;
      selected = selected < 0 ? 0 : Math.floorMod(selected + direction, shown);
      onSelect.accept(selected);
      dirty = true;
      return true;
    }
    return false;
  }
}
