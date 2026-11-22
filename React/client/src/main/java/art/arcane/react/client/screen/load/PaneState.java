package art.arcane.react.client.screen.load;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Skeleton;

import java.util.ArrayList;
import java.util.List;

/**
 * The non-data states of one pane body, drawn where the rows would be: skeleton rows with the sweep while loading,
 * the status code and the server's message with a retry button on error, the lock and the message when the server
 * refused, and a few words when there is nothing to show. A value already held keeps showing through a failed refresh.
 */
final class PaneState {
  private static final int GLYPH = 8;
  private static final int RETRY_W = 64;
  private final Button retry;
  private final List<String> lines = new ArrayList<>();
  private String wrapped;
  private int wrappedW = -1;
  private ApiHandle<?> failed;
  private ApiHandle<?> errorOf;
  private String errorSource;
  private int errorStatus;
  private String errorText = "";
  private int x;
  private int y;
  private int w;

  PaneState() {
    retry = new Button(Lang.get("react.client.load.retry"), Glyph.RESET, this::retry);
  }

  /** True when {@code handle} holds a value to draw; otherwise draws its state in the rectangle and returns false. */
  boolean ready(UiDraw draw, RenderContext context, ApiHandle<?> handle, int left, int top, int width, int height) {
    if (handle == null) {
      loading(draw, context, left, top, width, height);
      return false;
    }
    ApiHandle.State state = handle.state();
    if (handle.value() != null) {
      failed = null;
      return true;
    }
    if (state == ApiHandle.State.ERROR) {
      error(draw, context, handle, left, top, width);
      return false;
    }
    loading(draw, context, left, top, width, height);
    return false;
  }

  void loading(UiDraw draw, RenderContext context, int left, int top, int width, int height) {
    failed = null;
    Theme theme = context.theme();
    Skeleton.rows(draw, left, top, width, height, Tokens.ROW, theme);
    Skeleton.sweep(draw, left, top - 1, width, theme, context.nowMs());
  }

  /** A sentence naming why there is nothing, wrapped to the width. */
  void empty(UiDraw draw, RenderContext context, String text, int left, int top, int width) {
    failed = null;
    sentence(draw, context.theme(), null, text, left, top, width, context.theme().sub());
  }

  private void error(UiDraw draw, RenderContext context, ApiHandle<?> handle, int left, int top, int width) {
    Theme theme = context.theme();
    int status = handle.status();
    boolean refused = status == 401 || status == 403;
    String source = handle.error();
    if (handle != errorOf || status != errorStatus || source != errorSource) {
      errorOf = handle;
      errorStatus = status;
      errorSource = source;
      String message = source.isEmpty() ? Lang.get("react.client.load.unreachable") : source;
      errorText = status > 0 && !refused ? status + "  " + message : message;
    }
    int bottom = sentence(draw, theme, refused ? Glyph.LOCK : Glyph.BAD, errorText, left, top, width,
        refused ? theme.sub() : Tokens.BAD);
    if (refused) {
      failed = null;
      return;
    }
    failed = handle;
    x = left + Tokens.GRID;
    y = bottom + Tokens.GRID;
    w = Math.min(width - 2 * Tokens.GRID, RETRY_W);
    retry.bounds(x, y, w, Tokens.ROW_CONTROL);
    retry.render(draw, context);
  }

  private int sentence(UiDraw draw, Theme theme, Glyph glyph, String text, int left, int top, int width, int ink) {
    int textX = left + Tokens.GRID + (glyph == null ? 0 : GLYPH + Tokens.GRID);
    int textW = Math.max(1, left + width - Tokens.GRID - textX);
    if (text != wrapped || textW != wrappedW) {
      wrap(draw, text, textW);
    }
    int lineY = top + Tokens.GRID;
    if (glyph != null) {
      draw.glyph(glyph, left + Tokens.GRID, lineY + 1, GLYPH, ink);
    }
    for (int index = 0; index < lines.size(); index++) {
      draw.text(lines.get(index), textX, lineY, glyph == null ? ink : theme.text(), UiFont.BODY);
      lineY += Tokens.ROW_FACT;
    }
    return lineY;
  }

  private void wrap(UiDraw draw, String text, int width) {
    wrapped = text;
    wrappedW = width;
    lines.clear();
    StringBuilder line = new StringBuilder();
    for (String word : text.split(" ")) {
      String candidate = line.length() == 0 ? word : line + " " + word;
      if (line.length() > 0 && draw.textWidth(candidate, UiFont.BODY) > width) {
        lines.add(line.toString());
        line.setLength(0);
        line.append(word);
      } else {
        line.setLength(0);
        line.append(candidate);
      }
    }
    if (line.length() > 0) {
      lines.add(line.toString());
    }
  }

  private void retry() {
    if (failed != null) {
      failed.invalidate();
      failed = null;
    }
  }

  boolean mouse(UiMouseEvent event) {
    return failed != null && retry.mouse(event);
  }
}
