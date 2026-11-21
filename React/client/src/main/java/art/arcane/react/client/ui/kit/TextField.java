package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

import java.util.function.Consumer;

public final class TextField extends Component {
  private final Consumer<String> onChange;
  private String value;
  private int maxLength = 256;
  private boolean focused;
  private boolean enabled = true;

  public TextField(String value, Consumer<String> onChange) {
    this.value = value;
    this.onChange = onChange;
  }

  public String value() {
    return value;
  }

  public void value(String next) {
    value = next;
  }

  public void maxLength(int length) {
    maxLength = length;
  }

  public boolean focused() {
    return focused;
  }

  public void focused(boolean next) {
    focused = next;
  }

  public void enabled(boolean next) {
    enabled = next;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
