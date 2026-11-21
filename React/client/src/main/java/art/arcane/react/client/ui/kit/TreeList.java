package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Icon;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

import java.util.function.IntConsumer;

/** A flattened tree: the caller supplies visible rows with depths and toggles expansion. */
public final class TreeList extends Component {
  private Rows source = Rows.EMPTY;
  private int rows;
  private int selected = -1;
  private IntConsumer onToggle = (int row) -> {
  };
  private IntConsumer onSelect = (int row) -> {
  };

  public void rows(int count, Rows rowSource) {
    rows = Math.max(0, count);
    source = rowSource;
  }

  public int selected() {
    return selected;
  }

  public void onToggle(IntConsumer listener) {
    onToggle = listener;
  }

  public void onSelect(IntConsumer listener) {
    onSelect = listener;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }

  public interface Rows {
    Rows EMPTY = new Rows() {
      @Override
      public int depth(int row) {
        return 0;
      }

      @Override
      public String label(int row) {
        return "";
      }
    };

    int depth(int row);

    String label(int row);

    default String value(int row) {
      return "";
    }

    /** Fraction 0..1 drawn as a bar behind the value, or negative for none. */
    default float share(int row) {
      return -1.0F;
    }

    default boolean expandable(int row) {
      return false;
    }

    default boolean expanded(int row) {
      return false;
    }

    default Icon icon(int row) {
      return null;
    }
  }
}
