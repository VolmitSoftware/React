package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

import java.util.function.IntConsumer;

/** Ranked shares; slices past {@code Tokens.SERIES_COUNT} fold into one "other" slice. */
public final class Donut extends Component {
  private float[] values = new float[0];
  private int count;
  private String centerValue = "";
  private String centerLabel = "";
  private int selected = -1;
  private IntConsumer onSelect = (int slice) -> {
  };

  /** {@code values} sorted largest first; the array is read, not copied. */
  public void data(float[] sliceValues, int n) {
    values = sliceValues;
    count = n;
  }

  public void center(String value, String label) {
    centerValue = value;
    centerLabel = label;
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
}
