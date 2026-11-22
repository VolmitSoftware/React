package art.arcane.react.client.screen.health;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Skeleton;
import art.arcane.react.client.ui.kit.TextFit;

/**
 * The non-data states of a pane body, drawn in place of the content: skeleton rows while loading, a lock on 401 or
 * 403, and the status, the server's message and a retry button on any other failure.
 */
final class PaneState {
  private static final int GLYPH = 8;

  private PaneState() {
  }

  /** True when {@code handle} holds a value the caller may draw; otherwise draws the state and returns false. */
  static boolean gate(UiDraw draw, ApiHandle<?> handle, int x, int y, int w, int h, int pitch, Theme theme,
      Button retry, long nowMs) {
    if (handle != null && handle.value() != null) {
      retry.bounds(0, 0, 0, 0);
      return true;
    }
    if (handle == null || handle.state() != ApiHandle.State.ERROR) {
      retry.bounds(0, 0, 0, 0);
      Skeleton.rows(draw, x, y, w, h, pitch, theme);
      return false;
    }
    int status = handle.status();
    int lineY = y + Tokens.GRID;
    if (status == 401 || status == 403) {
      retry.bounds(0, 0, 0, 0);
      line(draw, Glyph.LOCK, Lang.get("react.client.console.state.no_permission"), x, lineY, theme.sub());
      return false;
    }
    String text = status == ApiHandle.STATUS_UNREACHABLE ? Lang.get("react.client.console.state.unreachable")
        : Lang.get("react.client.console.state.failed", status);
    line(draw, Glyph.BAD, text, x, lineY, Tokens.BAD);
    String error = handle.error();
    if (!error.isEmpty()) {
      draw.text(TextFit.cut(draw, error, w - 2 * Tokens.GRID, UiFont.CAPTION, false), x + Tokens.GRID,
          lineY + Tokens.ROW_FACT, theme.sub(), UiFont.CAPTION);
    }
    int buttonW = Math.min(w - 2 * Tokens.GRID, 64);
    retry.bounds(x + Tokens.GRID, lineY + 2 * Tokens.ROW_FACT + Tokens.GRID, buttonW, Tokens.ROW);
    return false;
  }

  /** A glyph and a sentence on one line. */
  static void line(UiDraw draw, Glyph glyph, String text, int x, int y, int argb) {
    draw.glyph(glyph, x + Tokens.GRID, y + (Tokens.ROW_FACT - GLYPH) / 2, GLYPH, argb);
    draw.text(text, x + Tokens.GRID + GLYPH + Tokens.GRID, y + (Tokens.ROW_FACT - UiFont.BODY.size()) / 2, argb,
        UiFont.BODY);
  }
}
