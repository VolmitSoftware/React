package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.maps.MapPick;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.MapPickRequest;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import art.arcane.react.client.ui.kit.Button;
import art.arcane.react.client.ui.kit.Component;
import art.arcane.react.client.ui.kit.Popover;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * HUD edit: live widgets carrying their type name, a dock, and an inspector strip under the selected widget. Moves snap
 * to screen and widget edges and centres and to the game's own HUD, re-anchor to the nearest of nine anchors, and
 * settle into place. Every change saves as it is made and can be undone.
 */
public final class HudEditScreen implements UiScreen {
  static final int UNDO_LIMIT = HudHistory.LIMIT;
  /** How far either side of an edge a press grabs it for resizing. */
  private static final int GRAB = 3;
  /** Handles are drawn this size and hit at twice it. */
  private static final int HANDLE = 6;
  private static final int NUDGE_FAR = 4;
  private static final int DUPLICATE_OFFSET = 8;
  /** New widgets land this far below the screen centre, clear of the crosshair. */
  private static final double ADD_BELOW = 48.0;
  private static final int GHOST_W = 96;
  private static final int GHOST_H = 56;
  private static final int MENU_W = 200;
  private static final int MENU_ROWS = 9;
  private static final int KEY_A = 65;
  private static final int KEY_D = 68;
  private static final int KEY_H = 72;
  private static final int KEY_Y = 89;

  private final HudRenderer renderer;
  private final HudHistory history = new HudHistory();
  private final HudSnap snap = new HudSnap();
  private final HudKeepOut keepOut = new HudKeepOut();
  private final HudLayouts layouts;
  private final HudDock dock;
  private final HudStrip strip;
  private final Popover popover = new Popover();
  private final HudMenu menu = new HudMenu();
  private final RenderContext context = new RenderContext();
  private final List<HudRect> others = new ArrayList<>();
  private final HudRect moving = new HudRect();
  private final HudRect start = new HudRect();
  private final HudRect shownRect = new HudRect();
  private final HudRect selectedRect = new HudRect();
  private final HudRect placed = new HudRect();
  private final Size minimum = new Size();
  private final String[] captions = new String[HudWidgetType.values().length];
  private HudAddMenu addMenu;
  private HudLayout layout;
  private HudLayout dragOrigin;
  private String selected;
  private String settle;
  private HudWidgetType placing;
  private Drag drag = Drag.NONE;
  private int edges;
  private double pressX;
  private double pressY;
  private boolean moved;
  private boolean free;
  private boolean keepAspect;
  private int width;
  private int height;
  private int mouseX;
  private int mouseY;

  public HudEditScreen(HudRenderer renderer) {
    this.renderer = renderer;
    this.layout = renderer.config().activeLayout();
    this.layouts = new HudLayouts(renderer);
    this.dock = new HudDock(this::openLayouts, this::openAdd, this::undo, this::redo, this::toggleHidden, this::remove,
        () -> ReactClient.host().close());
    this.strip = new HudStrip(this::source, this::variant, this::opacity, this::scale);
    for (HudWidgetType type : HudWidgetType.values()) {
      captions[type.ordinal()] = Lang.get(type.labelKey()).toUpperCase(Locale.ROOT);
    }
  }

  @Override
  public void init(int screenW, int screenH) {
    width = screenW;
    height = screenH;
    layout = renderer.config().activeLayout();
    renderer.editing(true);
    keepOut.layout(screenW, screenH);
  }

  /** Selects the widget with {@code key}, as a click would. */
  public void select(String key) {
    selected = layout.widget(key) == null ? null : key;
  }

  public String selected() {
    return selected;
  }

  public HudLayout layout() {
    return layout;
  }

