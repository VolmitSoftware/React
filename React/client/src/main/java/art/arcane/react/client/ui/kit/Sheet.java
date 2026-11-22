package art.arcane.react.client.ui.kit;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;

/**
 * The one modal: a title, an optional consequence line, and CANCEL with the action, over a scrim. Focus starts on
 * CANCEL. Escape or a press outside cancels. Its bounds are the area it centres in and covers with the scrim.
 */
public final class Sheet extends Component {
  public static final int WIDTH = 232;
  private static final int BUTTON_W = 72;
  private final Button cancel = new Button(Lang.get("react.client.ui.cancel"), null, this::dismiss);
  private final Button confirm = new Button("", null, this::confirmed);
  private final FocusChain chain = new FocusChain().add(cancel).add(confirm);
  private final TextFit fit = new TextFit();
  private String title = "";
  private String body = "";
  private Runnable onConfirm = () -> {
  };
  private boolean open;
  private int boxX;
  private int boxY;
  private int boxW;
  private int boxH;

  /** Opens the sheet; {@code bodyText} may be empty. */
  public void open(String titleText, String bodyText, String actionLabel, ButtonWeight weight, Runnable confirmed) {
    title = titleText == null ? "" : titleText;
    body = bodyText == null ? "" : bodyText;
    confirm.label(actionLabel);
    confirm.weight(weight);
    onConfirm = confirmed;
    open = true;
    chain.focus(cancel, true);
  }

  public void dismiss() {
    open = false;
    chain.blur();
  }

  public boolean isOpen() {
    return open;
  }

  /** The focused button: the cancel button until the player moves focus. */
  public Button focusedButton() {
    return (Button) chain.current();
  }

  private void confirmed() {
    open = false;
    chain.blur();
    onConfirm.run();
  }

  private void layout() {
    boxW = Math.min(WIDTH, w - 2 * Tokens.PAD);
    boxH = Tokens.PAD + Tokens.ROW + (body.isEmpty() ? 0 : Tokens.ROW) + Tokens.GRID + Tokens.ROW_CONTROL + Tokens.PAD;
    boxX = x + (w - boxW) / 2;
    boxY = y + (h - boxH) / 2;
    int buttonsY = boxY + boxH - Tokens.PAD - Tokens.ROW_CONTROL;
    int right = boxX + boxW - Tokens.PAD;
    confirm.bounds(right - BUTTON_W, buttonsY, BUTTON_W, Tokens.ROW_CONTROL);
    cancel.bounds(right - 2 * BUTTON_W - Tokens.GRID, buttonsY, BUTTON_W, Tokens.ROW_CONTROL);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (!open) {
      return;
    }
    layout();
    Theme theme = context.theme();
    draw.fill(x, y, x + w, y + h, Tokens.SCRIM);
    context.skin().overlay(draw, boxX, boxY, boxW, boxH, theme, FrameRole.DIALOG);
    int textW = boxW - 2 * Tokens.PAD;
    draw.text(fit.fit(draw, 0, title, textW, UiFont.BODY, true), boxX + Tokens.PAD, boxY + Tokens.PAD, theme.text(),
        UiFont.BODY, true);
    if (!body.isEmpty()) {
      draw.text(fit.fit(draw, 1, body, textW, UiFont.BODY, false), boxX + Tokens.PAD, boxY + Tokens.PAD + Tokens.ROW,
          theme.sub(), UiFont.BODY);
    }
    cancel.render(draw, context);
    confirm.render(draw, context);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (!open) {
      return false;
    }
    if (cancel.mouse(event) || confirm.mouse(event)) {
      return true;
    }
    if (event.action() == UiMouseEvent.Action.PRESS
        && !(event.x() >= boxX && event.x() < boxX + boxW && event.y() >= boxY && event.y() < boxY + boxH)) {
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
    if (down(event) && event.key() == UiKeys.ESCAPE) {
      dismiss();
      return true;
    }
    chain.key(event);
    return true;
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return open;
  }
}
