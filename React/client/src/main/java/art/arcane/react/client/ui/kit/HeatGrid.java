package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Raster;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.SurfaceSlot;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiSurface;

/**
 * A pannable, zoomable grid of cell values shaded from the theme's faint line colour to the full line colour; NaN
 * cells stay empty. The wheel zooms about the pointer, dragging pans, a click selects a cell, arrows move the
 * selection and Home resets the view. Re-rasterizes only on data, view, theme or size changes.
 */
public final class HeatGrid extends Component {
  public static final float MAX_ZOOM = 16.0F;
  private static final float WHEEL_ZOOM = 1.25F;
  private static final int DRAG_SLOP = 2;
  private static final int LEGEND_H = 4;
  private final SurfaceSlot slot = new SurfaceSlot();
  private float[] values = new float[0];
  private int columns;
  private int rows;
  private float min;
  private float max = 1.0F;
  private String minText = Tokens.MISSING;
  private String maxText = Tokens.MISSING;
  private int selected = -1;
  private CellListener onSelect = (int column, int row) -> {
  };
  private float zoom = 1.0F;
  private float panX;
  private float panY;
  private boolean dirty = true;
  private Theme rasterTheme;
  private double rasterScale;
  private boolean pressing;
  private boolean dragged;
  private double pressX;
  private double pressY;
  private float pressPanX;
  private float pressPanY;

  /** Row-major {@code columns * rows} values; the array is read, not copied. Call again when its contents change. */
  public void data(int gridColumns, int gridRows, float[] cellValues, float low, float high) {
    if (gridColumns != columns || gridRows != rows) {
      zoom = 1.0F;
      panX = 0.0F;
      panY = 0.0F;
      selected = -1;
    }
    columns = gridColumns;
    rows = gridRows;
    values = cellValues;
    min = low;
    max = high;
    boolean known = cellValues.length > 0 && !Float.isNaN(low) && !Float.isNaN(high);
    minText = known ? AreaGraph.format(low) : Tokens.MISSING;
    maxText = known ? AreaGraph.format(high) : Tokens.MISSING;
    dirty = true;
  }

  /**
   * The legend: the value ramp the cells use, with the real minimum and maximum at its ends, laid across the given
   * rectangle.
   */
  public void legend(UiDraw draw, RenderContext context, int left, int top, int width, int height) {
    Theme theme = context.theme();
    int textY = Chrome.middle(draw, top, height, UiFont.CAPTION);
    int minW = draw.textWidth(minText, UiFont.CAPTION);
    int maxW = draw.textWidth(maxText, UiFont.CAPTION);
    draw.text(minText, left, textY, theme.sub(), UiFont.CAPTION);
    draw.text(maxText, left + width - maxW, textY, theme.sub(), UiFont.CAPTION);
    int rampX = left + minW + Tokens.GRID;
    int rampW = width - minW - maxW - 2 * Tokens.GRID;
    if (rampW <= 0) {
      return;
    }
    int rampY = top + (height - LEGEND_H) / 2;
    for (int step = 0; step < rampW; step++) {
      float t = rampW == 1 ? 1.0F : step / (float) (rampW - 1);
      draw.fill(rampX + step, rampY, rampX + step + 1, rampY + LEGEND_H, Motion.mix(theme.faint(), theme.line(), t));
    }
  }

  public void onSelect(CellListener listener) {
    onSelect = listener;
  }

  /** The selected cell as {@code row * columns + column}, or -1. */
  public int selected() {
    return selected;
  }

  public float zoom() {
    return zoom;
  }

  @Override
  public boolean focusable() {
    return columns > 0 && rows > 0;
  }

  /** GUI units per cell at the current zoom. */
  public float cellSize() {
    if (columns <= 0 || rows <= 0) {
      return 0.0F;
    }
    return Math.min(w / (float) columns, h / (float) rows) * zoom;
  }

  private float originX() {
    return x + (w - cellSize() * columns) / 2.0F - panX;
  }

  private float originY() {
    return y + (h - cellSize() * rows) / 2.0F - panY;
  }

  /** The cell index under a point, or -1. */
  public int cellAt(double px, double py) {
    float size = cellSize();
    if (size <= 0.0F || !contains(px, py)) {
      return -1;
    }
    int column = (int) Math.floor((px - originX()) / size);
    int row = (int) Math.floor((py - originY()) / size);
    if (column < 0 || row < 0 || column >= columns || row >= rows) {
      return -1;
    }
    return row * columns + column;
  }

  /** Zooms by {@code factor} keeping the point under {@code px, py} fixed. */
  public void zoomAt(double px, double py, float factor) {
    float before = cellSize();
    if (before <= 0.0F) {
      return;
    }
    float next = Math.max(1.0F, Math.min(MAX_ZOOM, zoom * factor));
    if (next == zoom) {
      return;
    }
    double cellX = (px - originX()) / before;
    double cellY = (py - originY()) / before;
    zoom = next;
    float after = cellSize();
    panX = (float) (x + (w - after * columns) / 2.0F - px + cellX * after);
    panY = (float) (y + (h - after * rows) / 2.0F - py + cellY * after);
    clampPan();
    dirty = true;
  }

  private void clampPan() {
    float size = cellSize();
    float spareX = Math.max(0.0F, (size * columns - w) / 2.0F);
    float spareY = Math.max(0.0F, (size * rows - h) / 2.0F);
    panX = Math.max(-spareX, Math.min(spareX, panX));
    panY = Math.max(-spareY, Math.min(spareY, panY));
  }

