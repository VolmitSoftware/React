package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ControlState;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.Button;

import java.util.ArrayList;
import java.util.List;

/** The bundled presets in the stage and the chosen one in the inspector, applied after an inline confirm. */
final class PresetsView extends ControlView implements Rows.Listener {
  private static final int APPLY_W = 72;

  private final ControlSource source;
  private final Runnable applied;
  private final Rows rows = new Rows(this);
  private final Button apply = new Button(Lang.get("react.client.controls.apply"), Glyph.CHECK, this::apply);
  private List<ControlSource.Preset> builtFrom;
  private String selected;
  private Request sending;

  PresetsView(ControlsHost host, ControlSource source, Runnable applied) {
    super(host);
    this.source = source;
    this.applied = applied;
    apply.primary(true);
    apply.confirm(true);
  }

  @Override
  String stageTitle() {
    return Lang.get("react.client.controls.node.presets");
  }

  @Override
  String inspectorTitle() {
    ControlSource.Preset preset = preset(selected);
    return preset == null ? "" : preset.label();
  }

  @Override
  boolean inspectorFoot() {
    return true;
  }

  private ControlSource.Preset preset(String id) {
    for (ControlSource.Preset preset : source.presets()) {
      if (preset.id().equals(id)) {
        return preset;
      }
    }
    return null;
  }

  @Override
  void layout() {
    rows.bounds(sx, sy, sw, sh);
    apply.bounds(ix + iw - APPLY_W - Tokens.GRID, iFoot + (Tokens.ROW_CONTROL - Tokens.ROW) / 2, APPLY_W, Tokens.ROW);
  }

  private void sync() {
    List<ControlSource.Preset> presets = source.presets();
    if (presets != builtFrom || rows.rows().size() != presets.size()) {
      builtFrom = presets;
      List<Rows.Row> list = new ArrayList<>();
      for (ControlSource.Preset preset : presets) {
        list.add(Rows.Row.of(preset.id(), preset.label(), ""));
      }
      rows.rows(list);
    }
    if (selected == null && !presets.isEmpty()) {
      selected = presets.get(0).id();
    }
    rows.select(selected);
    boolean waiting = sending != null && sending.state() == Request.State.PENDING;
    apply.state(waiting ? ControlState.PENDING : source.writable() && preset(selected) != null ? ControlState.NORMAL
        : ControlState.DISABLED);
  }

  @Override
  void renderStage(UiDraw draw, RenderContext context) {
    sync();
    rows.render(draw, context);
  }

  @Override
  void renderInspector(UiDraw draw, RenderContext context) {
    sync();
    if (!source.writable()) {
      line(draw, context, Glyph.LOCK, role("admin"), ix, iy + ih - Tokens.ROW, iw);
    }
    apply.render(draw, context);
  }

  void apply() {
    ControlSource.Preset preset = preset(selected);
    if (preset == null || !source.writable()) {
      return;
    }
    sending = source.preset(preset.id());
    host.track(sending, Lang.get("react.client.controls.verb.applying"), applied, () -> {
    });
  }

  boolean idle() {
    return sending == null || sending.state() != Request.State.PENDING;
  }

  @Override
  boolean mouse(UiMouseEvent event) {
    return apply.mouse(event) || rows.mouse(event);
  }

  @Override
  boolean scroll(double mouseX, double mouseY, double amount) {
    return rows.scroll(mouseX, mouseY, amount);
  }

  @Override
  boolean key(UiKeyEvent event, int pane) {
    if (pane == PANE_INSPECTOR) {
      if (apply.key(event)) {
        return true;
      }
      if (event.action() != UiKeyEvent.Action.RELEASE && (event.key() == art.arcane.react.client.ui.UiKeys.ENTER
          || event.key() == art.arcane.react.client.ui.UiKeys.SPACE)) {
        return apply.activate();
      }
      return false;
    }
    return rows.key(event);
  }

  @Override
  boolean back() {
    if (apply.confirming()) {
      apply.cancelConfirm();
      return true;
    }
    return false;
  }

  @Override
  void navigate(List<String> rest, Route route) {
    selected = rest.isEmpty() ? null : rest.get(0);
  }

  @Override
  List<String> rest() {
    return selected == null ? List.of() : List.of(selected);
  }

  @Override
  List<String> crumbs() {
    ControlSource.Preset preset = preset(selected);
    return selected == null ? List.of() : List.of(preset == null ? selected : preset.label());
  }

  @Override
  public void preview(String id) {
  }

  @Override
  public void commit(String id) {
    selected = id;
    apply.cancelConfirm();
  }

  @Override
  public void flip(String id, boolean on) {
  }

  /** Selects {@code id} and presses APPLY twice, the confirm included; false when it cannot. */
  boolean press(String id) {
    commit(id);
    sync();
    if (!apply.enabled()) {
      return false;
    }
    apply.activate();
    apply.activate();
    return true;
  }
}
