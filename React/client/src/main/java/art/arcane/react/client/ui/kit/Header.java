package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

/** A frame header row: title, trailing value, and the theme chip that cycles the theme on click. */
public final class Header extends Component {
  private String title;
  private String value = "";

  public Header(String title) {
    this.title = title;
  }

  public void title(String text) {
    title = text;
  }

  public void value(String text) {
    value = text;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
