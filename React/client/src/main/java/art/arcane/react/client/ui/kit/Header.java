package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;

/** A frame header row: title, trailing value, and the theme chip that cycles the theme on click. */
public final class Header extends Component {
  /** Width of the theme chip: the glyph, a gap and one pip per theme. */
  public static final int CHIP_W = 24;
  private static final int GLYPH = 8;
  private static final int PIP = 2;
  private final Fade chipHover = new Fade(Tokens.HOVER_MS);
  private final TextFit fit = new TextFit();
  private String title;
  private String value = "";
  private boolean chip = true;

  public Header(String title) {
    this.title = title;
  }

  public void title(String text) {
    title = text;
  }

  public void value(String text) {
    value = text;
  }

  /** Shows or hides the theme chip. */
  public void chip(boolean shown) {
    chip = shown;
  }

  public boolean chipContains(double px, double py) {
    return chip && px >= x + w - CHIP_W && px < x + w && py >= y && py < y + h;
  }

  @Override
  public boolean focusable() {
    return chip;
  }

  @Override
  public boolean activate() {
    if (!chip) {
      return false;
    }
    Tokens.cycleTheme();
    return true;
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    int right = chip ? x + w - CHIP_W - Tokens.PAD : x + w;
    context.skin().header(draw, x, y, right - x, h, theme, title);
    if (!value.isEmpty()) {
      int titleWidth = draw.textWidth(title, UiFont.TITLE, true);
      String shown = fit.fit(draw, 0, value, Math.max(0, right - x - titleWidth - Tokens.PAD), UiFont.BODY, false);
      int width = draw.textWidth(shown, UiFont.BODY);
      draw.text(shown, right - width, Chrome.middle(draw, y, h, UiFont.BODY), theme.sub(), UiFont.BODY);
    }
    if (chip) {
      renderChip(draw, context, theme);
    }
  }

  private void renderChip(UiDraw draw, RenderContext context, Theme theme) {
    int left = x + w - CHIP_W;
    float hover = chipHover.update(context.nowMs(), chipContains(context.mouseX(), context.mouseY()));
    if (hover > 0.0F) {
      draw.fill(left - 2, y + 2, x + w, y + h - 2, Chrome.fade(theme.faint(), hover));
    }
    int top = y + (h - GLYPH) / 2;
    draw.glyph(Glyph.THEME, left, top, GLYPH, theme.line());
    int index = Theme.ALL.indexOf(context.look().theme());
    int pipX = left + GLYPH + 3;
    int pipY = y + (h - PIP) / 2;
    for (int pip = 0; pip < Theme.ALL.size(); pip++) {
      int px = pipX + pip * (PIP + 1);
      draw.fill(px, pipY, px + PIP, pipY + PIP, pip == index ? theme.line() : theme.dim());
    }
    if (showsFocus()) {
      Chrome.focusRing(draw, left - 2, y + 2, CHIP_W + 2, h - 4, theme);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() == UiMouseEvent.Action.PRESS && event.button() == 0 && chipContains(event.x(), event.y())) {
      Tokens.cycleTheme();
      return true;
    }
    return false;
  }
}
