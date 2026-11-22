package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.ButtonWeight;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.RowState;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.List;

/**
 * The console of spec 6.7 at 640 x 360 built from the kit: frame regions, place names, crumbs, the three-pane split,
 * rows with switches, inspector facts and a pane foot. Build it a second before painting so openings have settled.
 */
final class ConsoleMockup {
  static final int WIDTH = 640;
  static final int HEIGHT = 360;
  private static final String[] PLACES = {"HEALTH", "LOAD", "MAPS", "CONTROLS"};
  private static final String[] GROUPS = {"Diagnostics & HUD", "Redstone", "Hoppers & Storage", "Entities & Mobs",
      "World & Blocks", "Performance & Load", "Tweaks", "Actions", "Main config", "Presets"};
  private static final String[] COUNTS = {"15/15", "2/2", "5/5", "17/19", "12/12", "10/10", "12", "9", "", ""};
  private static final String[] FEATURES = {"Dynamic Activation Range", "Activation Range Governor",
      "Random Tick Governor", "Dynamic View Distance", "Chunk Load Smoother", "Tick Budget Guard"};
  private static final boolean[] ON = {true, true, true, true, false, true};
  private final int frameX = Tokens.FRAME_INSET;
  private final int frameY = Tokens.FRAME_INSET;
  private final int frameW = WIDTH - 2 * Tokens.FRAME_INSET;
  private final int frameH = HEIGHT - 2 * Tokens.FRAME_INSET;
  private final Columns columns = new Columns();
  private final Pane nav = new Pane(PaneRole.NAV, false);
  private final Pane stage = new Pane(PaneRole.STAGE, false);
  private final Inspector<String> inspector = new Inspector<>(true);
  private final Breadcrumbs crumbs = new Breadcrumbs((int index) -> {
  });
  private final Toggle[] toggles = new Toggle[FEATURES.length];
  private final Facts facts = new Facts();
  private final Segments mode = new Segments(List.of("Soft", "Hard", "Off"), (int index) -> {
  });
  private final Toggle head = new Toggle("", true, (Boolean on) -> {
  });
  private final Button apply = new Button("Apply", null, () -> {
  });
  private final Button reset = new Button("Reset", null, () -> {
  });
  private final Slip slip = new Slip();
  private final long now;

  ConsoleMockup(long nowMs) {
    now = nowMs;
    int contentY = frameY + Tokens.TOPBAR + Tokens.CONTEXT;
    int contentH = frameH - Tokens.TOPBAR - Tokens.CONTEXT - Tokens.STATUS;
    columns.bounds(frameX + Tokens.PAD, contentY + Tokens.GRID, frameW - 2 * Tokens.PAD, contentH - 2 * Tokens.GRID,
        frameW);
    Columns.Split split = Columns.Split.NAV_STAGE_INSPECTOR;
    columns.place(nav, split, 0);
    columns.place(stage, split, 1);
    columns.place(inspector, split, 2);
    nav.title("Features");
    nav.meta("61 of 63");
    stage.title("Performance & Load");
    stage.meta("10 of 10");
    inspector.title("Dynamic Activation Range");
    crumbs.crumbs(List.of("CONTROLS", "Features", "Performance & Load", "Dynamic Activation Range"));
    crumbs.bounds(frameX + Tokens.PAD, frameY + Tokens.TOPBAR, frameW / 2, Tokens.CONTEXT);
    for (int index = 0; index < FEATURES.length; index++) {
      toggles[index] = new Toggle(FEATURES[index], ON[index], (Boolean on) -> {
      });
      toggles[index].bounds(stage.bodyX(), stage.bodyY() + index * Tokens.ROW_CONTROL, stage.bodyW(),
          Tokens.ROW_CONTROL);
    }
    facts.add("Tick interval", "1000 ms");
    facts.add("Max entities per cycle", "240");
    facts.add("Minimum range", "18");
    facts.add("Maximum range", "48");
    facts.add("Current range", "48");
    facts.add("Target tick", "45 ms");
    facts.bounds(inspector.bodyX(), inspector.bodyY() + Tokens.GRID, inspector.bodyW(), 6 * Tokens.ROW_FACT);
    mode.selected(0);
    mode.bounds(inspector.bodyX() + inspector.bodyW() / 2, inspector.bodyY() + 6 * Tokens.ROW_FACT + 2 * Tokens.GRID,
        inspector.bodyW() / 2 - Tokens.GRID, Tokens.ROW);
    head.bounds(inspector.x() + inspector.w() - Toggle.TRACK_W - Tokens.GRID, inspector.y(),
        Toggle.TRACK_W + Tokens.GRID, Tokens.PANE_HEAD);
    apply.weight(ButtonWeight.PRIMARY);
    apply.bounds(inspector.x() + Tokens.GRID, inspector.footY() + 2, 56, Tokens.TARGET);
    reset.weight(ButtonWeight.QUIET);
    reset.bounds(inspector.x() + Tokens.GRID + 60, inspector.footY() + 2, 52, Tokens.TARGET);
    slip.bounds(frameX + frameW / 2, frameY + frameH - Tokens.STATUS, frameW / 2 - Tokens.PAD, Tokens.STATUS);
    slip.ok("Applied");
  }

