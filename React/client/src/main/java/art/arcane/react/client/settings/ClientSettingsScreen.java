package art.arcane.react.client.settings;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.hud.HudConfig;
import art.arcane.react.client.hud.HudControls;
import art.arcane.react.client.hud.HudPlacement;
import art.arcane.react.client.hud.HudRenderer;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;

import java.util.Locale;

/** Style, theme, reduced motion, vanilla monitor replacement, HUD period and widget defaults. */
public final class ClientSettingsScreen implements UiScreen {
  private static final int PANEL_W = 280;
  private static final int LABEL_W = 96;
  private static final int ROWS = 8;
  private static final double SCALE_STEP = 0.25;
  private static final double OPACITY_STEP = 0.1;

  private final HudRenderer renderer;
  private final UiScreen parent;
  private final HudControls controls = new HudControls();
  private ClientLook builtFor;
  private HudConfig builtFrom;
  private int panelX;
  private int panelY;
  private int panelW;
  private int panelH;

  public ClientSettingsScreen(HudRenderer renderer, UiScreen parent) {
    this.renderer = renderer;
    this.parent = parent;
  }

  public static void open() {
    open(null);
  }

  /** Opens the settings; Done returns to {@code parent}, or closes when it is null. */
  public static void open(UiScreen parent) {
    ReactClient.host().open(new ClientSettingsScreen(ReactClient.hud(), parent));
  }

  @Override
  public void init(int width, int height) {
    builtFrom = null;
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
    panelW = Math.min(PANEL_W, draw.width() - 16);
    panelH = Tokens.HEADER + ROWS * (HudControls.HEIGHT + 4) + 8;
    panelX = (draw.width() - panelW) / 2;
    panelY = (draw.height() - panelH) / 2;
    HudConfig config = renderer.config();
    if (config != builtFrom || !Tokens.current().equals(builtFor)) {
      builtFrom = config;
      builtFor = Tokens.current();
      rebuild(draw, config);
    }
    Theme theme = Tokens.current().theme();
    Skin skin = Tokens.current().style().skin();
    skin.frame(draw, panelX, panelY, panelW, panelH, theme, FrameRole.DIALOG);
    skin.header(draw, panelX + Tokens.PAD, panelY, panelW - 2 * Tokens.PAD, Tokens.HEADER, theme,
        Lang.get("react.client.settings.title").toUpperCase(Locale.ROOT));
    controls.render(draw, skin, theme, mouseX, mouseY);
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (event.action() == UiMouseEvent.Action.PRESS) {
      return controls.press(event.x(), event.y());
    }
    if (event.action() == UiMouseEvent.Action.RELEASE) {
      return controls.release(event.x(), event.y());
    }
    return false;
  }

  @Override
  public boolean key(UiKeyEvent event) {
    if (event.action() == UiKeyEvent.Action.PRESS && event.key() == UiKeys.ESCAPE) {
      done();
      return true;
    }
    return false;
  }

  void apply(HudConfig next) {
    renderer.apply(next);
  }

  private void done() {
    if (parent == null) {
      ReactClient.host().close();
    } else {
      ReactClient.host().open(parent);
    }
  }

