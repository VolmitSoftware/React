package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

/**
 * A surface over the console anchored to a control, holding one component. It drops 4 units with a fade as it opens;
 * Escape or a press outside closes it and hands focus back to whoever opened it through {@code onClose}.
 */
public final class Popover extends Component {
  private Component content;
  private Runnable onClose = () -> {
  };
  private boolean open;
  private long openedAtMs = Long.MIN_VALUE;

  public void content(Component value) {
    content = value;
  }

  public Component content() {
    return content;
  }

  /** Opens at the given rectangle; the content fills it. */
  public void open(int x, int y, int w, int h, Runnable closed) {
    bounds(x, y, w, h);
    if (content != null) {
      content.bounds(x, y, w, h);
    }
    onClose = closed == null ? () -> {
    } : closed;
    open = true;
    openedAtMs = Motion.now();
  }

  public void close() {
    if (open) {
      open = false;
      onClose.run();
    }
  }

  public boolean isOpen() {
    return open;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (!open) {
      return;
    }
    float t = Motion.Ease.outCubic(Motion.progress(openedAtMs, Tokens.POPOVER_MS));
    draw.pushPose();
    draw.translate(0.0F, Math.round((t - 1.0F) * 4.0F));
    context.skin().overlay(draw, x, y, w, h, context.theme(), FrameRole.POPOVER);
    if (content != null) {
      content.render(draw, context);
    }
    draw.popPose();
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!open) {
      return false;
    }
    if (content != null && content.mouse(event)) {
      return true;
    }
    if (event.action() == UiMouseEvent.Action.PRESS && !contains(event.x(), event.y())) {
      close();
    }
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return open && content != null && content.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!open) {
      return false;
    }
    if (down(event) && event.key() == UiKeys.ESCAPE) {
      close();
      return true;
    }
    return content != null && content.key(event);
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return open && content != null && content.character(codePoint, modifiers);
  }
}
