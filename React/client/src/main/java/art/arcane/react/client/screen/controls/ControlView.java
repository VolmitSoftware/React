package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Pane;
import art.arcane.react.client.ui.kit.Skeleton;
import art.arcane.react.client.ui.kit.TextFit;

import java.util.List;

/**
 * One leaf of the CONTROLS tree: what fills the stage and the inspector. The place lays out the panes and hands
 * their bodies over every frame; the view draws into them and takes the input aimed at them. {@link #navigate} gets
 * the route segments below the leaf, and {@link #rest} gives them back as the view's state changes.
 */
abstract class ControlView {
  static final int PANE_STAGE = 1;
  static final int PANE_INSPECTOR = 2;

  protected final ControlsHost host;
  private final TextFit lineFit = new TextFit();
  protected int sx;
  protected int sy;
  protected int sw;
  protected int sh;
  protected int sFoot;
  protected int ix;
  protected int iy;
  protected int iw;
  protected int ih;
  protected int iFoot;
  protected int iHead;

  protected ControlView(ControlsHost host) {
    this.host = host;
  }

  abstract String stageTitle();

  String stageMeta() {
    return "";
  }

  abstract String inspectorTitle();

  String inspectorMeta() {
    return "";
  }

  boolean stageFoot() {
    return false;
  }

  boolean inspectorFoot() {
    return false;
  }

  /** Takes the pane rectangles for this frame. */
  final void bounds(Pane stage, Pane inspector) {
    sx = stage.bodyX();
    sy = stage.bodyY();
    sw = stage.bodyW();
    sh = stage.bodyH();
    sFoot = stage.footY();
    ix = inspector.bodyX();
    iy = inspector.bodyY();
    iw = inspector.bodyW();
    ih = inspector.bodyH();
    iFoot = inspector.footY();
    iHead = inspector.y();
    layout();
  }

  /** Places the view's components in the rectangles {@link #bounds} took. */
  abstract void layout();

  abstract void renderStage(UiDraw draw, RenderContext context);

  abstract void renderInspector(UiDraw draw, RenderContext context);

  /** Draws above both panes: popovers and dropdowns. */
  void renderOverlay(UiDraw draw, RenderContext context) {
  }

  abstract boolean mouse(UiMouseEvent event);

  boolean scroll(double mouseX, double mouseY, double amount) {
    return false;
  }

  /** A key for {@code pane}, {@link #PANE_STAGE} or {@link #PANE_INSPECTOR}. */
  abstract boolean key(UiKeyEvent event, int pane);

  boolean character(int codePoint, int modifiers) {
    return false;
  }

  /** The route below this leaf asks for {@code rest}. */
  abstract void navigate(List<String> rest, Route route);

  /** The route segments below this leaf for what the view shows now. */
  abstract List<String> rest();

  /** Crumb labels for {@link #rest()}, one per segment. */
  abstract List<String> crumbs();

  /** Escape inside the view: true when it closed something of its own. */
  boolean back() {
    return false;
  }

  /** The stage selection was committed by the keyboard; the inspector takes focus when true. */
  boolean deeper() {
    return true;
  }

  void opened() {
  }

  void closed() {
  }

  /** A scripted check; null when the command is not this view's. */
  String qa(String command, String[] args) {
    return null;
  }

  /** Skeleton rows where content is still loading. */
  protected static void loading(UiDraw draw, RenderContext context, int x, int y, int w, int h) {
    Theme theme = context.theme();
    Skeleton.sweep(draw, x, y - 1, w, theme, context.nowMs());
    Skeleton.rows(draw, x, y, w, h, Tokens.ROW, theme);
  }

  /** One wrapped sentence naming why a pane is empty or refused, with its glyph. */
  protected final void line(UiDraw draw, RenderContext context, Glyph glyph, String text, int x, int y, int w) {
    Theme theme = context.theme();
    int left = x + Tokens.GRID;
    if (glyph != null) {
      draw.glyph(glyph, left, y + (Tokens.ROW - 6) / 2, 6, theme.sub());
      left += 6 + Tokens.GRID;
    }
    draw.text(lineFit.fit(draw, 0, text, Math.max(0, x + w - left - Tokens.GRID), UiFont.BODY, false), left,
        Chrome.middle(draw, y, Tokens.ROW, UiFont.BODY), theme.sub(), UiFont.BODY);
  }

  protected static String role(String key) {
    return Lang.get("react.client.controls.needs." + key);
  }

  protected static boolean inside(double px, double py, int x, int y, int w, int h) {
    return px >= x && py >= y && px < x + w && py < y + h;
  }
}