  private void rebuild(UiDraw draw, HudConfig config) {
    controls.clear();
    int left = panelX + Tokens.PAD;
    int field = left + LABEL_W;
    int fieldW = panelX + panelW - Tokens.PAD - field;
    int y = panelY + Tokens.HEADER;
    int step = HudControls.HEIGHT + 4;

    label(left, y, "react.client.settings.style");
    segments(field, y, fieldW, Style.values().length, (int index) -> {
      Style style = Style.values()[index];
      return new Segment(Lang.get("react.client.style." + style.id()), style == config.look().style(),
          () -> apply(config.withLook(new ClientLook(config.look().theme(), style))));
    });
    y += step;
    label(left, y, "react.client.settings.theme");
    segments(field, y, fieldW, Theme.ALL.size(), (int index) -> {
      Theme theme = Theme.ALL.get(index);
      return new Segment(Lang.get("react.client.theme." + theme.id()), theme == config.look().theme(),
          () -> apply(config.withLook(new ClientLook(theme, config.look().style()))));
    });
    y += step;
    label(left, y, "react.client.settings.reduced_motion");
    toggle(field, y, fieldW, config.reducedMotion(), () -> apply(config.withReducedMotion(!config.reducedMotion())));
    y += step;
    label(left, y, "react.client.settings.replace_vanilla");
    toggle(field, y, fieldW, config.replaceVanilla(), () -> apply(config.withReplaceVanilla(!config.replaceVanilla())));
    y += step;
    label(left, y, "react.client.settings.hud_period");
    stepper(field, y, fieldW, Lang.get("react.client.settings.ms", config.hudPeriodMs()),
        () -> apply(config.withPeriod(config.hudPeriodMs() - HudConfig.PERIOD_STEP_MS)),
        () -> apply(config.withPeriod(config.hudPeriodMs() + HudConfig.PERIOD_STEP_MS)),
        config.hudPeriodMs() > HudConfig.MIN_PERIOD_MS, config.hudPeriodMs() < HudConfig.MAX_PERIOD_MS);
    y += step;
    label(left, y, "react.client.settings.widget_scale");
    stepper(field, y, fieldW, String.format(Locale.ROOT, "%.2f", config.defaultScale()),
        () -> apply(config.withDefaults(config.defaultScale() - SCALE_STEP, config.defaultOpacity())),
        () -> apply(config.withDefaults(config.defaultScale() + SCALE_STEP, config.defaultOpacity())),
        config.defaultScale() > HudPlacement.MIN_SCALE, config.defaultScale() < HudPlacement.MAX_SCALE);
    y += step;
    label(left, y, "react.client.settings.widget_opacity");
    stepper(field, y, fieldW, Math.round(config.defaultOpacity() * 100.0) + "%",
        () -> apply(config.withDefaults(config.defaultScale(), config.defaultOpacity() - OPACITY_STEP)),
        () -> apply(config.withDefaults(config.defaultScale(), config.defaultOpacity() + OPACITY_STEP)),
        config.defaultOpacity() > HudPlacement.MIN_OPACITY + 1e-6, config.defaultOpacity() < 1.0 - 1e-6);
    y += step + 2;
    int half = (panelW - 2 * Tokens.PAD - 2) / 2;
    controls.button(left, y, half, Lang.get("react.client.settings.edit_hud"), Glyph.MOVE, renderer::openEditor);
    controls.button(left + half + 2, y, half, Lang.get("react.client.settings.done"), Glyph.CHECK, this::done);
  }

  private void label(int x, int y, String key) {
    controls.text(x, y, LABEL_W - 4, Lang.get(key), true);
  }

  private void toggle(int x, int y, int w, boolean on, Runnable flip) {
    controls.button(x, y, w, Lang.get(on ? "react.client.settings.on" : "react.client.settings.off"),
        on ? Glyph.CHECK : Glyph.MINUS, flip).selected(on);
  }

  private void stepper(int x, int y, int w, String value, Runnable down, Runnable up, boolean canDown, boolean canUp) {
    controls.button(x, y, 16, "", Glyph.MINUS, down).enabled(canDown);
    controls.text(x + 18, y, w - 36, value, false);
    controls.button(x + w - 16, y, 16, "", Glyph.PLUS, up).enabled(canUp);
  }

  private void segments(int x, int y, int w, int count, SegmentSource source) {
    int each = (w - (count - 1) * 2) / count;
    for (int index = 0; index < count; index++) {
      Segment segment = source.segment(index);
      controls.button(x + index * (each + 2), y, each, segment.label, null, segment.action).selected(segment.selected);
    }
  }

  @FunctionalInterface
  private interface SegmentSource {
    Segment segment(int index);
  }

  private record Segment(String label, boolean selected, Runnable action) {
  }
}
