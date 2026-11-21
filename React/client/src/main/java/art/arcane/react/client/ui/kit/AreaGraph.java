package art.arcane.react.client.ui.kit;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

/** One or more series over time; series 0 gets the area fill. */
public final class AreaGraph extends Component {
  public static final int MAX_SERIES = 6;

  private final FloatRing[] series = new FloatRing[MAX_SERIES];
  private final String[] labels = new String[MAX_SERIES];
  private int count;
  private float min = Float.NaN;
  private float max = Float.NaN;
  private String unit = "";

  public void series(int index, FloatRing data, String label) {
    series[index] = data;
    labels[index] = label;
    count = Math.max(count, index + 1);
  }

  public void clear() {
    java.util.Arrays.fill(series, null);
    java.util.Arrays.fill(labels, null);
    count = 0;
  }

  public void range(float low, float high) {
    min = low;
    max = high;
  }

  public void unit(String text) {
    unit = text;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
