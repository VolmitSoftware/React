package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

/** A modal confirmation for a destructive action; it consumes all input while open. */
public final class Confirm extends Component {
  private String title = "";
  private String action = "";
  private Runnable onConfirm = () -> {
  };
  private boolean open;

  public void open(String titleText, String actionLabel, Runnable confirmed) {
    title = titleText;
    action = actionLabel;
    onConfirm = confirmed;
    open = true;
  }

  public void dismiss() {
    open = false;
  }

  public boolean isOpen() {
    return open;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
