package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Reserve;

import java.util.List;

/**
 * HUD edit's one bar: the layouts menu, add, undo, redo, hide, delete and done. It sits at the bottom centre above the
 * hotbar and moves out of the way of the selected widget, its handles and the strip: to the top centre, a corner or an
 * edge, shrinking to one row of glyphs, then two rows, then a column two glyphs wide when the labelled bar does not
 * fit.
 */
final class HudDock {
  static final int H = Tokens.ROW_CONTROL;
  private static final int PAD = 2;
  private static final int GAP = 2;
  private static final int GLYPH_W = 12;
  private static final int SPOTS = 10;
  /** A button's width in the glyph form. */
  private static final int COMPACT_W = 18;
  static final int FULL = 0;
  static final int GLYPHS = 1;
  static final int STACKED = 2;
  static final int COLUMN = 3;
  /** Buttons per row in each form; the labelled form is one row. */
  private static final int[] PER_ROW = {7, 7, 4, 2};
  private static final Glyph[] FULL_FORM = {Glyph.EXPAND, Glyph.PLUS, null, null, null, null, null};
  private static final Glyph[] GLYPH_FORM = {Glyph.EXPAND, Glyph.PLUS, Glyph.UNDO, Glyph.REDO, Glyph.EYE_OFF,
      Glyph.DELETE, Glyph.CHECK};
  /** The layout name slot holds this many characters before it cuts the name. */
  private static final String LAYOUT_SAMPLE = "Diagnostics";

  final HudRect rect = new HudRect();
  private final Button layouts;
  private final Button add;
  private final Button undo;
  private final Button redo;
  private final Button hide;
  private final Button delete;
  private final Button done;
  private final List<Button> buttons;
  private final String hideLabel = Lang.get("react.client.hud.edit.hide");
  private final String showLabel = Lang.get("react.client.hud.edit.show");
  private final String[] labels;
  private final int[] widths = new int[7];
  private int form;

  HudDock(Runnable onLayouts, Runnable onAdd, Runnable onUndo, Runnable onRedo, Runnable onHide, Runnable onDelete,
      Runnable onDone) {
    layouts = new Button("", Glyph.EXPAND, onLayouts);
    add = new Button(Lang.get("react.client.hud.edit.add"), Glyph.PLUS, onAdd);
    undo = new Button(Lang.get("react.client.hud.edit.undo"), null, onUndo);
    redo = new Button(Lang.get("react.client.hud.edit.redo"), null, onRedo);
    hide = new Button(hideLabel, null, onHide);
    delete = new Button(Lang.get("react.client.hud.edit.remove"), null, onDelete);
    done = new Button(Lang.get("react.client.hud.edit.done"), null, onDone);
    done.weight(ButtonWeight.PRIMARY);
    buttons = List.of(layouts, add, undo, redo, hide, delete, done);
    labels = new String[buttons.size()];
    for (int index = 0; index < labels.length; index++) {
      labels[index] = buttons.get(index).label();
    }
  }

  List<Button> buttons() {
    return buttons;
  }

  /** {@link #FULL}, {@link #GLYPHS}, {@link #STACKED} or {@link #COLUMN}, as last laid out. */
  int form() {
    return form;
  }

  /**
   * Sizes the buttons and places the bar clear of {@code guard} (the selected widget with its handles) and
   * {@code strip}; both are null when nothing is selected. {@code others} are the other widgets, which the bar avoids
   * when it can.
   */
  void layout(HudKeepOut keepOut, HudRect guard, HudRect strip, List<HudRect> others,
      String layoutName, boolean canUndo, boolean canRedo, boolean hidden) {
    hide.label(hidden ? showLabel : hideLabel);
    undo.enabled(canUndo);
    redo.enabled(canRedo);
    hide.enabled(guard != null);
    delete.enabled(guard != null);
    int full = 2 * PAD - GAP;
    for (int index = 0; index < buttons.size(); index++) {
      widths[index] = Reserve.text(index == 0 ? LAYOUT_SAMPLE : index == 4 ? longest(hideLabel, showLabel)
          : labels[index], UiFont.BODY) + 12 + (index < 2 ? GLYPH_W : 0);
      full += widths[index] + GAP;
    }
    form = place(keepOut, full, guard, strip, others, rect);
    boolean glyphs = form != FULL;
    int controlH = H - 2 * PAD;
    int buttonX = rect.x + PAD;
    int buttonY = rect.y + PAD;
    for (int index = 0; index < buttons.size(); index++) {
      Button button = buttons.get(index);
      String label = index == 0 ? layoutName : index == 4 ? hide.label() : labels[index];
      button.label(glyphs ? "" : label);
      button.glyph(glyphs ? (index == 4 && hidden ? Glyph.EYE : GLYPH_FORM[index]) : FULL_FORM[index]);
      if (index > 0 && index % PER_ROW[form] == 0) {
        buttonX = rect.x + PAD;
        buttonY += controlH + GAP;
      }
      int buttonW = glyphs ? COMPACT_W : widths[index];
      button.bounds(buttonX, buttonY, buttonW, controlH);
      buttonX += buttonW + GAP;
    }
  }

  /** The bar's width in {@code form}; {@code fullW} is the labelled bar's. */
  static int width(int form, int fullW) {
    return form == FULL ? fullW : 2 * PAD + PER_ROW[form] * (COMPACT_W + GAP) - GAP;
  }

