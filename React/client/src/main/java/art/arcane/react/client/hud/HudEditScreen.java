package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.settings.ClientSettingsScreen;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/**
 * Drag, resize and inspect widgets. Moves snap to screen and widget edges and centres, re-anchor to the nearest
 * screen third on release, and every committed change can be undone.
 */
public final class HudEditScreen implements UiScreen {
  static final int UNDO_LIMIT = 64;
  private static final int HANDLE = 5;
  private static final int INSPECTOR_W = 132;
  private static final double SCALE_STEP = 0.25;
  private static final double OPACITY_STEP = 0.1;
  private static final double WIDTH_STEP = 10.0;
  private static final String[] GRIDS = {"1x1", "2x1", "2x2", "3x2", "3x3", "4x4"};

  private final HudRenderer renderer;
  private final Deque<HudLayout> undo = new ArrayDeque<>();
  private final HudControls controls = new HudControls();
  private final HudSnap snap = new HudSnap();
  private final List<HudRect> others = new ArrayList<>();
  private final HudRect moving = new HudRect();
  private final HudRect start = new HudRect();
  private HudLayout layout;
  private HudLayout dragOrigin;
  private String selected;
  private Drag drag = Drag.NONE;
  private double pressX;
  private double pressY;
  private boolean moved;
  private boolean addMenu;
  private boolean dirty = true;
  private int width;
  private int height;
  private int inspectorX;
  private int inspectorY;
  private int inspectorH;
  private int toolbarX;
  private int toolbarY;
  private int toolbarW;

  public HudEditScreen(HudRenderer renderer) {
    this.renderer = renderer;
    this.layout = renderer.config().activeLayout();
  }

  @Override
  public void init(int screenW, int screenH) {
    width = screenW;
    height = screenH;
    layout = renderer.config().activeLayout();
    renderer.editing(true);
    dirty = true;
  }

  /** Selects the widget with {@code key}, as a click would. */
  public void select(String key) {
    selected = layout.widget(key) == null ? null : key;
    dirty = true;
  }

  public String selected() {
    return selected;
  }

  public HudLayout layout() {
    return layout;
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
    width = draw.width();
    height = draw.height();
    renderer.layout(draw, nowMs, true);
    if (dirty) {
      dirty = false;
      rebuild(draw);
    }
    Theme theme = Tokens.current().theme();
    Skin skin = Tokens.current().style().skin();
    for (int index = 0; index < renderer.count(); index++) {
      renderer.draw(draw, index);
    }
    for (int index = 0; index < renderer.count(); index++) {
      HudRect rect = renderer.rect(index);
      HudWidgetSpec spec = renderer.spec(index);
      if (!spec.placement().visible()) {
        draw.fill(rect.x, rect.y, rect.right(), rect.bottom(), Tokens.alpha(theme.panel(), 0.7F));
        draw.glyph(Glyph.EYE_OFF, rect.x + rect.w / 2 - 4, rect.y + rect.h / 2 - 4, 8, theme.sub());
      }
      if (spec.key().equals(selected)) {
        outline(draw, rect, theme, spec);
      } else if (rect.contains(mouseX, mouseY) || drag == Drag.NONE) {
        dashedRect(draw, rect, rect.contains(mouseX, mouseY) ? theme.sub() : theme.dim());
      }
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
    int backing = theme.panel() | 0xFF000000;
    draw.fill(toolbarX, toolbarY, toolbarX + toolbarW, toolbarY + toolbarH(), backing);
    skin.frame(draw, toolbarX, toolbarY, toolbarW, toolbarH(), theme, FrameRole.PANEL);
    if (selected != null) {
      draw.fill(inspectorX, inspectorY, inspectorX + INSPECTOR_W, inspectorY + inspectorH, backing);
      skin.frame(draw, inspectorX, inspectorY, INSPECTOR_W, inspectorH, theme, FrameRole.PANEL);
      HudWidgetSpec spec = layout.widget(selected);
      if (spec != null) {
        skin.header(draw, inspectorX + 6, inspectorY, INSPECTOR_W - 12, Tokens.HEADER, theme,
            Lang.get(spec.type().labelKey()).toUpperCase(Locale.ROOT));
      }
    }
    controls.render(draw, skin, theme, mouseX, mouseY);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    switch (event.action()) {
      case PRESS:
        return press(event);
      case DRAG:
        return dragTo(event.x(), event.y());
      case RELEASE:
        return release(event.x(), event.y());
      default:
        return false;
    }
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() == UiKeyEvent.Action.RELEASE) {
      return false;
    }
    int key = event.key();
    if (key == UiKeys.ESCAPE) {
      ReactClient.host().close();
      return true;
    }
    if (key == UiKeys.Z && event.control()) {
      undo();
      return true;
    }
    if (key == UiKeys.TAB) {
      cycle(event.shift() ? -1 : 1);
      return true;
    }
    HudWidgetSpec spec = selected == null ? null : layout.widget(selected);
    if (spec == null) {
      return false;
    }
    int step = event.shift() ? 10 : 1;
    switch (key) {
      case UiKeys.LEFT:
        nudge(spec, -step, 0);
        return true;
      case UiKeys.RIGHT:
        nudge(spec, step, 0);
        return true;
      case UiKeys.UP:
        nudge(spec, 0, -step);
        return true;
      case UiKeys.DOWN:
        nudge(spec, 0, step);
        return true;
      case UiKeys.DELETE:
      case UiKeys.BACKSPACE:
        remove();
        return true;
      default:
        return false;
    }
  }

