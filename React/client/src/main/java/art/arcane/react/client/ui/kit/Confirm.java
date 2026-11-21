package art.arcane.react.client.ui.kit;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

/**
 * A modal confirmation for a destructive action over a dimmed screen; it consumes all input while open. Escape or a
 * click outside cancels, Enter confirms, Tab moves between the two buttons. Focus starts on Cancel.
 */
public final class Confirm extends Component {
  public static final int DIALOG_W = 200;
  public static final int DIALOG_H = 64;
  private static final int BUTTON_W = 72;
  private static final int BUTTON_H = 16;
  private final Frame frame = new Frame("", FrameRole.DIALOG);
  private final Button cancel = new Button(Lang.get("react.client.ui.cancel"), null, this::dismiss);
  private final Button confirm = new Button("", Glyph.WARN, this::confirmed);
  private final FocusChain chain = new FocusChain().add(cancel).add(confirm);
  private final TextFit fit = new TextFit();
  private String title = "";
  private Runnable onConfirm = () -> {
  };
  private boolean open;

  public void open(String titleText, String actionLabel, Runnable confirmed) {
    title = titleText;
    confirm.label(actionLabel);
    onConfirm = confirmed;
    open = true;
    frame.open(Motion.now());
    chain.focus(cancel, true);
  }

  public void dismiss() {
    open = false;
    chain.blur();
  }

  public boolean isOpen() {
    return open;
  }

  private void confirmed() {
    open = false;
    chain.blur();
    onConfirm.run();
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (!open) {
      return;
    }
    draw.fill(x, y, x + w, y + h, Tokens.SCRIM);
    int dialogW = Math.min(DIALOG_W, w - 2 * Tokens.PAD);
    int left = x + (w - dialogW) / 2;
    int top = y + (h - DIALOG_H) / 2;
    frame.bounds(left, top, dialogW, DIALOG_H);
    frame.header().chip(false);
    frame.render(draw, context);
    frame.beginContent(draw);
    String shown = fit.fit(draw, 0, title, frame.contentW(), UiFont.BODY, true);
    draw.text(shown, frame.contentX(), frame.contentY(), context.theme().text(), UiFont.BODY, true);
    int buttonsY = top + DIALOG_H - Tokens.PAD - BUTTON_H;
    int right = left + dialogW - Tokens.PAD;
    confirm.bounds(right - BUTTON_W, buttonsY, BUTTON_W, BUTTON_H);
    cancel.bounds(right - 2 * BUTTON_W - 4, buttonsY, BUTTON_W, BUTTON_H);
    cancel.render(draw, context);
    confirm.render(draw, context);
    frame.endContent(draw, context);
    Chrome.lineAbove(draw, confirm.x(), confirm.x() + BUTTON_W, buttonsY + BUTTON_H, 1, Tokens.BAD);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!open) {
      return false;
    }
    chain.mouse(event);
    if (cancel.mouse(event) || confirm.mouse(event)) {
      return true;
    }
    if (event.action() == UiMouseEvent.Action.PRESS && !frame.contains(event.x(), event.y())) {
      dismiss();
    }
    return true;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return open;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (!open) {
      return false;
    }
    if (down(event)) {
      if (event.key() == UiKeys.ESCAPE) {
        dismiss();
        return true;
      }
      if (event.key() == UiKeys.ENTER || event.key() == UiKeys.KP_ENTER) {
        if (chain.current() == cancel) {
          dismiss();
        } else {
          confirmed();
        }
        return true;
      }
    }
    chain.key(event);
    return true;
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return open;
  }
}