  /** A widget of {@code type} with the source and variant it starts with. */
  static HudWidgetSpec fresh(HudWidgetType type, String key, HudPlacement placement) {
    String source = type == HudWidgetType.GRAPH ? HudStatus.MSPT : type == HudWidgetType.GAUGE ? HudStatus.TPS : "";
    String variant = type == HudWidgetType.GRAPH ? HudWidgetSpec.LINE : "";
    return new HudWidgetSpec(key, type, source, variant, placement);
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
    width = draw.width();
    height = draw.height();
    this.mouseX = mouseX;
    this.mouseY = mouseY;
    keepOut.layout(width, height);
    renderer.pin(drag != Drag.NONE && moved && selected != null ? layout.indexOf(selected) : -1);
    renderer.layout(draw, nowMs, true);
    settle();
    context.set(mouseX, mouseY, nowMs);
    Theme theme = context.theme();
    keepOut.render(draw, theme);
    for (int index = 0; index < renderer.count(); index++) {
      renderer.draw(draw, index);
    }
    int chosen = selected == null ? -1 : layout.indexOf(selected);
    HudRect chosenRect = null;
    if (chosen >= 0) {
      chosenRect = renderer.shown(chosen, selectedRect);
    }
    HudWidgetSpec chosenSpec = chosen >= 0 ? renderer.spec(chosen) : null;
    String source = chosenSpec == null ? null : sourceLabel(chosenSpec);
    if (chosenSpec != null) {
      strip.layout(draw, chosenSpec, chosenRect, source, width, keepOut, null);
    }
    dock.layout(draw, width, keepOut, chosenRect, chosenSpec == null ? null : strip.rect, renderer.config().active(),
        history.undoDepth() > 0, history.redoDepth() > 0, chosenSpec != null && !chosenSpec.placement().visible());
    if (chosenSpec != null && HudKeepOut.overlaps(strip.rect, dock.rect)) {
      strip.layout(draw, chosenSpec, chosenRect, source, width, keepOut, dock.rect);
    }
    for (int index = 0; index < renderer.count(); index++) {
      decorate(draw, theme, index, index == chosen);
    }
    if (drag != Drag.NONE && moved) {
      anchors(draw, theme);
      if (snap.guideX != HudSnap.NONE) {
        draw.hairlineV(snap.guideX, 0, height, theme.line());
      }
      if (snap.guideY != HudSnap.NONE) {
        draw.hairlineH(0, width, snap.guideY, theme.line());
      }
    }
    if (chosen >= 0) {
      strip.render(draw, context);
    }
    dock.render(draw, context);
    popover.render(draw, context);
    if (placing != null) {
      ghost(draw, nowMs);
    }
  }

