package art.arcane.react.client.ui.kit;

import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Skin;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;

import java.util.List;

/** The three reference mockups rebuilt from kit components at 640 x 360 GUI units (1280 x 720 at scale 2). */
final class MockupScenes {
  private static final List<String> TABS = List.of("Overview", "Costs", "Profiler", "Snapshots", "Maps");
  private static final List<Glyph> TAB_GLYPHS = List.of(Glyph.WORLD, Glyph.OWNER, Glyph.PROFILER, Glyph.SNAPSHOT, Glyph.MAP);

  private MockupScenes() {
  }

  static void paint(UiDraw draw, Style style, List<Component> held) {
    Fixtures.backdrop(draw, 640, 360);
    draw.fill(319, 176, 320, 184, 0xB3FFFFFF);
    draw.fill(316, 179, 324, 180, 0xB3FFFFFF);
    RenderContext context = new RenderContext().set(-1, -1, Motion.now());
    switch (style) {
      case STRIP:
        strip(draw, context, held);
        break;
      case SLAB:
        slab(draw, context, held);
        break;
      default:
        wire(draw, context, held);
        break;
    }
  }

  private static void alert(UiDraw draw, RenderContext context, int x, int y, int w, boolean tile) {
    Theme theme = context.theme();
    if (tile) {
      context.skin().tile(draw, x, y, w, 30, theme, Tokens.BAD);
      draw.text("MSPT 72 ms", x + 7, y + 5, Tokens.BAD, UiFont.TITLE, true);
      draw.text("Create · KineticNetwork.update", x + 7, y + 19, theme.sub(), UiFont.CAPTION);
      return;
    }
    w = 80 + draw.textWidth("Create \u00B7 KineticNetwork.update", UiFont.BODY);
    draw.fill(x, y, x + w, y + 16, 0x80000000);
    Chrome.outline(draw, x, y, w, 16, Tokens.BAD);
    draw.fill(x + 6, y + 7, x + 9, y + 10, Tokens.BAD);
    draw.text("MSPT 72 ms", x + 13, Chrome.middle(draw, y, 16, UiFont.BODY), Tokens.BAD, UiFont.BODY, true);
    draw.text("Create · KineticNetwork.update", x + 72, Chrome.middle(draw, y, 16, UiFont.BODY), theme.sub(), UiFont.BODY);
  }

  private static void wire(UiDraw draw, RenderContext context, List<Component> held) {
    Theme theme = context.theme();
    Frame hud = new Frame("REACT", FrameRole.HUD);
    hud.header().chip(false);
    hud.header().value("Survival");
    hud.bounds(14, 14, 150, 142);
    hud.render(draw, context);
    StatChip tps = new StatChip("TPS", Glyph.TPS);
    tps.value("19.8", "", Tokens.GOOD);
    tps.bounds(hud.contentX(), hud.contentY(), hud.contentW(), 36);
    tps.render(draw, context);
    Sparkline mspt = new Sparkline();
    held.add(mspt);
    mspt.data(Fixtures.wave(60, 38, 3, 0, 36, 30));
    mspt.threshold(50);
    mspt.bounds(hud.contentX(), hud.contentY() + 40, hud.contentW(), 26);
    mspt.render(draw, context);
    String[][] stats = {{"MSPT", "41.2", "ms"}, {"Memory", "6.1", "/ 12 GB"}, {"Chunks", "2,814", ""}, {"Entities", "1,206", ""}};
    int[] status = {Tokens.GOOD, 0, 0, Tokens.WARN};
    for (int index = 0; index < 4; index++) {
      StatChip chip = new StatChip(stats[index][0], null);
      chip.value(stats[index][1], stats[index][2], status[index]);
      chip.bounds(hud.contentX() + (index % 2) * 70, hud.contentY() + 72 + (index / 2) * 26, 66, 24);
      chip.render(draw, context);
    }
    alert(draw, context, 234, 14, 160, false);
    console(draw, context, 402, 14, 224, 332, false, held);
  }

