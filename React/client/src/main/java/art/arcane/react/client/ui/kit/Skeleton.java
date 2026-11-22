package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;

/** Loading shapes: skeleton rows where the real rows will sit, and the trace sweep along a pane head. */
public final class Skeleton {
  private static final int SWEEP_W = 24;

  private Skeleton() {
  }

  /** Placeholder bars at {@code pitch} through the rectangle, each a little shorter than the last. */
  public static void rows(UiDraw draw, int x, int y, int w, int h, int pitch, Theme theme) {
    int bar = Math.max(2, pitch / 3);
    int index = 0;
    for (int top = y; top + pitch <= y + h; top += pitch) {
      int length = Math.max(8, w - Tokens.PAD * 2 - (index % 3) * w / 6);
      int barY = top + (pitch - bar) / 2;
      draw.fill(x + Tokens.PAD, barY, x + Tokens.PAD + length, barY + bar, theme.faint());
      index++;
    }
  }

  /** The loading sweep: a short accent travelling along a line; a still bar under reduced motion. */
  public static void sweep(UiDraw draw, int x, int y, int w, Theme theme, long nowMs) {
    if (w <= SWEEP_W) {
      return;
    }
    if (Motion.reduced()) {
      draw.fill(x, y, x + SWEEP_W, y + 1, Chrome.fade(theme.line(), 0.6F));
      return;
    }
    float t = (nowMs % Tokens.SWEEP_MS) / (float) Tokens.SWEEP_MS;
    int start = x + Math.round((w - SWEEP_W) * Motion.Ease.outCubic(t));
    draw.fill(start, y, start + SWEEP_W, y + 1, theme.line());
  }
}
