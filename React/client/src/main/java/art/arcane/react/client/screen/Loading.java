package art.arcane.react.client.screen;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

/** The states a tab shows before or instead of its data: the trace pulse while loading, else why there is nothing. */
public final class Loading {
  private static final int GLYPH = 8;
  static final long SWEEP_MS = 900L;
  static final int SEGMENT = 48;

  private static final String NO_PERMISSION = "react.client.console.state.no_permission";
  private static final String UNREACHABLE = "react.client.console.state.unreachable";
  private static final String FAILED = "react.client.console.state.failed";

  private Loading() {
  }

  /**
   * True when {@code handle} holds a value to draw. Otherwise draws its state over the area and returns false: the
   * pulse while it loads, a lock on 403, and the status with the server's message on any other failure.
   */
  public static boolean gate(UiDraw draw, ApiHandle<?> handle, int x, int y, int w, int h, Theme theme, long nowMs) {
    if (handle.value() != null) {
      return true;
    }
    if (handle.state() != ApiHandle.State.ERROR) {
      pulse(draw, x, y, w, theme, nowMs);
      return false;
    }
    int status = handle.status();
    if (status == 401 || status == 403) {
      message(draw, Glyph.LOCK, Lang.get(NO_PERMISSION), "", x, y, w, h, theme);
    } else if (status == ApiHandle.STATUS_UNREACHABLE) {
      message(draw, Glyph.WARN, Lang.get(UNREACHABLE), handle.error(), x, y, w, h, theme);
    } else {
      message(draw, Glyph.BAD, Lang.get(FAILED, status), handle.error(), x, y, w, h, theme);
    }
    return false;
  }

  /** A trace segment sweeping along the top edge; the only loading indicator. */
  public static void pulse(UiDraw draw, int x, int y, int w, Theme theme, long nowMs) {
    if (w <= 0) {
      return;
    }
    if (Motion.reduced()) {
      draw.hairlineH(x, x + Math.min(w, SEGMENT), y, theme.line());
      return;
    }
    float t = (float) Math.floorMod(nowMs, SWEEP_MS) / (float) SWEEP_MS;
    int head = x + Math.round(Motion.Ease.inOutCubic(t) * (w + SEGMENT)) - SEGMENT;
    int left = Math.max(x, head);
    int right = Math.min(x + w, head + SEGMENT);
    draw.hairlineH(x, x + w, y, theme.faint());
    if (right > left) {
      draw.hairlineH(left, right, y, theme.line());
    }
  }

  /** A glyph and a line of text centred in the area, with an optional second line under it. */
  public static void message(UiDraw draw, Glyph glyph, String text, String detail, int x, int y, int w, int h,
      Theme theme) {
    int lineH = draw.lineHeight(UiFont.BODY);
    int rowW = GLYPH + 6 + draw.textWidth(text, UiFont.BODY);
    int top = y + (h - lineH - (detail.isEmpty() ? 0 : lineH + Tokens.GRID)) / 2;
    int left = x + (w - rowW) / 2;
    int argb = glyph == Glyph.BAD ? Tokens.BAD : glyph == Glyph.WARN ? Tokens.WARN : theme.sub();
    draw.glyph(glyph, left, top, GLYPH, argb);
    draw.text(text, left + GLYPH + 6, top, theme.text(), UiFont.BODY);
    if (!detail.isEmpty()) {
      String clipped = Format.fit(draw, detail, w - 2 * Tokens.PAD, UiFont.CAPTION);
      draw.text(clipped, x + (w - draw.textWidth(clipped, UiFont.CAPTION)) / 2, top + lineH + Tokens.GRID, theme.sub(),
          UiFont.CAPTION);
    }
  }
}
