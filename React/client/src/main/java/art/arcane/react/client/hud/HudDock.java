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
 * hotbar and moves to the top centre, under the boss bars, while the selected widget is under it.
 */
final class HudDock {
  static final int H = Tokens.ROW_CONTROL;
  private static final int PAD = 2;
  private static final int GAP = 2;
  private static final int GLYPH_W = 12;
  /** The layout name slot holds this many characters before it cuts the name. */
  private static final String LAYOUT_SAMPLE = "Diagnostics";

  final HudRect rect = new HudRect();
  private final HudRect bottom = new HudRect();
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
  private final int[] widths = new int[7];
  private boolean top;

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
  }

  List<Button> buttons() {
    return buttons;
  }

  boolean top() {
    return top;
  }

  /** True when the dock has to leave the bottom centre because {@code selected}, or its strip, is under it. */
  static boolean moveUp(HudRect bottomDock, HudRect selected) {
    return selected != null && HudKeepOut.overlaps(bottomDock, selected);
  }

  /**
   * Sizes the buttons to their labels, shrinking them evenly when the screen is narrow, and places the bar. A
   * {@code selected} rect of null means nothing is selected; {@code strip} is then null too.
   */
  void layout(UiDraw draw, int screenW, HudKeepOut keepOut, HudRect selected, HudRect strip, String layoutName,
      boolean canUndo, boolean canRedo, boolean hidden) {
    layouts.label(layoutName);
    hide.label(hidden ? showLabel : hideLabel);
    undo.enabled(canUndo);
    redo.enabled(canRedo);
    hide.enabled(selected != null);
    delete.enabled(selected != null);
    int total = 2 * PAD - GAP;
    for (int index = 0; index < buttons.size(); index++) {
      Button button = buttons.get(index);
      widths[index] = Reserve.text(index == 0 ? LAYOUT_SAMPLE : index == 4 ? longest(hideLabel, showLabel)
          : button.label(), UiFont.BODY) + 12
          + (index < 2 ? GLYPH_W : 0);
      total += widths[index] + GAP;
    }
    int room = screenW - 8;
    if (total > room) {
      float shrink = (room - 2 * PAD - GAP * (buttons.size() - 1)) / (float) (total - 2 * PAD - GAP * (buttons.size()
          - 1));
      total = 2 * PAD - GAP;
      for (int index = 0; index < widths.length; index++) {
        widths[index] = Math.max(Tokens.TARGET, (int) Math.floor(widths[index] * shrink));
        total += widths[index] + GAP;
      }
    }
    int x = (screenW - total) / 2;
    bottom.set(x, keepOut.bars.y - 4 - H, total, H);
    top = moveUp(bottom, selected) || moveUp(bottom, strip);
    rect.set(x, top ? keepOut.boss.bottom() + 4 : bottom.y, total, H);
    int buttonX = x + PAD;
    for (int index = 0; index < buttons.size(); index++) {
      buttons.get(index).bounds(buttonX, rect.y + PAD, widths[index], H - 2 * PAD);
      buttonX += widths[index] + GAP;
    }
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
