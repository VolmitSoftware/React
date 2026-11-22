package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Toggle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A group of items with their switches in the stage and the shown item's fields in the inspector: a feature category,
 * the tweaks, the config sections, or a group of the server's settings menu. Hovering an item previews it; a click
 * commits it. Every switch and value goes to the server at once and waits for its answer.
 */
final class ItemsView extends ControlView implements Rows.Listener, Editors.Listener {
  private final ControlSource source;
  private final String group;
  private final String needs;
  private final Rows rows = new Rows(this);
  private final Editors editors = new Editors(this);
  private final Map<String, Boolean> flips = new HashMap<>();
  private final List<Rows.Row> shownRows = new ArrayList<>();
  private final String applying = Lang.get("react.client.controls.verb.applying");
  private String title;
  private String selected;
  private String preview;
  private long leftAtMs = -1L;
  private List<ControlSource.Item> builtFrom;
  private int toggleX;
  private int toggleY;
  private int metaOn;
  private int metaTotal = -1;
  private String metaText;

  /** {@code needs} names the role the API asks for changes, {@code operator} or {@code admin}; null for none. */
  ItemsView(ControlsHost host, ControlSource source, String group, String title, String needs) {
    super(host);
    this.source = source;
    this.group = group;
    this.title = title;
    this.needs = needs;
    rows.empty(Lang.get("react.client.controls.empty"));
  }

  ControlSource source() {
    return source;
  }

  String group() {
    return group;
  }

  Editors editors() {
    return editors;
  }

  Rows rows() {
    return rows;
  }

  private boolean writable() {
    return source.writable() && needs == null;
  }

  @Override
  String stageTitle() {
    return title;
  }

  @Override
  String stageMeta() {
    for (ControlSource.Group known : source.groups()) {
      if (known.id().equals(group)) {
        int count = known.total() < 0 ? rows.rows().size() : known.total();
        if (count != metaTotal || known.on() != metaOn || metaText == null) {
          metaTotal = count;
          metaOn = known.on();
          metaText = known.total() < 0 ? Integer.toString(count)
              : Lang.get("react.client.controls.on_count", known.on(), known.total());
        }
        return metaText;
      }
    }
    return "";
  }

  @Override
  String inspectorTitle() {
    ControlSource.Item item = item(shown());
    return item == null ? "" : item.label();
  }

  /** The item the inspector shows: the preview while it lasts, else the selection. */
  String shown() {
    if (editors.editing()) {
      return preview != null ? preview : selected;
    }
    if (preview != null && leftAtMs >= 0L && Motion.now() - leftAtMs >= Tokens.INSPECTOR_RETURN_MS) {
      preview = null;
      leftAtMs = -1L;
    }
    return preview != null ? preview : selected;
  }

  ControlSource.Item item(String id) {
    List<ControlSource.Item> items = source.items(group);
    if (items == null || id == null) {
      return null;
    }
    for (ControlSource.Item item : items) {
      if (item.id().equals(id)) {
        return item;
      }
    }
    return null;
  }

  @Override
  void layout() {
    rows.bounds(sx, sy, sw, sh);
    int bottom = writable() ? iy + ih : iy + ih - Tokens.ROW;
    editors.bounds(ix, iy, iw, Math.max(0, bottom - iy));
    toggleX = ix + iw - Tokens.GRID - Toggle.TRACK_W;
    toggleY = iHead + (Tokens.PANE_HEAD - Toggle.TRACK_H) / 2;
  }

  private void sync() {
    source.select(group, selected);
    List<ControlSource.Item> items = source.items(group);
    if (items == null) {
      return;
    }
    if (items != builtFrom || !flips.isEmpty()) {
      builtFrom = items;
      shownRows.clear();
      for (ControlSource.Item item : items) {
        Boolean flip = flips.get(item.id());
        shownRows.add(Rows.Row.of(item.id(), item.label(), "").on(flip != null ? flip : item.on(), flip != null));
      }
      rows.rows(new ArrayList<>(shownRows));
    }
    if (selected == null && !items.isEmpty()) {
      selected = items.get(0).id();
    }
    rows.select(selected);
    rows.locked(!writable());
    editors.locked(!writable());
    String shown = shown();
    List<Field> fields = source.fields(group, shown);
    editors.fields(fields);
  }

  @Override
  void renderStage(UiDraw draw, RenderContext context) {
    sync();
    if (source.items(group) == null) {
      loading(draw, context, sx, sy, sw, sh);
      return;
    }
    rows.render(draw, context);
  }

  @Override
  void renderInspector(UiDraw draw, RenderContext context) {
    sync();
    String shown = shown();
    ControlSource.Item item = item(shown);
    if (item != null && item.on() != null) {
      Boolean flip = flips.get(item.id());
      boolean on = flip != null ? flip : item.on();
      ControlState state = flip != null ? ControlState.PENDING : writable() ? ControlState.NORMAL
          : ControlState.DISABLED;
      context.skin().toggle(draw, toggleX, toggleY, Toggle.TRACK_W, Toggle.TRACK_H, context.theme(), on ? 1.0F : 0.0F,
          inside(context.mouseX(), context.mouseY(), toggleX, toggleY, Toggle.TRACK_W, Toggle.TRACK_H) ? 1.0F : 0.0F,
          state);
    }
    if (shown != null && source.fields(group, shown) == null) {
      loading(draw, context, ix, iy, iw, ih);
    } else {
      editors.render(draw, context);
    }
    if (!writable()) {
      line(draw, context, Glyph.LOCK, refusal(), ix, iy + ih - Tokens.ROW, iw);
    }
  }

