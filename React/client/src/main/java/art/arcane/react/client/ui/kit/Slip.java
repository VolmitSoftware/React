package art.arcane.react.client.ui.kit;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

/**
 * Request feedback in the status line, right-aligned in permanent room so it never covers content. A pending verb
 * waits for the server; an answer holds for {@link Tokens#SLIP_HOLD_MS}, then fades. A pending request with no answer
 * after {@link Tokens#REQUEST_TIMEOUT_MS} turns into an error.
 */
public final class Slip extends Component {
  /** What the slip shows. */
  public enum Kind {
    NONE,
    PENDING,
    OK,
    ERROR,
    INFO
  }

  private static final int GLYPH = 6;
  private final TextFit fit = new TextFit();
  private Kind kind = Kind.NONE;
  private String text = "";
  private long sinceMs = Long.MIN_VALUE;

  public void pending(String verb) {
    show(Kind.PENDING, verb);
  }

  public void ok(String message) {
    show(Kind.OK, message);
  }

  public void error(String message) {
    show(Kind.ERROR, message);
  }

  public void info(String message) {
    show(Kind.INFO, message);
  }

  /** The request could not be sent at all. */
  public void notConnected() {
    error(Lang.get("react.client.ui.not_connected"));
  }

  public void clear() {
    kind = Kind.NONE;
    text = "";
  }

  public Kind kind() {
    return kind;
  }

  public String text() {
    return text;
  }

  private void show(Kind next, String message) {
    kind = next;
    text = message == null ? "" : message;
    sinceMs = Motion.now();
  }

  /** Ages the slip: times out a pending request and drops a faded answer. */
  public void tick(long nowMs) {
    if (kind == Kind.PENDING && nowMs - sinceMs >= Tokens.REQUEST_TIMEOUT_MS) {
      kind = Kind.ERROR;
      text = Lang.get("react.client.ui.no_answer");
      sinceMs = nowMs;
    } else if (kind != Kind.NONE && kind != Kind.PENDING
        && nowMs - sinceMs >= Tokens.SLIP_HOLD_MS + Tokens.SLIP_OUT_MS) {
      clear();
    }
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    long now = context.nowMs();
    tick(now);
    if (kind == Kind.NONE) {
      return;
    }
    Theme theme = context.theme();
    float alpha = 1.0F;
    long age = now - sinceMs;
    if (kind != Kind.PENDING && age > Tokens.SLIP_HOLD_MS) {
      alpha = 1.0F - Math.min(1.0F, (age - Tokens.SLIP_HOLD_MS) / (float) Tokens.SLIP_OUT_MS);
    }
    float rise = 1.0F - Motion.Ease.outCubic(Motion.progress(sinceMs, Tokens.SLIP_IN_MS));
    int ink = Chrome.fade(kind == Kind.ERROR ? Tokens.BAD : kind == Kind.OK ? Tokens.GOOD : theme.text(), alpha);
    String shown = fit.fit(draw, 0, text, Math.max(0, w - GLYPH - Tokens.GRID), UiFont.CAPTION, false);
    int textW = draw.textWidth(shown, UiFont.CAPTION);
    int top = y + Math.round(rise * 4.0F);
    int textX = x + w - textW;
    draw.text(shown, textX, Chrome.middle(draw, top, h, UiFont.CAPTION), Chrome.fade(theme.text(), alpha),
        UiFont.CAPTION);
    int glyphX = textX - Tokens.GRID - GLYPH;
    int glyphY = top + (h - GLYPH) / 2;
    if (kind == Kind.OK) {
      draw.glyph(Glyph.CHECK, glyphX, glyphY, GLYPH, ink);
    } else if (kind == Kind.ERROR) {
      draw.glyph(Glyph.CLOSE, glyphX, glyphY, GLYPH, ink);
    } else {
      draw.fill(glyphX + 2, glyphY + 2, glyphX + 4, glyphY + 4, ink);
    }
  }
}