  /** The type caption, the dashed outline or the selection mark with handles, and the eye for hidden widgets. */
  private void decorate(UiDraw draw, Theme theme, int index, boolean chosen) {
    HudRect rect = renderer.shown(index, shownRect);
    HudWidgetSpec spec = renderer.spec(index);
    if (!spec.placement().visible()) {
      draw.fill(rect.x, rect.y, rect.right(), rect.bottom(), Tokens.alpha(theme.panel(), 0.7F));
      draw.glyph(art.arcane.react.client.ui.Glyph.EYE_OFF, rect.x + rect.w / 2 - 4, rect.y + rect.h / 2 - 4, 8,
          theme.sub());
    }
    boolean over = rect.contains(mouseX, mouseY);
    if (chosen) {
      context.skin().focus(draw, rect.x, rect.y, rect.w, rect.h, theme);
      handles(draw, rect, theme);
    } else if (over || drag == Drag.NONE) {
      dashedRect(draw, rect, over ? theme.sub() : theme.dim());
    }
    String caption = captions[spec.type().ordinal()];
    int captionH = UiFont.CAPTION.size();
    boolean stripAbove = chosen && strip.rect.bottom() <= rect.y + 1;
    boolean stripBelow = chosen && strip.rect.y >= rect.bottom() - 1;
    int captionY;
    if (!stripAbove && rect.y - captionH - 4 >= 0) {
      captionY = rect.y - captionH - 4;
    } else if (!stripBelow && rect.bottom() + captionH + 4 <= height) {
      captionY = rect.bottom() + 4;
    } else if (chosen) {
      return;
    } else {
      captionY = rect.y + 3;
    }
    boolean inside = captionY > rect.y && captionY < rect.bottom();
    int captionX = rect.x + (inside ? 3 : 0);
    if (inside) {
      int plate = draw.textWidth(caption, UiFont.CAPTION, true) + 4;
      draw.fill(captionX - 2, captionY - 2, captionX - 2 + plate, captionY + captionH + 1, theme.panel() | 0xFF000000);
    }
    draw.text(caption, captionX, captionY, chosen ? theme.text() : theme.sub(), UiFont.CAPTION, true);
    if (chosen && drag == Drag.RESIZE && moved) {
      double factor = renderer.factor();
      draw.text(Math.round(rect.w / factor) + " x " + Math.round(rect.h / factor), captionX
          + draw.textWidth(caption, UiFont.CAPTION, true) + 6, captionY, theme.sub(), UiFont.CAPTION);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    mouseX = (int) event.x();
    mouseY = (int) event.y();
    if (popover.isOpen()) {
      return popover.mouse(event);
    }
    if (placing != null) {
      if (event.action() == UiMouseEvent.Action.PRESS) {
        if (event.button() == UiKeys.MOUSE_LEFT) {
          drop(event.x(), event.y());
        } else {
          placing = null;
        }
      }
      return true;
    }
    if (dock.mouse(event)) {
      return true;
    }
    if (selected != null && strip.mouse(event)) {
      return true;
    }
    switch (event.action()) {
      case PRESS:
        return press(event);
      case DRAG:
        return dragTo(event.x(), event.y(), event.modifiers());
      case RELEASE:
        return release();
      default:
        return false;
    }
  }

  @Override
  public boolean scroll(double x, double y, double amount) {
    if (popover.isOpen()) {
      return popover.scroll(x, y, amount);
    }
    return selected != null && strip.scroll(x, y, amount);
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return popover.isOpen() && popover.character(codePoint, modifiers);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    if (popover.isOpen()) {
      popover.key(event);
      return true;
    }
    int key = event.key();
    if (placing != null && key == UiKeys.ESCAPE) {
      placing = null;
      return true;
    }
    if (key == UiKeys.ESCAPE || key == UiKeys.ENTER || key == UiKeys.KP_ENTER) {
      ReactClient.host().close();
      return true;
    }
    if (event.control() && key == UiKeys.Z) {
      undo();
      return true;
    }
    if (event.control() && key == KEY_Y) {
      redo();
      return true;
    }
    if (key == UiKeys.TAB) {
      cycle(event.shift() ? -1 : 1);
      return true;
    }
    if (key == KEY_A && !event.control()) {
      openAdd();
      return true;
    }
    HudWidgetSpec spec = selected == null ? null : layout.widget(selected);
    if (spec == null) {
      return false;
    }
    int step = event.shift() ? NUDGE_FAR : 1;
    int dx = key == UiKeys.LEFT ? -step : key == UiKeys.RIGHT ? step : 0;
    int dy = key == UiKeys.UP ? -step : key == UiKeys.DOWN ? step : 0;
    if (dx != 0 || dy != 0) {
      if (event.control()) {
        grow(spec, dx, dy);
      } else {
        nudge(spec, dx, dy);
      }
      return true;
    }
    switch (key) {
      case UiKeys.DELETE:
      case UiKeys.BACKSPACE:
        remove();
        return true;
      case KEY_D:
        duplicate();
        return true;
      case KEY_H:
        toggleHidden();
        return true;
      default:
        return false;
    }
  }

  @Override
  public void closed() {
    popover.close();
    renderer.pin(-1);
    renderer.editing(false);
  }

  /** Commits {@code next} as its own undo step. */
  void commit(HudLayout next) {
    commit(next, null);
  }

  /** Commits {@code next}; a change with the same {@code mergeKey} as the last one joins its undo step. */
  void commit(HudLayout next, String mergeKey) {
    if (next.equals(layout)) {
      return;
    }
    history.record(layout, mergeKey);
    layout = next;
    renderer.applyLayout(next);
  }

  void undo() {
    HudLayout previous = history.undo(layout);
    if (previous != null) {
      show(previous);
    }
  }

  void redo() {
    HudLayout next = history.redo(layout);
    if (next != null) {
      show(next);
    }
  }

  private void show(HudLayout next) {
    layout = next;
    renderer.applyLayout(next);
    if (selected != null && layout.widget(selected) == null) {
      selected = null;
    }
  }

  int undoDepth() {
    return history.undoDepth();
  }

  void nudge(HudWidgetSpec spec, int dx, int dy) {
    HudPlacement placement = spec.placement();
    commit(layout.replaced(spec.placed(placement.moved(placement.anchor(), placement.offsetX() + dx,
        placement.offsetY() + dy))), "nudge:" + spec.key());
  }

  /**
   * Grows the widget's box by {@code dw} by {@code dh} layout units from its current size, keeping its anchor; never
   * under the widget's minimum.
   */
  void grow(HudWidgetSpec spec, double dw, double dh) {
    int index = layout.indexOf(spec.key());
    HudRect rect = renderer.rect(index);
    HudPlacement placement = spec.placement();
    double factor = renderer.factor();
    double w = Math.max(minimumUnits(index, true), (placement.width() > 0.0 ? placement.width()
        : rect.w / factor) + dw);
    double h = Math.max(minimumUnits(index, false), (placement.height() > 0.0 ? placement.height()
        : rect.h / factor) + dh);
    commit(layout.replaced(spec.placed(placement.sized(HudGeometry.units(w), HudGeometry.units(h)))),
        "size:" + spec.key());
  }

  /** The widget's smallest box side in layout units. */
  private double minimumUnits(int index, boolean horizontal) {
    renderer.widget(index).minimum(minimum);
    return (horizontal ? minimum.width : minimum.height) * renderer.spec(index).placement().scale();
  }

  /** Adds a widget of {@code type} below the screen centre with the player's default scale and opacity. */
  public void add(HudWidgetType type) {
    HudConfig config = renderer.config();
    String key = layout.freshKey(type);
    commit(layout.added(fresh(type, key, new HudPlacement(HudAnchor.CENTER, 0.0, ADD_BELOW, 0.0, 0.0,
        config.defaultScale(), config.defaultOpacity(), true))));
    selected = key;
    if (type == HudWidgetType.MAP) {
      pickMap(key, true);
    }
  }

  /** Adds a widget of {@code type} with its top-left at the point, then re-anchors it once its size is known. */
  private void drop(double x, double y) {
    HudWidgetType type = placing;
    placing = null;
    HudConfig config = renderer.config();
    String key = layout.freshKey(type);
    double factor = renderer.factor();
    commit(layout.added(fresh(type, key, new HudPlacement(HudAnchor.TOP_LEFT, HudGeometry.units(x / factor),
        HudGeometry.units(y / factor), 0.0, 0.0, config.defaultScale(), config.defaultOpacity(), true))));
    selected = key;
    settle = key;
    if (type == HudWidgetType.MAP) {
      pickMap(key, true);
    }
  }

  /** After a drop, re-anchors the new widget to the screen third it landed in, as part of the same undo step. */
  private void settle() {
    if (settle == null) {
      return;
    }
    String key = settle;
    settle = null;
    int index = layout.indexOf(key);
    if (index < 0) {
      return;
    }
    HudWidgetSpec spec = layout.widget(key);
    HudLayout next = layout.replaced(spec.placed(HudGeometry.anchorAt(spec.placement(), renderer.rect(index),
        renderer.factor(), width, height, false)));
    if (!next.equals(layout)) {
      layout = next;
      renderer.applyLayout(next);
    }
  }

  /**
   * Opens the map picker for widget {@code key}. Confirming sets its renderer and wall size; cancelling the picker that
   * an add opened takes the new widget out again.
   */
  public void pickMap(String key, boolean added) {
    HudWidgetSpec spec = layout.widget(key);
    if (spec == null) {
      return;
    }
    int[] grid = MapWidget.grid(spec.variant());
    ConsoleScreen.pickMap(new MapPickRequest(spec.source(), grid[0], grid[1], (MapPick pick) -> {
      HudWidgetSpec current = layout.widget(key);
      if (current != null) {
        commit(layout.replaced(current.sourced(pick.rendererId()).varied(pick.gridW() + "x" + pick.gridH())));
      }
      ReactClient.host().open(this);
    }, () -> {
      if (added && layout.widget(key) != null && layout.widget(key).source().isEmpty()) {
        undo();
      }
      ReactClient.host().open(this);
    }));
  }

  void remove() {
    if (selected != null) {
      String key = selected;
      selected = null;
      commit(layout.removed(key));
    }
  }

  private void duplicate() {
    HudWidgetSpec spec = selected == null ? null : layout.widget(selected);
    if (spec == null) {
      return;
    }
    HudPlacement placement = spec.placement();
    String key = layout.freshKey(spec.type());
    commit(layout.added(new HudWidgetSpec(key, spec.type(), spec.source(), spec.variant(),
        placement.moved(placement.anchor(), placement.offsetX() + DUPLICATE_OFFSET,
            placement.offsetY() + DUPLICATE_OFFSET))));
    selected = key;
  }

  private void toggleHidden() {
    HudWidgetSpec spec = selected == null ? null : layout.widget(selected);
    if (spec != null) {
      commit(layout.replaced(spec.placed(spec.placement().shown(!spec.placement().visible()))));
    }
  }

  private boolean press(UiMouseEvent event) {
    if (event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    int hit = -1;
    int hitEdges = 0;
    int chosen = selected == null ? -1 : layout.indexOf(selected);
    if (chosen >= 0) {
      hitEdges = handleAt(renderer.rect(chosen), event.x(), event.y());
      hit = hitEdges != 0 ? chosen : -1;
    }
    for (int index = renderer.count() - 1; index >= 0 && hit < 0; index--) {
      int grabbed = edgesAt(renderer.rect(index), event.x(), event.y());
      if (grabbed != 0) {
        hit = index;
        hitEdges = grabbed;
      }
    }
    for (int index = renderer.count() - 1; index >= 0 && hit < 0; index--) {
      if (renderer.rect(index).contains(event.x(), event.y())) {
        hit = index;
      }
    }
    if (hit < 0) {
      selected = null;
      return false;
    }
    HudRect rect = renderer.rect(hit);
    selected = renderer.spec(hit).key();
    drag = hitEdges != 0 ? Drag.RESIZE : Drag.MOVE;
    edges = hitEdges;
    pressX = event.x();
    pressY = event.y();
    moved = false;
    dragOrigin = layout;
    start.set(rect);
    others.clear();
    for (int other = 0; other < renderer.count(); other++) {
      if (other != hit && renderer.spec(other).placement().visible()) {
        others.add(new HudRect().set(renderer.rect(other)));
      }
    }
    others.addAll(keepOut.rects());
    return true;
  }

  private boolean dragTo(double x, double y, int modifiers) {
    if (drag == Drag.NONE || selected == null) {
      return false;
    }
    HudWidgetSpec spec = layout.widget(selected);
    if (spec == null) {
      return false;
    }
    int dx = (int) Math.round(x - pressX);
    int dy = (int) Math.round(y - pressY);
    if (!moved && Math.abs(dx) < 2 && Math.abs(dy) < 2) {
      return true;
    }
    moved = true;
    free = (modifiers & UiKeys.MOD_ALT) != 0;
    keepAspect = (modifiers & UiKeys.MOD_SHIFT) != 0;
    HudPlacement placement = dragOrigin.widget(selected).placement();
    HudLayout next;
    if (drag == Drag.MOVE) {
      moving.set(start.x + dx, start.y + dy, start.w, start.h);
      if (free) {
        snap.guideX = HudSnap.NONE;
        snap.guideY = HudSnap.NONE;
      } else {
        snap.snap(moving, others, others.size(), width, height);
      }
      moving.x = Math.max(0, Math.min(width - moving.w, moving.x));
      moving.y = Math.max(0, Math.min(height - moving.h, moving.y));
      next = layout.replaced(spec.placed(HudGeometry.anchorAt(placement, moving, renderer.factor(), width, height,
          false)));
    } else {
      resize(layout.indexOf(selected), dx, dy);
      next = layout.replaced(spec.placed(HudGeometry.anchorAt(placement, moving, renderer.factor(), width, height,
          true)));
    }
    layout = next;
    renderer.preview(next);
    return true;
  }

  /**
   * Moves the grabbed edges of the start rectangle by {@code dx}, {@code dy} into {@link #moving}: snapped to guides
   * unless Alt is held, the start's aspect kept on a corner while Shift is held, no smaller than the widget's minimum
   * and inside the screen; the opposite edges stay put.
   */
  private void resize(int index, int dx, int dy) {
    int minW = (int) Math.ceil(minimumUnits(index, true) * renderer.factor());
    int minH = (int) Math.ceil(minimumUnits(index, false) * renderer.factor());
    boolean corner = Integer.bitCount(edges) == 2;
    if (keepAspect && corner && start.h > 0) {
      double aspect = start.w / (double) start.h;
      int signX = (edges & HudSnap.LEFT) != 0 ? -1 : 1;
      int signY = (edges & HudSnap.TOP) != 0 ? -1 : 1;
      double grow = Math.max(signX * dx / aspect, signY * dy);
      dx = (int) Math.round(signX * grow * aspect);
      dy = (int) Math.round(signY * grow);
    }
    int left = start.x;
    int top = start.y;
    int right = start.right();
    int bottom = start.bottom();
    if ((edges & HudSnap.LEFT) != 0) {
      left = Math.max(0, Math.min(right - minW, start.x + dx));
    } else if ((edges & HudSnap.RIGHT) != 0) {
      right = Math.min(width, Math.max(left + minW, start.right() + dx));
    }
    if ((edges & HudSnap.TOP) != 0) {
      top = Math.max(0, Math.min(bottom - minH, start.y + dy));
    } else if ((edges & HudSnap.BOTTOM) != 0) {
      bottom = Math.min(height, Math.max(top + minH, start.bottom() + dy));
    }
    moving.set(left, top, right - left, bottom - top);
    if (free || keepAspect && corner) {
      snap.guideX = HudSnap.NONE;
      snap.guideY = HudSnap.NONE;
      return;
    }
    int snapping = edges;
    if (moving.w <= minW) {
      snapping &= ~(HudSnap.LEFT | HudSnap.RIGHT);
    }
    if (moving.h <= minH) {
      snapping &= ~(HudSnap.TOP | HudSnap.BOTTOM);
    }
    snap.snapEdges(moving, snapping, others, others.size(), width, height);
    if (moving.w < minW || moving.h < minH || moving.x < 0 || moving.y < 0 || moving.right() > width
        || moving.bottom() > height) {
      moving.set(left, top, right - left, bottom - top);
      snap.guideX = HudSnap.NONE;
      snap.guideY = HudSnap.NONE;
    }
  }

  /**
   * The edges of {@code rect} within {@link #GRAB} of the point, as {@link HudSnap} edge bits; 0 when the point is
   * on none. Corners grab two edges.
   */
  static int edgesAt(HudRect rect, double x, double y) {
    boolean acrossX = x >= rect.x - GRAB && x <= rect.right() + GRAB;
    boolean acrossY = y >= rect.y - GRAB && y <= rect.bottom() + GRAB;
    if (!acrossX || !acrossY) {
      return 0;
    }
    int grabX = Math.min(GRAB, Math.max(1, rect.w / 4));
    int grabY = Math.min(GRAB, Math.max(1, rect.h / 4));
    int result = 0;
    if (Math.abs(x - rect.x) <= grabX) {
      result |= HudSnap.LEFT;
    } else if (Math.abs(x - rect.right()) <= grabX) {
      result |= HudSnap.RIGHT;
    }
    if (Math.abs(y - rect.y) <= grabY) {
      result |= HudSnap.TOP;
    } else if (Math.abs(y - rect.bottom()) <= grabY) {
      result |= HudSnap.BOTTOM;
    }
    return result;
  }

  /** The edges of the selected widget's handle under the point: eight handles, hit {@code 2 * HANDLE} square. */
  static int handleAt(HudRect rect, double x, double y) {
    for (int row = 0; row < 3; row++) {
      for (int column = 0; column < 3; column++) {
        if (row == 1 && column == 1) {
          continue;
        }
        double hx = rect.x + rect.w * column / 2.0;
        double hy = rect.y + rect.h * row / 2.0;
        if (Math.abs(x - hx) <= HANDLE && Math.abs(y - hy) <= HANDLE) {
          return (column == 0 ? HudSnap.LEFT : column == 2 ? HudSnap.RIGHT : 0)
              | (row == 0 ? HudSnap.TOP : row == 2 ? HudSnap.BOTTOM : 0);
        }
      }
    }
    return 0;
  }

  private boolean release() {
    if (drag == Drag.NONE) {
      return false;
    }
    drag = Drag.NONE;
    snap.guideX = HudSnap.NONE;
    snap.guideY = HudSnap.NONE;
    if (moved && !layout.equals(dragOrigin)) {
      HudLayout result = layout;
      layout = dragOrigin;
      commit(result);
    }
    return true;
  }

  private void cycle(int direction) {
    int count = layout.widgets().size();
    if (count == 0) {
      return;
    }
    int index = selected == null ? (direction > 0 ? -1 : 0) : layout.indexOf(selected);
    selected = layout.widgets().get(Math.floorMod(index + direction, count)).key();
  }

  private void handles(UiDraw draw, HudRect rect, Theme theme) {
    int half = HANDLE / 2;
    for (int row = 0; row < 3; row++) {
      for (int column = 0; column < 3; column++) {
        if (row == 1 && column == 1) {
          continue;
        }
        int hx = rect.x + rect.w * column / 2;
        int hy = rect.y + rect.h * row / 2;
        draw.fill(hx - half, hy - half, hx + half, hy + half, theme.panel() | 0xFF000000);
        draw.fill(hx - half + 1, hy - half + 1, hx + half - 1, hy + half - 1, theme.line());
      }
    }
  }

  private static void dashedRect(UiDraw draw, HudRect rect, int argb) {
    BaseWidget.dashed(draw, rect.x, rect.right(), rect.y - 1, 3, 3, argb);
    BaseWidget.dashed(draw, rect.x, rect.right(), rect.bottom(), 3, 3, argb);
    for (int y = rect.y; y < rect.bottom(); y += 6) {
      draw.hairlineV(rect.x - 1, y, Math.min(rect.bottom(), y + 3), argb);
      draw.hairlineV(rect.right(), y, Math.min(rect.bottom(), y + 3), argb);
    }
  }

  private void anchors(UiDraw draw, Theme theme) {
    HudWidgetSpec spec = selected == null ? null : layout.widget(selected);
    for (HudAnchor anchor : HudAnchor.values()) {
      int x = (int) Math.round(anchor.fx() * (width - 1));
      int y = (int) Math.round(anchor.fy() * (height - 1));
      boolean active = spec != null && spec.placement().anchor() == anchor;
      int size = active ? 3 : 1;
      draw.fill(x - size, y - size, x + size + 1, y + size + 1, active ? theme.line() : theme.sub());
    }
  }

  /** The new widget's live miniature on the pointer until a click drops it. */
  private void ghost(UiDraw draw, long nowMs) {
    double factor = renderer.factor();
    int w = (int) Math.round(GHOST_W * factor);
    int h = (int) Math.round(GHOST_H * factor);
    HudPreview.render(draw, renderer.data(), placing, fresh(placing, "ghost", HudPlacement.at(HudAnchor.CENTER, 0,
        0)), mouseX, mouseY, w, h, nowMs);
    dashedRect(draw, placed.set(mouseX, mouseY, w, h), context.theme().line());
  }

  /** The strip's source text: the sampler or map name, the monitor's groups, or null when the type has none. */
  private String sourceLabel(HudWidgetSpec spec) {
    switch (spec.type()) {
      case GRAPH:
      case GAUGE:
        return spec.source().isEmpty() ? Tokens.MISSING : renderer.data().label(spec.source());
      case MAP:
        return spec.source().isEmpty() ? Lang.get("react.client.hud.edit.choose") : mapName(spec);
      case MONITOR:
        return Lang.get("react.client.hud.edit.groups");
      default:
        return null;
    }
  }

  private String mapName(HudWidgetSpec spec) {
    for (HudData.MapChoice choice : renderer.data().maps()) {
      if (choice.id().equals(spec.source())) {
        return choice.name();
      }
    }
    return spec.source();
  }

  /** The source control: the sampler list, the map picker, or the monitor groups pane in the console. */
  private void source() {
    HudWidgetSpec spec = selected == null ? null : layout.widget(selected);
    if (spec == null) {
      return;
    }
    switch (spec.type()) {
      case MAP:
        pickMap(spec.key(), false);
        break;
      case MONITOR:
        ConsoleScreen.open(Route.parse("controls/client/monitor"));
        break;
      default:
        openSources(spec);
        break;
    }
  }

  private void openSources(HudWidgetSpec spec) {
    renderer.wantPickers();
    menu.clear();
    menu.filterable(true);
    menu.empty(Lang.get("react.client.hud.edit.no_match"));
    HudData data = renderer.data();
    String key = spec.key();
    for (String id : sourceChoices()) {
      HudFeed.Sample sample = data.sample(id);
      menu.item(data.label(id), sample.available ? sample.display : "", id.equals(spec.source()), () -> {
        HudWidgetSpec current = layout.widget(key);
        if (current != null) {
          commit(layout.replaced(current.sourced(id)));
        }
        popover.close();
      });
    }
    openMenu(strip.sourceButton(), MENU_W, menu.preferredHeight(MENU_ROWS), menu);
  }

  private void variant(int index) {
    HudWidgetSpec spec = selected == null ? null : layout.widget(selected);
    if (spec != null) {
      commit(layout.replaced(spec.varied(index == 1 ? HudWidgetSpec.AREA : HudWidgetSpec.LINE)));
    }
  }

  private void opacity(double value) {
    HudWidgetSpec spec = selected == null ? null : layout.widget(selected);
    if (spec != null) {
      commit(layout.replaced(spec.placed(spec.placement().faded(value))), "opacity:" + spec.key());
    }
  }

  private void scale(double value) {
    HudWidgetSpec spec = selected == null ? null : layout.widget(selected);
    if (spec != null) {
      commit(layout.replaced(spec.placed(spec.placement().scaled(value))), "scale:" + spec.key());
    }
  }

  private void openAdd() {
    if (addMenu == null) {
      addMenu = new HudAddMenu(renderer.data(), (HudWidgetType type) -> {
        popover.close();
        placing = type;
      });
    }
    openMenu(dock.addButton(), HudAddMenu.width(width), HudAddMenu.height(width), addMenu);
  }

  private void openLayouts() {
    fillLayouts();
    openMenu(dock.layoutsButton(), MENU_W, menu.preferredHeight(MENU_ROWS), menu);
  }

  /** The layouts menu: every layout, the presets, and duplicate, reset, delete, import and export. */
  private void fillLayouts() {
    HudConfig config = renderer.config();
    menu.clear();
    menu.filterable(false);
    for (HudLayout each : config.layouts()) {
      String name = each.name();
      menu.item(name, "", name.equals(config.active()), () -> layoutAction(() -> layouts.use(name)));
    }
    menu.caption(Lang.get("react.client.hud.layouts.presets"));
    for (String preset : HudPresets.NAMES) {
      menu.item(preset, "", false, () -> layoutAction(() -> layouts.preset(preset)));
    }
    menu.button(new Button(Lang.get("react.client.hud.layouts.duplicate"), null,
        () -> layoutAction(layouts::duplicate)));
    menu.button(new Button(Lang.get("react.client.hud.layouts.reset"), null, () -> layoutAction(layouts::reset)))
        .confirm(true);
    Button delete = menu.button(new Button(Lang.get("react.client.hud.layouts.delete"), null,
        () -> layoutAction(layouts::delete)));
    delete.confirm(true);
    delete.weight(ButtonWeight.DESTRUCTIVE);
    delete.enabled(config.layouts().size() > 1);
    menu.button(new Button(Lang.get("react.client.hud.layouts.import"), null,
        () -> layoutAction(layouts::importClipboard)));
    menu.button(new Button(Lang.get("react.client.hud.layouts.export"), null,
        () -> layoutAction(layouts::exportActive)));
    menu.status(layouts.status());
  }

  /** Runs a layouts action, then follows the active layout with a fresh history and refreshes the open menu. */
  private void layoutAction(Runnable action) {
    action.run();
    layout = renderer.config().activeLayout();
    history.clear();
    if (selected != null && layout.widget(selected) == null) {
      selected = null;
    }
    int x = popover.x();
    int y = popover.y();
    fillLayouts();
    popover.open(x, y, MENU_W, menu.preferredHeight(MENU_ROWS), null);
  }

  private void openMenu(Component opener, int w, int h, Component content) {
    popover.content(content);
    keepOut.place(Math.min(w, width - 8), Math.min(h, height - 8), placed.set(opener.x(), opener.y(), opener.w(),
        opener.h()), dock.rect, 4, placed);
    popover.open(placed.x, placed.y, placed.w, placed.h, null);
  }

  /** Sampler ids: the full catalog when it has arrived, else the monitor's and the HUD's. */
  List<String> sourceChoices() {
    List<String> choices = new ArrayList<>();
    HudData data = renderer.data();
    if (!data.samplerIds().isEmpty()) {
      choices.addAll(data.samplerIds());
      return choices;
    }
    addOnce(choices, HudStatus.TPS);
    addOnce(choices, HudStatus.MSPT);
    for (HudFeed.Group group : data.groups()) {
      for (String id : group.samplerIds()) {
        addOnce(choices, id);
      }
    }
    for (String id : renderer.subscription()) {
      if (!id.startsWith("*")) {
        addOnce(choices, id);
      }
    }
    return choices;
  }

  private static void addOnce(List<String> list, String value) {
    if (!list.contains(value)) {
      list.add(value);
    }
  }

  /** Opens the {@code add}, {@code layouts} or {@code source} popover; false for another name or no source. */
  boolean open(String popoverName) {
    switch (popoverName) {
      case "add":
        openAdd();
        return true;
      case "layouts":
        openLayouts();
        return true;
      case "source":
        source();
        return selected != null;
      default:
        return false;
    }
  }

  /** The dock's and strip's controls as last laid out, for the layout parity scenes. */
  List<Component> chrome() {
    List<Component> all = new ArrayList<>(dock.buttons());
    if (selected != null) {
      all.addAll(strip.components());
    }
    return all;
  }

  private enum Drag {
    NONE,
    MOVE,
    RESIZE
  }
}
