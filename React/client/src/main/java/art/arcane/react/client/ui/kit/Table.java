package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Icon;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

import java.util.List;
import java.util.function.IntConsumer;

/** Rows from a {@link Cells} source; strings are preformatted by the caller when data arrives. */
public final class Table extends Component {
  private final List<Column> columns;
  private Cells cells = Cells.EMPTY;
  private int rows;
  private int selected = -1;
  private IntConsumer onSelect = (int row) -> {
  };

  public Table(List<Column> columns) {
    this.columns = List.copyOf(columns);
  }

  public List<Column> columns() {
    return columns;
  }

  public void rows(int count, Cells source) {
    rows = Math.max(0, count);
    cells = source;
  }

  public int rows() {
    return rows;
  }

  public int selected() {
    return selected;
  }

  public void select(int row) {
    selected = row;
  }

  public void onSelect(IntConsumer listener) {
    onSelect = listener;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }

  public enum Align {
    LEFT,
    RIGHT
  }

  /** {@code weight} shares the width left after fixed columns; {@code fixed} is in GUI units, 0 for weighted. */
  public record Column(String title, int weight, int fixed, Align align) {
  }

  public interface Cells {
    Cells EMPTY = (int row, int column) -> "";

    String text(int row, int column);

    /** 0 for the default text colour, else a status colour from {@code Tokens}. */
    default int status(int row, int column) {
      return 0;
    }

    /** An icon before the text, or null. */
    default Icon icon(int row, int column) {
      return null;
    }
  }
}
