package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

/** A floating value label; draw it last. */
public final class Tooltip extends Component {
  private String text = "";
  private boolean visible;

  public void show(String value, int anchorX, int anchorY) {
    text = value;
    x = anchorX;
    y = anchorY;
    visible = true;
  }

  public void hide() {
    visible = false;
  }

  public boolean visible() {
    return visible;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
