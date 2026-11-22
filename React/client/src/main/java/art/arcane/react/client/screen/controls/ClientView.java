package art.arcane.react.client.screen.controls;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.hud.HudConfig;
import art.arcane.react.client.hud.HudRenderer;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiMouseEvent;

import java.util.List;

/**
 * A pane of this client's own settings: the stage holds the editors, each change saves as it is made, and Ctrl+Z puts
 * the whole previous configuration back. Subclasses name the fields and how a value lands in the configuration.
 */
abstract class ClientView extends ControlView implements Editors.Listener {
  protected final HudRenderer renderer;
  protected final Editors editors = new Editors(this);
  private HudConfig shownFrom;

  protected ClientView(ControlsHost host, HudRenderer renderer) {
    super(host);
    this.renderer = renderer;
  }

  /** The fields, built once. */
  abstract List<Field> fields();

  /** Reloads every field from {@code config}. */
  abstract void reload(HudConfig config);

  /** {@code config} with {@code field} set to {@code text}. */
  abstract HudConfig applied(HudConfig config, Field field, String text);

  protected void sync() {
    editors.fields(fields());
    HudConfig config = renderer.config();
    if (config != shownFrom) {
      shownFrom = config;
      reload(config);
    }
  }

  @Override
  public void commit(Field field, String text) {
    if (!field.valid(text)) {
      return;
    }
    HudConfig before = renderer.config();
    HudConfig after = applied(before, field, text);
    if (after == before) {
      return;
    }
    field.draft(text);
    field.accepted();
    renderer.apply(after);
    host.undo().push(field.label(), () -> renderer.apply(before));
  }

  @Override
  boolean mouse(UiMouseEvent event) {
    return editors.mouse(event);
  }

  @Override
  boolean scroll(double mouseX, double mouseY, double amount) {
    return editors.scroll(mouseX, mouseY, amount);
  }

  @Override
  boolean key(UiKeyEvent event, int pane) {
    return pane == PANE_STAGE && editors.key(event);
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
    return false;
  }

  @Override
  void navigate(List<String> rest, Route route) {
  }

  @Override
  List<String> rest() {
    return List.of();
  }

  @Override
  List<String> crumbs() {
    return List.of();
  }

  @Override
  boolean deeper() {
    return false;
  }

  static HudRenderer hud() {
    return ReactClient.hud();
  }

  void renderEditors(UiDraw draw, RenderContext context) {
    sync();
    editors.render(draw, context);
  }
}