  private static void strip(UiDraw draw, RenderContext context, List<Component> held) {
    Theme theme = context.theme();
    Skin skin = context.skin();
    int x = 10;
    int y = 10;
    int h = 30;
    skin.frame(draw, x, y, 452, h, theme, FrameRole.HUD);
    skin.header(draw, x, y, 0, h, theme, "REACT");
    int cursor = x + draw.textWidth("REACT", UiFont.CAPTION, true) + 12;
    String[][] stats = {{"TPS", "19.8", ""}, {"MSPT", "41.2", ""}, {"Mem", "6.1", "/ 12 GB"}, {"Chunks", "2,814", ""},
        {"Entities", "1,206", ""}};
    int[] status = {Tokens.GOOD, Tokens.GOOD, 0, 0, Tokens.WARN};
    int[] widths = {44, 92, 66, 54, 58};
    for (int index = 0; index < stats.length; index++) {
      StatChip chip = new StatChip(stats[index][0], null);
      chip.value(stats[index][1], stats[index][2], status[index]);
      if (index == 2) {
        chip.bar(0.51F);
      }
      chip.bounds(cursor, y + 1, widths[index], h - 1);
      chip.render(draw, context);
      if (index == 1) {
        Sparkline spark = new Sparkline();
        held.add(spark);
        spark.data(Fixtures.wave(40, 38, 3, 0, 24, 30));
        spark.threshold(50);
        spark.bounds(cursor + 38, y + 6, 48, 18);
        spark.render(draw, context);
      }
      cursor += widths[index];
    }
    draw.fill(cursor, y + 1, x + 452, y + h, Tokens.alpha(Tokens.BAD, Tokens.STATUS_TINT));
    draw.fill(cursor + 6, y + 13, cursor + 9, y + 16, Tokens.BAD);
    draw.text("Spike 72 ms", cursor + 13, Chrome.middle(draw, y, h, UiFont.BODY), Tokens.BAD, UiFont.BODY, true);
    draw.text("Create", cursor + 68, Chrome.middle(draw, y, h, UiFont.BODY), theme.sub(), UiFont.BODY);
    console(draw, context, 356, 48, 274, 302, true, held);
  }

  private static void slab(UiDraw draw, RenderContext context, List<Component> held) {
    Theme theme = context.theme();
    Skin skin = context.skin();
    skin.frame(draw, 12, 12, 170, 96, theme, FrameRole.HUD);
    String[][] stats = {{"TPS", "19.8", ""}, {"MSPT", "41.2", "ms"}, {"Memory", "6.1", "/ 12 GB"}, {"Entities", "1,206", ""}};
    int[] status = {Tokens.GOOD, 0, 0, Tokens.WARN};
    float[] bars = {0.99F, 0.82F, 0.51F, 0.8F};
    for (int index = 0; index < 4; index++) {
      StatChip chip = new StatChip(stats[index][0], null);
      chip.value(stats[index][1], stats[index][2], status[index]);
      chip.bar(bars[index]);
      chip.bounds(16 + (index % 2) * 83, 16 + (index / 2) * 45, 80, 42);
      chip.render(draw, context);
    }
    alert(draw, context, 235, 14, 150, true);
    console(draw, context, 397, 12, 231, 336, false, held);
  }

