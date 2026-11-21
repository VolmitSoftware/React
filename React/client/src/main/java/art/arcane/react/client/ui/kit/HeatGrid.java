package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

/** A pannable, zoomable grid of cell values; NaN cells are empty. */
public final class HeatGrid extends Component {
  private float[] values = new float[0];
  private int columns;
  private int rows;
  private float min;
  private float max = 1.0F;
  private int selected = -1;
  private CellListener onSelect = (int column, int row) -> {
  };

  /** Row-major {@code columns * rows} values; the array is read, not copied. */
  public void data(int gridColumns, int gridRows, float[] cellValues, float low, float high) {
    columns = gridColumns;
    rows = gridRows;
    values = cellValues;
    min = low;
    max = high;
  }

  public void onSelect(CellListener listener) {
    onSelect = listener;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }

  @FunctionalInterface
  public interface CellListener {
    void selected(int column, int row);
  }
}
