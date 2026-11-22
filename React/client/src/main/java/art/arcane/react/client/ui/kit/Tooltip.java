package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.ArrayList;
import java.util.List;

/**
 * A floating label beside its anchor, kept on screen by flipping to the other side; draw it last. {@link #hover} shows
 * it after a {@link Tokens#TOOLTIP_DWELL_MS} dwell on the same text, {@link #show} at once. It fades in over
 * {@link Tokens#TOOLTIP_MS} with a 2-unit rise and stays hidden while a button is held. Long text wraps.
 */
public final class Tooltip extends Component {
  public static final int PAD = 4;
  public static final int OFFSET = 8;
  public static final int MAX_W = 200;
  private static final int RISE = 2;
  private final List<String> lines = new ArrayList<>();
  private String text = "";
  private String measured;
  private int textWidth;
  private boolean visible;
  private boolean suppressed;
  private long shownAtMs = Long.MIN_VALUE;
  private long dwellFromMs = Long.MIN_VALUE;
  private String dwellText;

  /** Shows {@code value} at once beside the anchor point. */
  public void show(String value, int anchorX, int anchorY) {
    if (!visible || !value.equals(text)) {
      shownAtMs = Motion.now();
    }
    text = value;
    x = anchorX;
    y = anchorY;
    visible = true;
  }

  /** The pointer rests on something whose description is {@code value}; shows it once the dwell has passed. */
  public void hover(String value, int anchorX, int anchorY, long nowMs) {
    if (value == null || value.isEmpty()) {
      hide();
      return;
    }
    if (!value.equals(dwellText)) {
      dwellText = value;
      dwellFromMs = nowMs;
      visible = false;
    }
    x = anchorX;
    y = anchorY;
    if (!visible && nowMs - dwellFromMs >= Tokens.TOOLTIP_DWELL_MS) {
      text = value;
      visible = true;
      shownAtMs = nowMs;
    }
  }

  /** Shows {@code value} under a control, for keyboard focus and F1. */
  public void anchor(String value, Component control) {
    show(value, control.x(), control.y() + control.h() - OFFSET + 2);
  }

  /** While a mouse button is held the tooltip stays hidden. */
  public void suppress(boolean pressing) {
    suppressed = pressing;
  }

  public void hide() {
    visible = false;
    dwellText = null;
  }

  public boolean visible() {
    return visible && !suppressed;
  }

  private void measure(UiDraw draw) {
    measured = text;
    lines.clear();
    textWidth = 0;
    int start = 0;
    int lastBreak = -1;
    for (int index = 0; index <= text.length(); index++) {
      boolean end = index == text.length();
      if (!end && text.charAt(index) != ' ') {
        continue;
      }
      String candidate = text.substring(start, index);
      if (draw.textWidth(candidate, UiFont.BODY) > MAX_W && lastBreak > start) {
        lines.add(text.substring(start, lastBreak));
        start = lastBreak + 1;
        candidate = text.substring(start, index);
      }
      lastBreak = index;
      if (end) {
        lines.add(candidate);
      }
    }
    for (int index = 0; index < lines.size(); index++) {
      textWidth = Math.max(textWidth, draw.textWidth(lines.get(index), UiFont.BODY));
    }
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (!visible() || text.isEmpty()) {
      return;
    }
    if (measured != text) {
      measure(draw);
    }
    int lineH = draw.lineHeight(UiFont.BODY) + 1;
    int boxW = textWidth + 2 * PAD;
    int boxH = lines.size() * lineH + 2 * PAD - 1;
    int left = x + OFFSET;
    int top = y + OFFSET;
    if (left + boxW > draw.width()) {
      left = x - OFFSET - boxW;
    }
    if (top + boxH > draw.height()) {
      top = y - OFFSET - boxH;
    }
    left = Math.max(0, Math.min(left, draw.width() - boxW));
    top = Math.max(0, top);
    float t = Motion.Ease.outCubic(Motion.progress(shownAtMs, Tokens.TOOLTIP_MS));
    draw.pushPose();
    draw.translate(0.0F, Math.round((1.0F - t) * RISE));
    context.skin().overlay(draw, left, top, boxW, boxH, context.theme(), FrameRole.TOOLTIP);
    int ink = Chrome.fade(context.theme().text(), t);
    for (int index = 0; index < lines.size(); index++) {
      draw.text(lines.get(index), left + PAD, top + PAD + index * lineH, ink, UiFont.BODY);
    }
    draw.popPose();
  }
}
