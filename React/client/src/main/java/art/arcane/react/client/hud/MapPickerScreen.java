package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.screen.maps.MapsTab;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * Chooses the renderer a map widget shows: the Maps tab's gallery (search, category rail, live thumbnails within the
 * open-map limit) in a dialog, with the current renderer marked. Opening one previews it large with its wall size;
 * Use confirms, Cancel or Escape leaves it as it was.
 */
public final class MapPickerScreen implements UiScreen {
  private static final int MAX_W = 460;
  private static final int MAX_H = 300;
  private static final int MARGIN = 12;

  private final MapsTab tab;
  private final Runnable onCancel;
  private final HudControls controls = new HudControls();
  private final RenderContext context = new RenderContext();
  private final String title = Lang.get("react.client.hud.picker.title").toUpperCase(Locale.ROOT);
  private final String cancelLabel = Lang.get("react.client.hud.picker.cancel");
  private boolean opened;
  private boolean finished;
  private int panelX;
  private int panelY;
  private int panelW;
  private int panelH;
  private int laidW = -1;
  private int laidH = -1;

  public MapPickerScreen(String current, int gridW, int gridH, Consumer<MapsTab.Pick> onPick, Runnable onCancel) {
    this(new MapsTab(), current, gridW, gridH, onPick, onCancel);
  }

  MapPickerScreen(MapsTab tab, String current, int gridW, int gridH, Consumer<MapsTab.Pick> onPick,
      Runnable onCancel) {
    this.tab = tab;
    this.onCancel = onCancel;
    tab.picking(current, gridW, gridH, (MapsTab.Pick pick) -> finish(() -> onPick.accept(pick)));
  }

  /** The gallery inside, for scripted checks. */
  public MapsTab tab() {
    return tab;
  }

  @Override
  public void init(int width, int height) {
    if (!opened) {
      opened = true;
      tab.opened();
    }
    laidW = -1;
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
    context.set(mouseX, mouseY, nowMs);
    if (laidW != draw.width() || laidH != draw.height()) {
      layout(draw);
    }
    Theme theme = context.theme();
    Skin skin = context.skin();
    draw.fill(0, 0, draw.width(), draw.height(), Tokens.SCRIM);
    skin.frame(draw, panelX, panelY, panelW, panelH, theme, FrameRole.DIALOG);
    skin.header(draw, panelX + Tokens.PAD, panelY, panelW - 2 * Tokens.PAD, Tokens.HEADER, theme, title);
    controls.render(draw, skin, theme, mouseX, mouseY);
    tab.render(draw, context);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() == UiMouseEvent.Action.PRESS && controls.press(event.x(), event.y())) {
      return true;
    }
    if (event.action() == UiMouseEvent.Action.RELEASE && controls.release(event.x(), event.y())) {
      return true;
    }
    return tab.mouse(event);
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    return tab.scroll(mouseX, mouseY, amount);
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (tab.key(event)) {
      return true;
    }
    if (event.action() == UiKeyEvent.Action.PRESS && event.key() == UiKeys.ESCAPE) {
      cancel();
      return true;
    }
    return false;
  }

  @Override
  public boolean character(int codePoint, int modifiers) {
    return tab.character(codePoint, modifiers);
  }

  @Override
  public void closed() {
    tab.closed();
    tab.dispose();
  }

  /** Leaves without changing the widget, as Cancel does. */
  public void cancel() {
    finish(onCancel);
  }

  private void finish(Runnable action) {
    if (!finished) {
      finished = true;
      action.run();
    }
  }

  private void layout(UiDraw draw) {
    int width = draw.width();
    int height = draw.height();
    laidW = width;
    laidH = height;
    panelW = Math.max(160, Math.min(MAX_W, width - 2 * MARGIN));
    panelH = Math.max(120, Math.min(MAX_H, height - 2 * MARGIN));
    panelX = (width - panelW) / 2;
    panelY = (height - panelH) / 2;
    controls.clear();
    int cancelW = HudControls.width(draw, cancelLabel, Glyph.CLOSE);
    controls.button(panelX + panelW - Tokens.PAD - cancelW, panelY + (Tokens.HEADER - HudControls.HEIGHT) / 2,
        cancelW, cancelLabel, Glyph.CLOSE, this::cancel);
    tab.bounds(panelX + Tokens.PAD, panelY + Tokens.HEADER + Tokens.GRID, panelW - 2 * Tokens.PAD,
        panelH - Tokens.HEADER - Tokens.GRID - Tokens.PAD);
  }
}