  @Override
  public void closed() {
    renderer.editing(false);
  }

  /** Commits {@code next} as the layout, keeping the current one for undo. */
  void commit(HudLayout next) {
    if (next.equals(layout)) {
      return;
    }
    push(layout);
    layout = next;
    renderer.applyLayout(next);
    dirty = true;
  }

  void undo() {
    HudLayout previous = undo.pollFirst();
    if (previous != null) {
      layout = previous;
      renderer.applyLayout(previous);
      if (selected != null && layout.widget(selected) == null) {
        selected = null;
      }
      dirty = true;
    }
  }

  int undoDepth() {
    return undo.size();
  }

  void nudge(HudWidgetSpec spec, int dx, int dy) {
    HudPlacement placement = spec.placement();
    commit(layout.replaced(spec.placed(placement.moved(placement.anchor(), placement.offsetX() + dx,
        placement.offsetY() + dy))));
  }

  /** Adds a widget of {@code type} at the screen centre with the player's default scale and opacity. */
  void add(HudWidgetType type) {
    HudConfig config = renderer.config();
    String source = "";
    String variant = "";
    if (type == HudWidgetType.GRAPH) {
      source = HudStatus.MSPT;
      variant = HudWidgetSpec.LINE;
    } else if (type == HudWidgetType.GAUGE) {
      source = HudStatus.TPS;
    } else if (type == HudWidgetType.MAP) {
      List<HudData.MapChoice> maps = renderer.data().maps();
      if (!maps.isEmpty()) {
        source = maps.get(0).id();
        variant = maps.get(0).gridW() + "x" + maps.get(0).gridH();
      }
    }
    String key = layout.freshKey(type);
    commit(layout.added(new HudWidgetSpec(key, type, source, variant, new HudPlacement(HudAnchor.CENTER, 0.0, 0.0,
        config.defaultScale(), config.defaultOpacity(), true, 0.0))));
    selected = key;
    addMenu = false;
    dirty = true;
  }

  void remove() {
    if (selected != null) {
      String key = selected;
      selected = null;
      commit(layout.removed(key));
    }
  }