  /** The bar's height in {@code form}. */
  static int height(int form) {
    int rows = (7 + PER_ROW[form] - 1) / PER_ROW[form];
    return 2 * PAD + rows * (H - 2 * PAD + GAP) - GAP;
  }

  /**
   * Puts the bar into {@code out} and returns its form: {@link #FULL} with labels ({@code fullW} wide), {@link #GLYPHS}
   * in one row, {@link #STACKED} in two rows of glyphs, or {@link #COLUMN} two glyphs wide. Spots in order: bottom
   * centre above the hotbar, top centre under the boss bars, the bottom and top corners, the top and bottom edges, then
   * the left and right edges at mid height. A spot must stay on screen and clear of the crosshair, {@code guard} and
   * {@code strip}. The first form, in that order, with a spot also clear of the other widgets, the hotbar and the boss
   * bars wins; failing that, the spot of any form covering the least of them. When no spot is clear the column takes
   * the one covering the least of {@code guard} and {@code strip}.
   */
  static int place(HudKeepOut keepOut, int fullW, HudRect guard, HudRect strip, List<HudRect> others, HudRect out) {
    int screenW = keepOut.width();
    long least = Long.MAX_VALUE;
    int bestForm = -1;
    int bestSpot = 0;
    for (int form = FULL; form <= COLUMN; form++) {
      int w = width(form, fullW);
      if (w > screenW - 8) {
        continue;
      }
      for (int spot = 0; spot < SPOTS; spot++) {
        spot(keepOut, spot, w, height(form), out);
        if (!clear(keepOut, out, guard, strip)) {
          continue;
        }
        long cover = soft(keepOut, out, others);
        if (cover == 0L) {
          return form;
        }
        if (cover < least) {
          least = cover;
          bestForm = form;
          bestSpot = spot;
        }
      }
    }
    if (bestForm >= 0) {
      spot(keepOut, bestSpot, width(bestForm, fullW), height(bestForm), out);
      return bestForm;
    }
    int w = width(COLUMN, fullW);
    int h = height(COLUMN);
    least = Long.MAX_VALUE;
    int best = 0;
    for (int spot = 0; spot < SPOTS; spot++) {
      spot(keepOut, spot, w, h, out);
      if (!onScreen(keepOut, out)) {
        continue;
      }
      long cover = area(out, guard) + area(out, strip) + (keepOut.onCrosshair(out) ? 1L << 40 : 0L);
      if (cover < least) {
        least = cover;
        best = spot;
      }
    }
    spot(keepOut, best, w, h, out);
    return COLUMN;
  }

  private static void spot(HudKeepOut keepOut, int spot, int w, int h, HudRect out) {
    int screenW = keepOut.width();
    int screenH = keepOut.height();
    int centre = (screenW - w) / 2;
    int right = screenW - w - 4;
    int low = screenH - h - 4;
    int middle = (screenH - h) / 2;
    switch (spot) {
      case 0 -> out.set(centre, keepOut.bars.y - 4 - h, w, h);
      case 1 -> out.set(centre, keepOut.boss.bottom() + 4, w, h);
      case 2 -> out.set(4, low, w, h);
      case 3 -> out.set(right, low, w, h);
      case 4 -> out.set(4, 4, w, h);
      case 5 -> out.set(right, 4, w, h);
      case 6 -> out.set(centre, 4, w, h);
      case 7 -> out.set(centre, low, w, h);
      case 8 -> out.set(4, middle, w, h);
      default -> out.set(right, middle, w, h);
    }
  }

  private static boolean onScreen(HudKeepOut keepOut, HudRect rect) {
    return rect.x >= 0 && rect.y >= 0 && rect.right() <= keepOut.width() && rect.bottom() <= keepOut.height();
  }

  private static boolean clear(HudKeepOut keepOut, HudRect rect, HudRect guard, HudRect strip) {
    return onScreen(keepOut, rect) && !keepOut.onCrosshair(rect) && (guard == null || !HudKeepOut.overlaps(rect,
        guard)) && (strip == null || !HudKeepOut.overlaps(rect, strip));
  }

  /** How much of the other widgets, the hotbar and the boss bars {@code rect} covers, in square units. */
  private static long soft(HudKeepOut keepOut, HudRect rect, List<HudRect> others) {
    long cover = area(rect, keepOut.bars) + area(rect, keepOut.boss);
    for (HudRect other : others) {
      cover += area(rect, other);
    }
    return cover;
  }

  private static long area(HudRect a, HudRect b) {
    if (b == null || !HudKeepOut.overlaps(a, b)) {
      return 0L;
    }
    long w = Math.min(a.right(), b.right()) - Math.max(a.x, b.x);
    long h = Math.min(a.bottom(), b.bottom()) - Math.max(a.y, b.y);
    return w * h;
  }

  private static String longest(String a, String b) {
    return a.length() >= b.length() ? a : b;
  }

  /** The layouts button, which its menu opens from. */
  Component layoutsButton() {
    return layouts;
  }

  /** The add button, which the add menu opens from. */
  Component addButton() {
    return add;
  }

  void render(UiDraw draw, RenderContext context) {
    context.skin().overlay(draw, rect.x, rect.y, rect.w, rect.h, context.theme(), FrameRole.PANEL);
    for (Button button : buttons) {
      button.render(draw, context);
    }
  }

  boolean mouse(UiMouseEvent event) {
    for (Button button : buttons) {
      if (button.mouse(event)) {
        return true;
      }
    }
    return event.action() == UiMouseEvent.Action.PRESS && rect.contains(event.x(), event.y());
  }
}