  private static void console(UiDraw draw, RenderContext context, int x, int y, int w, int h, boolean strip,
      List<Component> held) {
    Theme theme = context.theme();
    Style style = context.style();
    Frame frame = new Frame(style == Style.SLAB ? "Mod costs" : "REACT", FrameRole.CONSOLE);
    frame.header().value(style == Style.SLAB ? "last 60 s" : "");
    frame.bounds(x, y, w, h);
    frame.render(draw, context);
    int left = frame.contentX();
    int width = frame.contentW();
    int top = frame.contentY();
    Tabs tabs = new Tabs(TABS, TAB_GLYPHS);
    tabs.bounds(style == Style.STRIP ? x : left, top, style == Style.STRIP ? w : width, 20);
    tabs.select(1);
    tabs.render(draw, context);
    top += 28;
    if (style == Style.SLAB) {
      Donut donut = new Donut();
      held.add(donut);
      donut.data(Fixtures.SHARES, Fixtures.SHARES.length);
      donut.center("34.1", "ms / tick");
      donut.bounds(left + 20, top, width - 40, 74);
      donut.render(draw, context);
      top += 80;
      int lx = left;
      int ly = top;
      for (int index = 0; index < Fixtures.OWNERS.length; index++) {
        String name = index == 2 ? "AE2" : Fixtures.OWNERS[index];
        int itemW = 12 + draw.textWidth(name, UiFont.BODY, true) + 4 + draw.textWidth(Fixtures.OWNER_PCT[index], UiFont.BODY);
        if (lx + itemW > left + width) {
          lx = left;
          ly += 12;
        }
        Chrome.roundFill(draw, lx, ly + 2, 5, 5, 2, Tokens.series(theme, index));
        draw.text(name, lx + 8, ly, theme.text(), UiFont.BODY, true);
        int pctX = lx + 8 + draw.textWidth(name, UiFont.BODY, true) + 3;
        draw.text(Fixtures.OWNER_PCT[index], pctX, ly, index == 1 ? Tokens.WARN : theme.sub(), UiFont.BODY);
        lx += itemW + 10;
      }
      top = ly + 18;
      for (int index = 1; index <= 3; index++) {
        context.skin().tile(draw, left, top, width, 26, theme, 0);
        draw.text(Fixtures.METHODS[index], left + 6, top + 4, theme.text(), UiFont.BODY, true);
        draw.text(Fixtures.METHOD_OWNERS[index], left + 6, top + 15, theme.sub(), UiFont.CAPTION);
        String pct = Fixtures.METHOD_PCT[index];
        draw.text(pct, left + width - 6 - draw.textWidth(pct, UiFont.HERO), top + 4, index == 2 ? Tokens.WARN : theme.text(),
            UiFont.HERO);
        top += 30;
      }
    } else {
      draw.text("34.1", left, top, theme.text(), UiFont.HERO);
      draw.text("ms / tick", left + draw.textWidth("34.1", UiFont.HERO) + 4, top + 8, theme.sub(), UiFont.BODY);
      draw.text("last 60 s", left + width - draw.textWidth("last 60 s", UiFont.CAPTION), top + 10, theme.sub(), UiFont.CAPTION);
      top += 24;
      if (!strip) {
        ShareBar share = new ShareBar();
        share.data(Fixtures.SHARES, Fixtures.SHARES.length);
        share.bounds(left, top, width, 5);
        share.render(draw, context);
        top += 10;
      }
      Table costs = Fixtures.costTable(strip);
      costs.bounds(left, top, width, Tokens.ROW * 7);
      costs.render(draw, context);
      top += Tokens.ROW * 7 + 6;
      draw.text(strip ? "Hot methods" : "Hot path", left, top, theme.text(), UiFont.BODY, true);
      top += 12;
      if (strip) {
        Table hot = Fixtures.hotTable();
        hot.bounds(left, top, width, Tokens.ROW * 5);
        hot.render(draw, context);
      } else {
        TreeList tree = Fixtures.hotTree();
        tree.bounds(left, top, width, Tokens.ROW * 5);
        tree.render(draw, context);
      }
    }
    int buttonY = y + h - Tokens.PAD - 20;
    Button open = new Button("Open profiler", Glyph.PROFILER, () -> {
    });
    open.primary(true);
    Button snapshot = new Button("Snapshot", Glyph.CAMERA, () -> {
    });
    int half = (width - 4) / 2;
    if (strip) {
      open.bounds(left + width - 80, buttonY, 80, 20);
      snapshot.bounds(left + width - 80 - 4 - 64, buttonY, 64, 20);
    } else {
      open.bounds(left, buttonY, half, 20);
      snapshot.bounds(left + half + 4, buttonY, half, 20);
    }
    open.render(draw, context);
    snapshot.render(draw, context);
  }
}