  private boolean press(UiMouseEvent event) {
    if (event.button() != UiKeys.MOUSE_LEFT) {
      return false;
    }
    if (controls.press(event.x(), event.y())) {
      return true;
    }
    if (selected != null && event.x() >= inspectorX && event.x() < inspectorX + INSPECTOR_W
        && event.y() >= inspectorY && event.y() < inspectorY + inspectorH) {
      return true;
    }
    for (int index = renderer.count() - 1; index >= 0; index--) {
      HudRect rect = renderer.rect(index);
      boolean handle = event.x() >= rect.right() - HANDLE && event.x() <= rect.right() + 1
          && event.y() >= rect.bottom() - HANDLE && event.y() <= rect.bottom() + 1;
      if (!rect.contains(event.x(), event.y()) && !handle) {
        continue;
      }
      String key = renderer.spec(index).key();
      selected = key;
      drag = handle ? Drag.RESIZE : Drag.MOVE;
      pressX = event.x();
      pressY = event.y();
      moved = false;
      dragOrigin = layout;
      start.set(rect);
      others.clear();
      for (int other = 0; other < renderer.count(); other++) {
        if (other != index && renderer.spec(other).placement().visible()) {
          others.add(new HudRect().set(renderer.rect(other)));
        }
      }
      dirty = true;
      return true;
    }
    selected = null;
    addMenu = false;
    dirty = true;
    return false;
  }

  private boolean dragTo(double x, double y) {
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
    HudPlacement placement = dragOrigin.widget(selected).placement();
    HudLayout next;
    if (drag == Drag.MOVE) {
      moving.set(start.x + dx, start.y + dy, start.w, start.h);
      snap.snap(moving, others, others.size(), width, height);
      moving.x = Math.max(0, Math.min(width - moving.w, moving.x));
      moving.y = Math.max(0, Math.min(height - moving.h, moving.y));
      next = layout.replaced(spec.placed(HudGeometry.anchorAt(placement, moving, width, height)));
    } else {
      next = layout.replaced(spec.placed(resized(spec, placement, start.w + dx)));
    }
    layout = next;
    renderer.preview(next);
    return true;
  }

  /** The placement after dragging the handle to a screen width of {@code targetW}; keeps the top-left corner. */
  private HudPlacement resized(HudWidgetSpec spec, HudPlacement placement, int targetW) {
    int index = layout.indexOf(spec.key());
    HudWidget widget = renderer.widget(index);
    HudPlacement next;
    if (widget.widthAdjustable()) {
      next = placement.widened(Math.max(HudPlacement.MIN_WIDTH, targetW / placement.scale()));
    } else {
      next = placement.scaled(snapScale(placement.scale() * Math.max(1, targetW) / Math.max(1, start.w)));
    }
    double factor = next.scale() / placement.scale();
    HudRect rect = moving.set(start.x, start.y, (int) Math.round(next.width() > 0 ? next.width() * next.scale()
        : start.w * factor), (int) Math.round(start.h * factor));
    return HudGeometry.anchorAt(next, rect, width, height);
  }

  private static double snapScale(double scale) {
    return Math.round(scale / 0.05) * 0.05;
  }

  private boolean release(double x, double y) {
    if (controls.release(x, y)) {
      return true;
    }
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
    dirty = true;
    return true;
  }

  private void push(HudLayout previous) {
    undo.addFirst(previous);
    while (undo.size() > UNDO_LIMIT) {
      undo.removeLast();
    }
  }

  private void cycle(int direction) {
    int count = layout.widgets().size();
    if (count == 0) {
      return;
    }
    int index = selected == null ? (direction > 0 ? -1 : 0) : layout.indexOf(selected);
    selected = layout.widgets().get(Math.floorMod(index + direction, count)).key();
    dirty = true;
  }