  void paint(UiDraw draw, boolean daylight) {
    if (daylight) {
      Fixtures.daylight(draw, WIDTH, HEIGHT);
    } else {
      Fixtures.backdrop(draw, WIDTH, HEIGHT);
    }
    RenderContext context = new RenderContext().set(-1, -1, now);
    Theme theme = context.theme();
    Skin skin = context.skin();
    draw.fill(0, 0, WIDTH, HEIGHT, Tokens.SCRIM);
    skin.frame(draw, frameX, frameY, frameW, frameH, theme, FrameRole.CONSOLE, 1.0F, 0);
    topBar(draw, theme, skin);
    crumbs.render(draw, context);
    int contentY = frameY + Tokens.TOPBAR + Tokens.CONTEXT;
    int statusY = frameY + frameH - Tokens.STATUS;
    skin.divider(draw, frameX, contentY, frameX + frameW, contentY, theme);
    skin.divider(draw, frameX, statusY, frameX + frameW, statusY, theme);
    nav.render(draw, context);
    for (int index = 0; index < GROUPS.length; index++) {
      int top = nav.bodyY() + index * Tokens.ROW;
      boolean selected = index == 5;
      boolean hover = index == 3;
      boolean group = index == 6 || index == 8;
      context.skin().row(draw, nav.bodyX(), top, nav.bodyW(), Tokens.ROW, theme, hover ? 1.0F : 0.0F,
          selected ? 1.0F : 0.0F, RowState.NORMAL);
      int textY = Chrome.middle(draw, top, Tokens.ROW, UiFont.BODY);
      draw.text(GROUPS[index], nav.bodyX() + Tokens.GRID + 2, textY, selected || hover ? theme.text() : theme.sub(),
          UiFont.BODY, selected);
      if (!COUNTS[index].isEmpty()) {
        Digits.draw(draw, COUNTS[index], nav.bodyX() + nav.bodyW() - Tokens.GRID, textY,
            group ? theme.sub() : theme.text(), UiFont.BODY, skin.strongValues());
      }
    }
    stage.render(draw, context);
    for (int index = 0; index < toggles.length; index++) {
      Toggle toggle = toggles[index];
      toggle.render(draw, index == 2 ? context.set(toggle.x() + 30, toggle.y() + 8, now) : context.set(-1, -1, now));
    }
    context.set(-1, -1, now);
    inspector.render(draw, context);
    head.render(draw, context);
    facts.render(draw, context);
    draw.text("Mode", inspector.bodyX() + Tokens.GRID,
        Chrome.middle(draw, mode.y(), Tokens.ROW, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    mode.render(draw, context);
    apply.render(draw, context.set(apply.x() + 10, apply.y() + 8, now));
    reset.render(draw, context.set(-1, -1, now));
    draw.text("w7system  Fabric 26.3", frameX + Tokens.PAD, Chrome.middle(draw, statusY, Tokens.STATUS, UiFont.CAPTION),
        theme.sub(), UiFont.CAPTION);
    slip.render(draw, context);
  }

  private void topBar(UiDraw draw, Theme theme, Skin skin) {
    int textY = Chrome.middle(draw, frameY, Tokens.TOPBAR, UiFont.BODY);
    draw.text("REACT", frameX + Tokens.PAD, textY, theme.text(), UiFont.BODY, true);
    int placeX = frameX + 52;
    for (int index = 0; index < PLACES.length; index++) {
      int w = draw.textWidth(PLACES[index], UiFont.BODY, true) + 2 * Tokens.PAD;
      float selected = index == 3 ? 1.0F : 0.0F;
      float hover = index == 1 ? 1.0F : 0.0F;
      skin.place(draw, placeX, frameY, w, Tokens.TOPBAR, theme, hover, selected, false);
      draw.text(PLACES[index], placeX + Tokens.PAD, textY, skin.placeInk(theme, hover, selected, false), UiFont.BODY,
          selected > 0.5F);
      placeX += w + 2;
    }
    int chip = 10;
    int chipX = frameX + frameW - Tokens.PAD - 32 - chip;
    int chipY = frameY + (Tokens.TOPBAR - chip) / 2;
    draw.fill(chipX, chipY, chipX + chip, chipY + chip, theme.line());
    draw.text(theme.id().toUpperCase(java.util.Locale.ROOT), chipX + chip + Tokens.GRID,
        Chrome.middle(draw, frameY, Tokens.TOPBAR, UiFont.CAPTION), theme.sub(), UiFont.CAPTION);
    draw.text("ADMIN", chipX - 36, Chrome.middle(draw, frameY, Tokens.TOPBAR, UiFont.CAPTION), theme.sub(),
        UiFont.CAPTION);
    String tps = "20.0";
    int vitalsRight = chipX - 48;
    draw.text("TPS", vitalsRight - 18, Chrome.middle(draw, frameY, Tokens.TOPBAR, UiFont.CAPTION), theme.sub(),
        UiFont.CAPTION);
    Digits.draw(draw, tps, vitalsRight - 22, textY, Tokens.GOOD, UiFont.BODY, skin.strongValues());
    draw.glyph(Glyph.GOOD, vitalsRight - 22 - Digits.width(draw, tps, UiFont.BODY, skin.strongValues()) - 8, frameY + 7, 6, Tokens.GOOD);
  }
}
