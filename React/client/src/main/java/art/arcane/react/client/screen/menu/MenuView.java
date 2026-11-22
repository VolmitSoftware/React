package art.arcane.react.client.screen.menu;

import art.arcane.react.client.screen.controls.MenuModel;
import art.arcane.react.client.screen.operate.Fitter;
import art.arcane.react.client.screen.operate.Paint;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.Set;

/** The layout of one kind of menu screen. A view keeps its own scroll, filters and drafts across server updates. */
abstract class MenuView {
  static final int ICON = 16;
  private static final int SCROLL_STEP = 22;

  protected final Fitter fit = new Fitter();
  protected final Fitter fitSub = new Fitter();
  protected final Fitter fitValue = new Fitter();
  protected MenuModel model;
  protected int scroll;
  protected int contentHeight;
  protected int listY;
  protected int listH;
  protected int listX;
  protected int listW;
  protected int rowStep = 20;

  /** A new server screen for this view; {@code same} when it replaces one of the same view. */
  void model(MenuScreen menu, MenuModel next, boolean same) {
    model = next;
    if (!same) {
      scroll = 0;
    }
    refresh(menu, same);
  }

  /** Rebuilds what the view derives from {@link #model}. */
  abstract void refresh(MenuScreen menu, boolean same);

  abstract void render(MenuScreen menu, UiDraw draw, RenderContext context, int x, int y, int w, int h);

  /** Sampler ids whose live values the view shows. */
  Set<String> samplers() {
    return Set.of();
  }

  void act(MenuScreen menu, int code, int arg) {
  }

  /** The draft that edits {@code tile}, or null. */
  Draft draft(MenuModel.Tile tile) {
    return null;
  }

  /** The player submitted {@code draft}. */
  void submit(MenuScreen menu, Draft draft) {
  }

  boolean scroll(double mouseX, double mouseY, double amount) {
    if (mouseX < listX || mouseY < listY || mouseX >= listX + listW || mouseY >= listY + listH) {
      return false;
    }
    scrollBy((int) Math.round(-amount * SCROLL_STEP));
    return true;
  }

  /** Scrolls one row towards {@code direction}; false when the list is already at that end. */
  boolean nudge(int direction) {
    int before = scroll;
    scrollBy(direction * rowStep);
    return scroll != before;
  }

  /** Scrolls so that {@code y}, a point focused from the keyboard, sits inside the list. */
  void reveal(double y) {
    if (listH <= 0 || y < listY - 200 || y > listY + listH + 200) {
      return;
    }
    if (y < listY + 4) {
      scrollBy((int) Math.floor(y - listY - rowStep));
    } else if (y > listY + listH - 4) {
      scrollBy((int) Math.ceil(y - (listY + listH) + rowStep));
    }
  }

  protected void scrollBy(int delta) {
    int max = Math.max(0, contentHeight - listH);
    scroll = Math.max(0, Math.min(max, scroll + delta));
  }

  /** Marks the scrolling list area for this frame. */
  protected void list(int x, int y, int w, int h, int content) {
    listX = x;
    listY = y;
    listW = w;
    listH = h;
    contentHeight = content;
    scrollBy(0);
  }

  /** A thin scroll indicator along the list's right edge. */
  protected void scrollbar(UiDraw draw, Theme theme) {
    if (contentHeight <= listH || listH <= 0) {
      return;
    }
    int x = listX + listW - 2;
    int thumb = Math.max(12, listH * listH / contentHeight);
    int top = listY + (listH - thumb) * scroll / Math.max(1, contentHeight - listH);
    draw.fill(x, listY, x + 1, listY + listH, theme.faint());
    draw.fill(x - 1, top, x + 1, top + thumb, theme.dim());
  }

  /** A caption-sized section heading. */
  protected static void caption(UiDraw draw, Theme theme, String text, int x, int y) {
    Paint.caption(draw, theme, text, x, y);
  }

  /** A row background in the style's manner: tiles for SLAB, a rule for STRIP, hover only for WIRE. */
  protected static void rowBack(UiDraw draw, RenderContext context, int x, int y, int w, int h, boolean hover,
                                boolean selected) {
    Theme theme = context.theme();
    if (context.style() == Style.SLAB) {
      context.skin().tile(draw, x, y, w, h, theme, 0);
    }
    if (selected) {
      draw.fill(x, y, x + w, y + h, theme.dim());
    } else if (hover) {
      draw.fill(x, y, x + w, y + h, theme.faint());
    }
    if (context.style() == Style.STRIP) {
      draw.hairlineH(x, x + w, y + h - 1, theme.faint());
    }
    if (selected && context.style() != Style.SLAB) {
      Chrome.lineV(draw, x, y, y + h, Chrome.emphasis(draw), theme.line());
    }
  }

  protected static int textY(UiDraw draw, int y, int h, UiFont font) {
    return Chrome.middle(draw, y, h, font);
  }

  /** {@code text} right-aligned at {@code right}. */
  protected static void right(UiDraw draw, String text, int right, int y, int argb, UiFont font, boolean strong) {
    draw.text(text, right - draw.textWidth(text, font, strong), y, argb, font, strong);
  }

  protected static int width(UiDraw draw, String label) {
    return draw.textWidth(label, UiFont.BODY, true) + 12;
  }

  protected static int width(UiDraw draw, String label, boolean glyph) {
    return width(draw, label) + (glyph ? 11 : 0);
  }

  protected static boolean hover(RenderContext context, int x, int y, int w, int h) {
    return Paint.hover(context, x, y, w, h);
  }
}
