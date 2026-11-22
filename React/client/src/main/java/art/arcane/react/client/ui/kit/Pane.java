package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.Locale;

/**
 * One pane of a split: a {@link Tokens#PANE_HEAD} head with the caption at the left and a count or total at the right,
 * a body, and a {@link Tokens#ROW_CONTROL} foot when the pane ever holds actions. The foot is reserved whether or not
 * its buttons are enabled. The pane draws its chrome and head; the body is the owner's.
 */
public class Pane extends Component {
  private final PaneRole role;
  private final boolean foot;
  private final TextFit fit = new TextFit();
  private String title = "";
  private String meta = "";
  private boolean leftEdge;
  private boolean rightEdge;

  public Pane(PaneRole role, boolean foot) {
    this.role = role;
    this.foot = foot;
    leftEdge = role == PaneRole.INSPECTOR;
  }

  /**
   * Which sides draw the skin's separator, in the middle of the gutter. An inspector starts with its left edge on;
   * {@link Columns#place} sets both from the split.
   */
  public void edges(boolean left, boolean right) {
    leftEdge = left;
    rightEdge = right;
  }

  public boolean leftEdge() {
    return leftEdge;
  }

  public boolean rightEdge() {
    return rightEdge;
  }

  public PaneRole role() {
    return role;
  }

  public boolean hasFoot() {
    return foot;
  }

  /** The caption; shown upper case. */
  public void title(String text) {
    title = text == null ? "" : text.toUpperCase(Locale.ROOT);
  }

  public String title() {
    return title;
  }

  /** The count or total at the head's right end. */
  public void meta(String text) {
    meta = text == null ? "" : text;
  }

  public String meta() {
    return meta;
  }

  public int bodyX() {
    return x;
  }

  public int bodyY() {
    return y + Tokens.PANE_HEAD;
  }

  public int bodyW() {
    return w;
  }

  public int bodyH() {
    return Math.max(0, h - Tokens.PANE_HEAD - (foot ? Tokens.ROW_CONTROL : 0));
  }

  /** The top of the foot, or the bottom of the pane when it has none. */
  public int footY() {
    return y + h - (foot ? Tokens.ROW_CONTROL : 0);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    if (w <= 0 || h <= 0) {
      return;
    }
    Theme theme = context.theme();
    Skin skin = context.skin();
    skin.pane(draw, x, y, w, h, theme, role);
    if (leftEdge) {
      skin.paneEdge(draw, x - Tokens.GUTTER / 2, y, y + h, theme);
    }
    if (rightEdge) {
      skin.paneEdge(draw, x + w + Tokens.GUTTER / 2, y, y + h, theme);
    }
    skin.paneHead(draw, x, y, w, Tokens.PANE_HEAD, theme);
    int ink = skin.headInk(theme);
    int textY = Chrome.middle(draw, y, Tokens.PANE_HEAD, UiFont.CAPTION);
    int metaW = draw.textWidth(meta, UiFont.CAPTION);
    if (!meta.isEmpty()) {
      draw.text(meta, x + w - Tokens.GRID - metaW, textY, ink, UiFont.CAPTION);
    }
    String shown = fit.fit(draw, 0, title, Math.max(0, w - 3 * Tokens.GRID - metaW), UiFont.CAPTION, false);
    draw.text(shown, x + Tokens.GRID, textY, ink, UiFont.CAPTION);
  }
}
