package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

import java.util.function.IntConsumer;

/** Flame graph rows: each bar spans {@code start..start+width} of the root as fractions 0..1. */
public final class FlameRows extends Component {
  private Bars bars = Bars.EMPTY;
  private int count;
  private int selected = -1;
  private IntConsumer onSelect = (int bar) -> {
  };

  public void bars(int n, Bars source) {
    count = Math.max(0, n);
    bars = source;
  }

  public int selected() {
    return selected;
  }

  public void onSelect(IntConsumer listener) {
    onSelect = listener;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }

  public interface Bars {
    Bars EMPTY = new Bars() {
      @Override
      public int depth(int bar) {
        return 0;
      }

      @Override
      public float start(int bar) {
        return 0.0F;
      }

      @Override
      public float width(int bar) {
        return 0.0F;
      }

      @Override
      public String label(int bar) {
        return "";
      }
    };

    int depth(int bar);

    float start(int bar);

    float width(int bar);

    String label(int bar);

    /** Series rank of the bar's owner, for its colour. */
    default int rank(int bar) {
      return 0;
    }
  }
}