  private void outline(UiDraw draw, HudRect rect, Theme theme, HudWidgetSpec spec) {
    draw.hairlineH(rect.x - 1, rect.right() + 1, rect.y - 1, theme.line());
    draw.hairlineH(rect.x - 1, rect.right() + 1, rect.bottom(), theme.line());
    draw.hairlineV(rect.x - 1, rect.y - 1, rect.bottom() + 1, theme.line());
    draw.hairlineV(rect.right(), rect.y - 1, rect.bottom() + 1, theme.line());
    draw.fill(rect.x - 3, rect.y - 3, rect.x + 1, rect.y + 1, theme.line());
    draw.fill(rect.right() - 1, rect.y - 3, rect.right() + 3, rect.y + 1, theme.line());
    draw.fill(rect.x - 3, rect.bottom() - 1, rect.x + 1, rect.bottom() + 3, theme.line());
    draw.fill(rect.right() - HANDLE + 1, rect.bottom() - HANDLE + 1, rect.right() + 3, rect.bottom() + 3, theme.line());
    String info = rect.w + " x " + rect.h + "  " + Lang.get(anchorKey(spec.placement().anchor())).toUpperCase(Locale.ROOT);
    int labelY = rect.y - 4 - UiFont.CAPTION.size() >= 0 ? rect.y - 4 - UiFont.CAPTION.size() : rect.bottom() + 5;
    draw.text(info, rect.x, labelY, theme.line(), UiFont.CAPTION, true);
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

  private void rebuild(UiDraw draw) {
    controls.clear();
    HudWidgetSpec spec = selected == null ? null : layout.widget(selected);
    if (spec == null) {
      toolbar(draw, 0, width);
      return;
    }
    HudRect rect = renderer.rect(layout.indexOf(spec.key()));
    inspectorX = rect.x + rect.w / 2 < width / 2 ? width - INSPECTOR_W - 4 : 4;
    boolean right = inspectorX > 4;
    toolbar(draw, right ? 0 : INSPECTOR_W + 8, right ? inspectorX - 4 : width);
    inspector(draw, spec);
  }

  private void toolbar(UiDraw draw, int left, int right) {
    ClientLook look = Tokens.current();
    String[] labels = {Lang.get("react.client.style." + look.style().id()),
        Lang.get("react.client.theme." + look.theme().id()), Lang.get("react.client.hud.edit.add"),
        Lang.get("react.client.hud.edit.layouts"), Lang.get("react.client.hud.edit.settings"),
        Lang.get("react.client.hud.edit.undo"), Lang.get("react.client.hud.edit.done")};
    Glyph[] glyphs = {Glyph.STYLE, Glyph.THEME, Glyph.PLUS, Glyph.EXPAND, Glyph.CONFIG, Glyph.BACK, Glyph.CHECK};
    Runnable[] actions = {() -> Tokens.style(Tokens.current().style().next()), Tokens::cycleTheme, () -> {
      addMenu = !addMenu;
      dirty = true;
    }, () -> ReactClient.host().open(new HudLayoutScreen(renderer)), () -> ClientSettingsScreen.open(this),
        this::undo, () -> ReactClient.host().close()};
    HudWidgetType[] types = HudWidgetType.values();
    int room = right - left - 8;
    boolean compact = rowWidth(draw, labels, glyphs, false) + 8 > room;
    int[] widths = new int[labels.length];
    int total = -2;
    for (int index = 0; index < labels.length; index++) {
      widths[index] = HudControls.width(draw, compact && index > 1 ? "" : labels[index], glyphs[index])
          + (index == 1 ? 8 : 0);
      total += widths[index] + 2;
    }
    int addRow = -2;
    for (HudWidgetType type : types) {
      addRow += HudControls.width(draw, compact ? "" : Lang.get(type.labelKey()), type.glyph()) + 2;
    }
    toolbarW = Math.max(total, addMenu ? addRow : 0) + 8;
    toolbarX = left + (right - left - toolbarW) / 2;
    toolbarY = Math.min(height - toolbarH() - 2, height / 2 + 24);
    int x = toolbarX + 4;
    int y = toolbarY + 3;
    for (int index = 0; index < labels.length; index++) {
      String label = compact && index > 1 ? "" : labels[index];
      HudControls.Control control = index == 1
          ? controls.chip(x, y, widths[index], label, look.theme().line(), actions[index])
          : controls.button(x, y, widths[index], label, glyphs[index], actions[index]);
      control.selected(index == 2 && addMenu).enabled(index != 5 || !undo.isEmpty());
      x += widths[index] + 2;
    }
    if (addMenu) {
      int rowX = toolbarX + 4;
      for (HudWidgetType type : types) {
        String label = compact ? "" : Lang.get(type.labelKey());
        int w = HudControls.width(draw, label, type.glyph());
        controls.button(rowX, y + HudControls.HEIGHT + 4, w, label, type.glyph(), () -> add(type));
        rowX += w + 2;
      }
    }
  }

  private static int rowWidth(UiDraw draw, String[] labels, Glyph[] glyphs, boolean compact) {
    int total = -2;
    for (int index = 0; index < labels.length; index++) {
      total += HudControls.width(draw, compact && index > 1 ? "" : labels[index], glyphs[index]) + 2;
    }
    return total + 8;
  }

  private int toolbarH() {
    return HudControls.HEIGHT + 6 + (addMenu ? HudControls.HEIGHT + 4 : 0);
  }

  private void inspector(UiDraw draw, HudWidgetSpec spec) {
    int index = layout.indexOf(spec.key());
    HudRect rect = renderer.rect(index);
    HudWidget widget = renderer.widget(index);
    HudPlacement placement = spec.placement();
    boolean source = spec.type() == HudWidgetType.GRAPH || spec.type() == HudWidgetType.GAUGE
        || spec.type() == HudWidgetType.MAP;
    boolean variant = spec.type() == HudWidgetType.GRAPH || spec.type() == HudWidgetType.MAP;
    int rows = 6 + (source ? 1 : 0) + (variant ? 1 : 0) + (widget.widthAdjustable() ? 1 : 0);
    inspectorH = Tokens.HEADER + rows * (HudControls.HEIGHT + 2) + 6;
    inspectorY = Math.max(4, Math.min(height - inspectorH - 4, (height - inspectorH) / 2));
    int y = inspectorY + Tokens.HEADER;
    if (source) {
      stepper(y, "react.client.hud.edit.source", sourceLabel(spec), () -> cycleSource(spec, -1),
          () -> cycleSource(spec, 1));
      y += HudControls.HEIGHT + 2;
    }
    if (variant) {
      stepper(y, "react.client.hud.edit.variant", variantLabel(spec), () -> cycleVariant(spec, -1),
          () -> cycleVariant(spec, 1));
      y += HudControls.HEIGHT + 2;
    }
    stepper(y, "react.client.hud.edit.scale", String.format(Locale.ROOT, "%.2f", placement.scale()),
        () -> commit(layout.replaced(spec.placed(placement.scaled(placement.scale() - SCALE_STEP)))),
        () -> commit(layout.replaced(spec.placed(placement.scaled(placement.scale() + SCALE_STEP)))));
    y += HudControls.HEIGHT + 2;
    stepper(y, "react.client.hud.edit.opacity", Math.round(placement.opacity() * 100.0) + "%",
        () -> commit(layout.replaced(spec.placed(placement.faded(placement.opacity() - OPACITY_STEP)))),
        () -> commit(layout.replaced(spec.placed(placement.faded(placement.opacity() + OPACITY_STEP)))));
    y += HudControls.HEIGHT + 2;
    if (widget.widthAdjustable()) {
      double current = placement.width() > 0.0 ? placement.width() : rect.w / placement.scale();
      stepper(y, "react.client.hud.edit.width", placement.width() > 0.0 ? Long.toString(Math.round(placement.width()))
              : Lang.get("react.client.hud.edit.auto"),
          () -> commit(layout.replaced(spec.placed(placement.widened(Math.max(HudPlacement.MIN_WIDTH,
              current - WIDTH_STEP))))),
          () -> commit(layout.replaced(spec.placed(placement.widened(current + WIDTH_STEP)))));
      y += HudControls.HEIGHT + 2;
    }
    int left = inspectorX + 6;
    int inner = INSPECTOR_W - 12;
    controls.text(left, y, 52, Lang.get("react.client.hud.edit.visible"), true);
    String state = Lang.get(placement.visible() ? "react.client.hud.edit.on" : "react.client.hud.edit.off");
    controls.button(left + 54, y, inner - 54, state, placement.visible() ? Glyph.EYE : Glyph.EYE_OFF,
        () -> commit(layout.replaced(spec.placed(placement.shown(!placement.visible()))))).selected(placement.visible());
    y += HudControls.HEIGHT + 2;
    controls.text(left, y, 52, Lang.get("react.client.hud.edit.anchor"), true);
    controls.text(left + 54, y, inner - 54, Lang.get(anchorKey(placement.anchor())), false);
    y += HudControls.HEIGHT + 2;
    controls.button(left, y, inner, Lang.get("react.client.hud.edit.reset"), Glyph.RESET,
        () -> commit(layout.replaced(spec.placed(new HudPlacement(placement.anchor(), placement.offsetX(),
            placement.offsetY(), 1.0, 1.0, placement.visible(), 0.0)))));
    y += HudControls.HEIGHT + 2;
    controls.button(left, y, inner, Lang.get("react.client.hud.edit.remove"), Glyph.DELETE, this::remove);
  }

  private void stepper(int y, String labelKey, String value, Runnable down, Runnable up) {
    int left = inspectorX + 6;
    int inner = INSPECTOR_W - 12;
    controls.text(left, y, 52, Lang.get(labelKey), true);
    controls.button(left + 54, y, 14, "", Glyph.MINUS, down);
    controls.text(left + 70, y, inner - 86, value, false);
    controls.button(left + inner - 14, y, 14, "", Glyph.PLUS, up);
  }

  private String sourceLabel(HudWidgetSpec spec) {
    if (spec.source().isEmpty()) {
      return Tokens.MISSING;
    }
    if (spec.type() == HudWidgetType.MAP) {
      for (HudData.MapChoice choice : renderer.data().maps()) {
        if (choice.id().equals(spec.source())) {
          return clip(choice.name());
        }
      }
      return clip(spec.source());
    }
    return clip(renderer.data().label(spec.source()));
  }

  private static String clip(String text) {
    return text.length() > 12 ? text.substring(0, 11) + "." : text;
  }

  private String variantLabel(HudWidgetSpec spec) {
    if (spec.type() == HudWidgetType.MAP) {
      int[] grid = MapWidget.grid(spec.variant());
      return grid[0] + "x" + grid[1];
    }
    return Lang.get(HudWidgetSpec.AREA.equals(spec.variant()) ? "react.client.hud.edit.area"
        : "react.client.hud.edit.line");
  }

  private void cycleSource(HudWidgetSpec spec, int direction) {
    renderer.wantPickers();
    List<String> choices = sourceChoices(spec);
    if (choices.isEmpty()) {
      return;
    }
    int index = choices.indexOf(spec.source());
    String next = choices.get(Math.floorMod(index < 0 ? (direction > 0 ? -1 : 0) + direction : index + direction,
        choices.size()));
    HudWidgetSpec changed = spec.sourced(next);
    if (spec.type() == HudWidgetType.MAP) {
      for (HudData.MapChoice choice : renderer.data().maps()) {
        if (choice.id().equals(next)) {
          changed = changed.varied(choice.gridW() + "x" + choice.gridH());
        }
      }
    }
    commit(layout.replaced(changed));
  }

  /** Map renderer ids, or sampler ids: the full catalog when it has arrived, else the monitor's and the HUD's. */
  List<String> sourceChoices(HudWidgetSpec spec) {
    List<String> choices = new ArrayList<>();
    HudData data = renderer.data();
    if (spec.type() == HudWidgetType.MAP) {
      for (HudData.MapChoice choice : data.maps()) {
        choices.add(choice.id());
      }
      return choices;
    }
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

  private void cycleVariant(HudWidgetSpec spec, int direction) {
    if (spec.type() == HudWidgetType.MAP) {
      int[] grid = MapWidget.grid(spec.variant());
      int index = 0;
      for (int candidate = 0; candidate < GRIDS.length; candidate++) {
        if (GRIDS[candidate].equals(grid[0] + "x" + grid[1])) {
          index = candidate;
        }
      }
      commit(layout.replaced(spec.varied(GRIDS[Math.floorMod(index + direction, GRIDS.length)])));
      return;
    }
    commit(layout.replaced(spec.varied(HudWidgetSpec.AREA.equals(spec.variant()) ? HudWidgetSpec.LINE
        : HudWidgetSpec.AREA)));
  }

  static String anchorKey(HudAnchor anchor) {
    return "react.client.hud.anchor." + anchor.name().toLowerCase(Locale.ROOT);
  }

  private enum Drag {
    NONE,
    MOVE,
    RESIZE
  }
}
