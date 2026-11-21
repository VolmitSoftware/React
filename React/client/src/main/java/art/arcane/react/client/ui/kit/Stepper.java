package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

import java.util.function.LongConsumer;

/** An integer with minus and plus controls. */
public final class Stepper extends Component {
  private final long min;
  private final long max;
  private final long step;
  private final LongConsumer onChange;
  private long value;
  private boolean enabled = true;

  public Stepper(long min, long max, long step, long value, LongConsumer onChange) {
    this.min = min;
    this.max = max;
    this.step = step;
    this.value = value;
    this.onChange = onChange;
  }

  public long value() {
    return value;
  }

  public void value(long next) {
    value = Math.max(min, Math.min(max, next));
  }

  public void enabled(boolean next) {
    enabled = next;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
