package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

import java.util.function.DoubleConsumer;

/** A value in {@code min..max} snapped to {@code step}; {@code step} 0 is continuous. */
public final class Slider extends Component {
  private final double min;
  private final double max;
  private final double step;
  private final DoubleConsumer onChange;
  private double value;
  private boolean enabled = true;

  public Slider(double min, double max, double step, double value, DoubleConsumer onChange) {
    this.min = min;
    this.max = max;
    this.step = step;
    this.value = value;
    this.onChange = onChange;
  }

  public double value() {
    return value;
  }

  public void value(double next) {
    value = Math.max(min, Math.min(max, next));
  }

  public void enabled(boolean next) {
    enabled = next;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