  @Override
  public void close() {
    slot.close();
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    double scale = draw.guiScale();
    boolean fresh = slot.ensure((int) Math.round(w * scale), (int) Math.round(h * scale));
    UiSurface surface = slot.surface();
    if (surface == null) {
      return;
    }
    if (fresh || dirty || theme != rasterTheme || scale != rasterScale) {
      raster(surface, theme, scale);
      dirty = false;
      rasterTheme = theme;
      rasterScale = scale;
    }
    draw.pushPose();
    draw.translate(x, y);
    draw.scale((float) (1.0 / scale));
    draw.blit(surface, 0, 0, surface.pixelWidth(), surface.pixelHeight(), 1.0F);
    draw.popPose();
    float size = cellSize();
    int hover = hovered(context) && !dragged ? cellAt(context.mouseX(), context.mouseY()) : -1;
    draw.pushScissor(x, y, x + w, y + h);
    if (hover >= 0 && hover != selected) {
      outlineCell(draw, hover, size, theme.sub());
    }
    if (selected >= 0) {
      outlineCell(draw, selected, size, theme.text());
    }
    draw.popScissor();
    if (showsFocus()) {
      context.skin().focus(draw, x, y, w, h, theme);
    }
  }

  private void outlineCell(UiDraw draw, int cell, float size, int argb) {
    int left = (int) Math.floor(originX() + (cell % columns) * size);
    int top = (int) Math.floor(originY() + (cell / columns) * size);
    int side = Math.max(2, Math.round(size));
    Chrome.outline(draw, left, top, side, side, argb);
  }

  private void raster(UiSurface surface, Theme theme, double scale) {
    Raster.clear(surface, 0);
    float size = (float) (cellSize() * scale);
    if (size <= 0.0F) {
      surface.markDirty();
      return;
    }
    float left = (float) ((originX() - x) * scale);
    float top = (float) ((originY() - y) * scale);
    int gap = size >= 4.0F ? 1 : 0;
    int firstColumn = Math.max(0, (int) Math.floor(-left / size));
    int lastColumn = Math.min(columns, (int) Math.ceil((surface.pixelWidth() - left) / size));
    int firstRow = Math.max(0, (int) Math.floor(-top / size));
    int lastRow = Math.min(rows, (int) Math.ceil((surface.pixelHeight() - top) / size));
    float span = max > min ? max - min : 1.0F;
    for (int row = firstRow; row < lastRow; row++) {
      int y0 = Math.round(top + row * size);
      int y1 = Math.round(top + (row + 1) * size) - gap;
      for (int column = firstColumn; column < lastColumn; column++) {
        int index = row * columns + column;
        if (index >= values.length) {
          continue;
        }
        float value = values[index];
        if (Float.isNaN(value)) {
          continue;
        }
        float t = Math.max(0.0F, Math.min(1.0F, (value - min) / span));
        int x0 = Math.round(left + column * size);
        int x1 = Math.round(left + (column + 1) * size) - gap;
        Raster.rect(surface, x0, y0, Math.max(1, x1 - x0), Math.max(1, y1 - y0), Motion.mix(theme.faint(), theme.line(), t));
      }
    }
    surface.markDirty();
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.button() != 0) {
      return false;
    }
    switch (event.action()) {
      case PRESS:
        if (!contains(event.x(), event.y())) {
          return false;
        }
        pressing = true;
        dragged = false;
        pressX = event.x();
        pressY = event.y();
        pressPanX = panX;
        pressPanY = panY;
        return true;
      case DRAG:
        if (!pressing) {
          return false;
        }
        if (Math.abs(event.x() - pressX) > DRAG_SLOP || Math.abs(event.y() - pressY) > DRAG_SLOP) {
          dragged = true;
        }
        if (dragged) {
          panX = (float) (pressPanX - (event.x() - pressX));
          panY = (float) (pressPanY - (event.y() - pressY));
          clampPan();
          dirty = true;
        }
        return true;
      case RELEASE:
        if (!pressing) {
          return false;
        }
        pressing = false;
        if (!dragged) {
          int cell = cellAt(event.x(), event.y());
          if (cell >= 0) {
            choose(cell);
          }
        }
        dragged = false;
        return true;
      default:
        return false;
    }
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (!contains(mouseX, mouseY) || columns <= 0) {
      return false;
    }
    zoomAt(mouseX, mouseY, amount > 0 ? WHEEL_ZOOM : 1.0F / WHEEL_ZOOM);
    return true;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!down(event) || columns <= 0 || rows <= 0) {
      return false;
    }
    int column = selected < 0 ? 0 : selected % columns;
    int row = selected < 0 ? 0 : selected / columns;
    switch (event.key()) {
      case UiKeys.LEFT:
        column = Math.max(0, column - 1);
        break;
      case UiKeys.RIGHT:
        column = Math.min(columns - 1, column + 1);
        break;
      case UiKeys.UP:
        row = Math.max(0, row - 1);
        break;
      case UiKeys.DOWN:
        row = Math.min(rows - 1, row + 1);
        break;
      case UiKeys.HOME:
        zoom = 1.0F;
        panX = 0.0F;
        panY = 0.0F;
        dirty = true;
        return true;
      default:
        return false;
    }
    choose(row * columns + column);
    return true;
  }

  private void choose(int cell) {
    if (cell != selected) {
      selected = cell;
      onSelect.selected(cell % columns, cell / columns);
    }
  }

  @FunctionalInterface
  public interface CellListener {
    void selected(int column, int row);
  }
}
