package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;

/**
 * A clipped, scrolling viewport. Draw content between {@link #begin(UiDraw)} and {@link #end(UiDraw)} at offsets from
 * the viewport's top-left; {@link #render} draws the scrollbar.
 */
public final class ScrollArea extends Component {
  private int contentHeight;
  private double offset;

  public void contentHeight(int height) {
    contentHeight = Math.max(0, height);
  }

  public int offset() {
    return (int) Math.round(offset);
  }

  public void scrollTo(int value) {
    offset = Math.max(0, Math.min(Math.max(0, contentHeight - h), value));
  }

  public void begin(UiDraw draw) {
    draw.pushScissor(x, y, x + w, y + h);
    draw.pushPose();
    draw.translate(x, y - offset());
  }

  public void end(UiDraw draw) {
    draw.popPose();
    draw.popScissor();
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
  }
}
