package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

/** A floating value label beside its anchor, kept on screen; draw it last. */
public final class Tooltip extends Component {
  public static final int PAD = 4;
  public static final int OFFSET = 8;
  private String text = "";
  private boolean visible;
  private String measured;
  private int textWidth;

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
    if (!visible || text.isEmpty()) {
      return;
    }
    if (measured != text) {
      measured = text;
      textWidth = draw.textWidth(text, UiFont.BODY);
    }
    int boxW = textWidth + 2 * PAD;
    int boxH = draw.lineHeight(UiFont.BODY) + 2 * PAD;
    int left = x + OFFSET;
    int top = y + OFFSET;
    if (left + boxW > draw.width()) {
      left = x - OFFSET - boxW;
    }
    if (top + boxH > draw.height()) {
      top = y - OFFSET - boxH;
    }
    left = Math.max(0, left);
    top = Math.max(0, top);
    context.skin().frame(draw, left, top, boxW, boxH, context.theme(), FrameRole.TOOLTIP);
    draw.text(text, left + PAD, Chrome.middle(draw, top, boxH, UiFont.BODY), context.theme().text(), UiFont.BODY);
  }
}
