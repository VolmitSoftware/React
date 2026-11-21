package art.arcane.react.client.screen.operate;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;

/** A modal question over a tab. While open it takes all input; confirming hands back the stored code and argument. */
final class ConfirmBox {
  static final int CANCEL = -2;
  static final int OK = -3;
  private static final int W = 220;
  private static final int H = 64;

  private final String cancel = Lang.get("react.client.operate.cancel");
  private String title = "";
  private String detail = "";
  private String action = "";
  private int code;
  private int arg;
  private boolean open;

  void open(String titleText, String detailText, String actionLabel, int actionCode, int actionArg) {
    title = titleText;
    detail = detailText == null ? "" : detailText;
    action = actionLabel;
    code = actionCode;
    arg = actionArg;
    open = true;
  }

  boolean isOpen() {
    return open;
  }

  int code() {
    return code;
  }

  int arg() {
    return arg;
  }

  void close() {
    open = false;
  }

  void render(UiDraw draw, RenderContext context, Hits hits, int x, int y, int w, int h, Fitter fitter) {
    if (!open) {
      return;
    }
    Theme theme = context.theme();
    hits.add(x, y, w, h, CANCEL, 0);
    draw.fill(x, y, x + w, y + h, Tokens.alpha(theme.panel() & 0xFFFFFF, 0.72F));
    int boxW = Math.min(W, w - 16);
    int bx = x + (w - boxW) / 2;
    int by = y + (h - H) / 2;
    hits.add(bx, by, boxW, H, Hits.NONE, 0);
    context.skin().frame(draw, bx, by, boxW, H, theme, FrameRole.DIALOG);
    draw.glyph(Glyph.WARN, bx + 8, by + 9, 9, Tokens.WARN);
    draw.text(fitter.fit(draw, title, boxW - 30, UiFont.BODY, true, context.style()), bx + 21, by + 9, theme.text(),
        UiFont.BODY, true);
    if (!detail.isEmpty()) {
      draw.text(fitter.fit(draw, detail, boxW - 30, UiFont.CAPTION, false, context.style()), bx + 21, by + 21,
          theme.sub(), UiFont.CAPTION);
    }
    int okW = Paint.buttonWidth(draw, action, null);
    int cancelW = Paint.buttonWidth(draw, cancel, null);
    int buttonY = by + H - Paint.BUTTON_H - 8;
    Paint.button(draw, context, hits, bx + boxW - 8 - okW, buttonY, okW, Paint.BUTTON_H, action, null, true, false, OK, 0);
    Paint.button(draw, context, hits, bx + boxW - 12 - okW - cancelW, buttonY, cancelW, Paint.BUTTON_H, cancel, null,
        true, false, CANCEL, 0);
  }

  /** Enter confirms and Escape cancels; returns {@link #OK}, {@link #CANCEL}, or 0 for other keys. */
  int key(UiKeyEvent event) {
    if (!open || event.action() == UiKeyEvent.Action.RELEASE) {
      return 0;
    }
    if (event.key() == UiKeys.ENTER || event.key() == UiKeys.KP_ENTER) {
      return OK;
    }
    if (event.key() == UiKeys.ESCAPE) {
      return CANCEL;
    }
    return 0;
  }
}