  private String refusal() {
    if (needs != null) {
      return role(needs);
    }
    return Lang.get("react.client.controls.menu.closed");
  }

  @Override
  boolean mouse(UiMouseEvent event) {
    if (event.action() == UiMouseEvent.Action.PRESS && inside(event.x(), event.y(), toggleX - Tokens.GRID, iHead,
        Toggle.TRACK_W + 2 * Tokens.GRID, Tokens.PANE_HEAD)) {
      ControlSource.Item item = item(shown());
      if (item != null && item.on() != null) {
        flip(item.id(), !(flips.containsKey(item.id()) ? flips.get(item.id()) : item.on()));
      }
      return true;
    }
    if (editors.mouse(event)) {
      return true;
    }
    return rows.mouse(event);
  }

  @Override
  boolean scroll(double mouseX, double mouseY, double amount) {
    return editors.scroll(mouseX, mouseY, amount) || rows.scroll(mouseX, mouseY, amount);
  }

  @Override
  boolean key(UiKeyEvent event, int pane) {
    if (pane == PANE_INSPECTOR) {
      return editors.key(event);
    }
    return rows.key(event);
  }

  @Override
  boolean character(int codePoint, int modifiers) {
    return editors.character(codePoint, modifiers);
  }

  @Override
  boolean back() {
    if (editors.editing()) {
      editors.stopEditing(false);
      return true;
    }
    return source instanceof MenuControlSource menu && menu.closeSection(group, selected);
  }

  @Override
  void navigate(List<String> rest, Route route) {
    selected = rest.isEmpty() ? null : rest.get(0);
    preview = null;
  }

  @Override
  List<String> rest() {
    return selected == null ? List.of() : List.of(selected);
  }

  @Override
  List<String> crumbs() {
    ControlSource.Item item = item(selected);
    List<String> out = new ArrayList<>();
    if (selected != null) {
      out.add(item == null ? Format.title(selected) : item.label());
    }
    if (source instanceof MenuControlSource menu) {
      out.addAll(menu.sections(group, selected));
    }
    return out;
  }

  @Override
  public void preview(String id) {
    if (!(source instanceof ApiControlSource)) {
      return;
    }
    if (id != null) {
      preview = id;
      leftAtMs = -1L;
    } else if (preview != null && leftAtMs < 0L) {
      leftAtMs = Motion.now();
    }
  }

  @Override
  public void commit(String id) {
    selected = id;
    preview = null;
    leftAtMs = -1L;
    editors.cursor(-1);
  }

  @Override
  public void flip(String id, boolean on) {
    if (!writable() || flips.containsKey(id)) {
      return;
    }
    flips.put(id, on);
    ControlSource.Item item = item(id);
    String label = item == null ? id : item.label();
    host.track(source.toggle(group, id, on), applying, () -> {
      flips.remove(id);
      builtFrom = null;
      host.undo().push(label, () -> flip(id, !on));
    }, () -> {
      flips.remove(id);
      builtFrom = null;
    });
  }

  @Override
  public void commit(Field field, String text) {
    send(field, text, true);
  }

  private void send(Field field, String text, boolean record) {
    if (!writable() || field.pending()) {
      return;
    }
    String before = field.value();
    String item = shown();
    field.draft(text);
    field.send();
    host.track(source.set(group, item, field, text), applying, () -> {
      field.accepted();
      if (record) {
        host.undo().push(field.label(), () -> send(field, before, false));
      }
    }, field::rejected);
  }

  @Override
  public void open(Field field) {
    if (source instanceof MenuControlSource menu) {
      host.track(menu.openSection(group, shown(), field), Lang.get("react.client.controls.verb.opening"), () -> {
      }, () -> {
      });
    }
  }

  @Override
  public void language(Field field) {
    if (source instanceof MenuControlSource menu) {
      host.track(menu.language(group, shown(), field), Lang.get("react.client.controls.verb.opening"), () -> {
      }, () -> {
      });
    }
  }

  /** Flips item {@code id} to {@code on} through its row switch; false when it has no switch or is waiting. */
  boolean press(String id, boolean on) {
    ControlSource.Item item = item(id);
    if (item == null || item.on() == null || flips.containsKey(id) || !writable()) {
      return false;
    }
    if (item.on() != on) {
      flip(id, on);
    }
    return true;
  }

  /** True while no switch or value of this view waits for the server. */
  boolean idle() {
    if (!flips.isEmpty()) {
      return false;
    }
    for (Field field : editors.fields()) {
      if (field.pending()) {
        return false;
      }
    }
    return true;
  }

  /** Arms keyboard focus on the stage row of {@code id}. */
  void cursor(String id) {
    rows.cursor(id);
  }
}
