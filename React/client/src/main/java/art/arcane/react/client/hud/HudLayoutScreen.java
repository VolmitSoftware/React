package art.arcane.react.client.hud;

import art.arcane.react.client.Lang;
import art.arcane.react.client.ReactClient;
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

import java.util.List;
import java.util.Locale;

/** Named layouts: switch, duplicate, delete, reset, the three presets, and clipboard import and export. */
public final class HudLayoutScreen implements UiScreen {
  private static final int PANEL_W = 300;
  private static final int LIST_W = 120;

  private final HudRenderer renderer;
  private final HudControls controls = new HudControls();
  private String picked;
  private String status = "";
  private boolean dirty = true;
  private int panelX;
  private int panelY;
  private int panelW;
  private int panelH;

  public HudLayoutScreen(HudRenderer renderer) {
    this.renderer = renderer;
    this.picked = renderer.config().active();
  }

  @Override
  public void init(int width, int height) {
    dirty = true;
  }

  public String picked() {
    return picked;
  }

  public String status() {
    return status;
  }

  @Override
  public void render(UiDraw draw, int mouseX, int mouseY, long nowMs) {
    HudConfig config = renderer.config();
    if (config.layout(picked) == null) {
      picked = config.active();
    }
    int rows = config.layouts().size();
    panelW = Math.min(PANEL_W, draw.width() - 16);
    int step = HudControls.HEIGHT + 2;
    int actions = 3 * step + 6 + HudControls.HEIGHT + HudPresets.NAMES.size() * step + 6 + step;
    panelH = Math.min(draw.height() - 16, Tokens.HEADER + Math.max(rows * step, actions) + Tokens.PAD);
    panelX = (draw.width() - panelW) / 2;
    panelY = (draw.height() - panelH) / 2;
    if (dirty) {
      dirty = false;
      rebuild(draw, config);
    }
    Theme theme = Tokens.current().theme();
    Skin skin = Tokens.current().style().skin();
    skin.frame(draw, panelX, panelY, panelW, panelH, theme, FrameRole.DIALOG);
    skin.header(draw, panelX + Tokens.PAD, panelY, panelW - 2 * Tokens.PAD, Tokens.HEADER, theme,
        Lang.get("react.client.hud.layouts.title").toUpperCase(Locale.ROOT));
    controls.render(draw, skin, theme, mouseX, mouseY);
    if (!status.isEmpty()) {
      draw.text(status, panelX + Tokens.PAD + LIST_W + 8, panelY + panelH - Tokens.PAD - HudControls.HEIGHT + 4,
          theme.sub(), UiFont.CAPTION);
    }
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
      back();
      return true;
    }
    return false;
  }

  void pick(String name) {
    picked = name;
    status = "";
    dirty = true;
  }

  void use() {
    renderer.apply(renderer.config().withActive(picked));
    dirty = true;
  }

  void duplicate() {
    HudConfig config = renderer.config();
    HudLayout source = config.layout(picked);
    String name = config.freshName(picked);
    renderer.apply(config.withLayout(source.renamed(name)));
    pick(name);
  }

  void delete() {
    renderer.apply(renderer.config().withoutLayout(picked));
    pick(renderer.config().active());
  }

  /** Puts a preset back as it ships; any other layout takes the Operator preset's widgets. */
  void reset() {
    HudLayout preset = HudPresets.named(picked);
    HudLayout widgets = preset == null ? HudPresets.operator() : preset;
    renderer.apply(renderer.config().withLayout(widgets.renamed(picked)));
    dirty = true;
  }

  void preset(String name) {
    renderer.apply(renderer.config().withLayout(HudPresets.named(name)).withActive(name));
    pick(name);
  }

  void exportPicked() {
    ReactClient.host().clipboard(HudConfigCodec.writeLayout(renderer.config().layout(picked)));
    status = Lang.get("react.client.hud.layouts.copied");
    dirty = true;
  }

  void importClipboard() {
    try {
      HudLayout layout = HudConfigCodec.readLayout(ReactClient.host().clipboard());
      HudConfig config = renderer.config();
      String name = config.freshName(layout.name());
      renderer.apply(config.withLayout(layout.renamed(name)));
      pick(name);
      status = Lang.get("react.client.hud.layouts.imported");
    } catch (HudConfigException exception) {
      status = Lang.get("react.client.hud.layouts.invalid");
      dirty = true;
    }
  }

  private void back() {
    ReactClient.host().open(new HudEditScreen(renderer));
  }

  private void rebuild(UiDraw draw, HudConfig config) {
    controls.clear();
    int x = panelX + Tokens.PAD;
    int y = panelY + Tokens.HEADER;
    List<HudLayout> layouts = config.layouts();
    for (HudLayout layout : layouts) {
      String name = layout.name();
      String label = name.equals(config.active()) ? name + "  *" : name;
      controls.button(x, y, LIST_W, label, null, () -> pick(name)).selected(name.equals(picked));
      y += HudControls.HEIGHT + 2;
    }
    int right = x + LIST_W + 8;
    int columnW = panelX + panelW - Tokens.PAD - right;
    int half = (columnW - 2) / 2;
    int row = panelY + Tokens.HEADER;
    controls.button(right, row, half, Lang.get("react.client.hud.layouts.use"), Glyph.CHECK, this::use)
        .enabled(!picked.equals(config.active()));
    controls.button(right + half + 2, row, half, Lang.get("react.client.hud.layouts.duplicate"), Glyph.PLUS,
        this::duplicate);
    row += HudControls.HEIGHT + 2;
    controls.button(right, row, half, Lang.get("react.client.hud.layouts.reset"), Glyph.RESET, this::reset);
    controls.button(right + half + 2, row, half, Lang.get("react.client.hud.layouts.delete"), Glyph.DELETE,
        this::delete).enabled(layouts.size() > 1);
    row += HudControls.HEIGHT + 2;
    controls.button(right, row, half, Lang.get("react.client.hud.layouts.export"), Glyph.EXPORT, this::exportPicked);
    controls.button(right + half + 2, row, half, Lang.get("react.client.hud.layouts.import"), null,
        this::importClipboard);
    row += HudControls.HEIGHT + 8;
    controls.text(right, row, columnW, Lang.get("react.client.hud.layouts.presets"), true);
    row += HudControls.HEIGHT;
    for (String preset : HudPresets.NAMES) {
      controls.button(right, row, columnW, preset, null, () -> preset(preset));
      row += HudControls.HEIGHT + 2;
    }
    controls.button(right + half + 2, panelY + panelH - Tokens.PAD - HudControls.HEIGHT, half,
        Lang.get("react.client.hud.layouts.back"), Glyph.BACK, this::back);
  }
}
