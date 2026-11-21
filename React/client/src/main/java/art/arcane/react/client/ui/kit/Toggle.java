package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

import java.util.function.Consumer;

public final class Toggle extends Component {
  private final String label;
  private final Consumer<Boolean> onChange;
  private boolean value;
  private boolean enabled = true;

  public Toggle(String label, boolean value, Consumer<Boolean> onChange) {
    this.label = label;
    this.value = value;
    this.onChange = onChange;
  }

  public boolean value() {
    return value;
  }

  public void value(boolean next) {
    value = next;
  }

  public void enabled(boolean next) {
    enabled = next;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
