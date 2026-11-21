package art.arcane.react.client.ui.kit;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.testing.Shots;
import art.arcane.react.client.ui.Chrome;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiMouseEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Offscreen review shots: every component and glyph per style, theme and GUI scale, and the three mockup scenes. */
class GalleryShotTest {
  static final int WIDTH = 800;
  static final int HEIGHT = 800;
  private final long[] now = {5_000_000L};
  private final List<Component> held = new ArrayList<>();

  @BeforeEach
  void clock() {
    Motion.clock(() -> now[0]);
  }

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  private void look(Style style, Theme theme) {
    now[0] += 100_000L;
    Tokens.look(new ClientLook(theme, style));
    now[0] += 10_000L;
  }

  @Test
  void galleryCoversEveryStyleThemeAndScale() throws IOException {
    Path directory = Shots.directory().resolve("gallery");
    for (Style style : Style.values()) {
      for (Theme theme : Theme.ALL) {
        for (int scale = 1; scale <= 3; scale++) {
          look(style, theme);
          Path out = directory.resolve(style.id() + "-" + theme.id() + "-x" + scale + ".png");
          Shots.png((UiDraw draw) -> gallery(draw), WIDTH, HEIGHT, scale, out);
          release();
          BufferedImage image = ImageIO.read(out.toFile());
          assertEquals(WIDTH * scale, image.getWidth());
        }
      }
    }
    assertEquals(36L, Files.list(directory).filter((Path path) -> path.toString().endsWith(".png")).count());
  }

  @Test
  void mockupScenesRenderPerStyle() throws IOException {
    Path directory = Shots.directory().resolve("mockups");
    for (Style style : Style.values()) {
      for (Theme theme : List.of(Theme.MONO, Theme.CYAN)) {
        look(style, theme);
        Path out = directory.resolve(style.id() + "-" + theme.id() + ".png");
        Shots.png((UiDraw draw) -> MockupScenes.paint(draw, style, held), 640, 360, 2.0, out);
        release();
        assertTrue(Files.size(out) > 10_000L);
      }
    }
  }

  private void release() {
    for (Component component : held) {
      component.close();
    }
    held.clear();
    assertEquals(0L, art.arcane.react.client.ui.SurfaceSlot.usedBytes());
  }

  private <C extends Component> C hold(C component) {
    held.add(component);
    return component;
  }

  private static void caption(UiDraw draw, RenderContext context, String text, int x, int y) {
    draw.text(text, x, y, Chrome.fade(context.theme().sub(), 0.8F), UiFont.CAPTION);
  }

  private void gallery(UiDraw draw) {
    Fixtures.backdrop(draw, WIDTH, HEIGHT);
    RenderContext context = new RenderContext();
    long time = now[0];
    RenderContext idle = context.set(-1, -1, time);
    columnA(draw, context, time);
    columnB(draw, context, time);
    columnC(draw, context, time);
    glyphs(draw, idle.set(-1, -1, time));
  }

  private void columnA(UiDraw draw, RenderContext context, long time) {
    caption(draw, context.set(-1, -1, time), "frame console / chip hover", 12, 4);
    Frame console = new Frame("REACT", FrameRole.CONSOLE);
    console.bounds(12, 14, 236, 70);
    console.header().value("Survival");
    console.render(draw, context.set(12 + 236 - 12, 20, time));
    console.beginContent(draw);
    draw.text("19.8", console.contentX(), console.contentY() + 4, Tokens.GOOD, UiFont.HERO);
    draw.text("TPS", console.contentX() + 42, console.contentY() + 14, context.theme().sub(), UiFont.BODY);
    console.endContent(draw, context);

    caption(draw, context, "panel opening", 12, 88);
    caption(draw, context, "hud pulse", 134, 88);
    Frame opening = new Frame("PANEL", FrameRole.PANEL);
    opening.bounds(12, 98, 114, 52);
    opening.open(time - 45L);
    opening.render(draw, context.set(-1, -1, time));
    opening.beginContent(draw);
    draw.text("6.1 GB", opening.contentX(), opening.contentY() + 4, context.theme().text(), UiFont.TITLE, true);
    opening.endContent(draw, context);
    Frame hud = new Frame("HUD", FrameRole.HUD);
    hud.header().chip(false);
    hud.bounds(134, 98, 114, 52);
    hud.pulse(time - 200L);
    hud.render(draw, context);

    caption(draw, context, "table: selected, hover, status, icons", 12, 156);
    Table table = Fixtures.costTable(false);
    table.bounds(12, 166, 236, 90);
    table.select(1);
    table.render(draw, context.set(60, 166 + Tokens.ROW * 4 + 4, time));

    caption(draw, context, "tree focused", 12, 262);
    TreeList tree = Fixtures.hotTree();
    tree.bounds(12, 272, 236, 74);
    tree.select(2);
    tree.focus(true, true);
    tree.render(draw, context.set(-1, -1, time));

    caption(draw, context, "scroll area, scrolled, bar hover", 12, 352);
    ScrollArea area = new ScrollArea();
    area.bounds(12, 362, 236, 56);
    area.contentHeight(Tokens.ROW * 12);
    area.scrollTo(Tokens.ROW * 3);
    area.begin(draw);
    for (int row = 0; row < 12; row++) {
      draw.text(Fixtures.OWNERS[row % Fixtures.OWNERS.length], 2, row * Tokens.ROW + 3, context.theme().text(), UiFont.BODY);
      draw.hairlineH(0, area.contentWidth(), row * Tokens.ROW + Tokens.ROW - 1, context.theme().faint());
    }
    area.end(draw);
    area.render(draw, context.set(12 + 235, 380, time));

    caption(draw, context.set(-1, -1, time), "tooltip", 12, 424);
    Tooltip tooltip = new Tooltip();
    tooltip.show("19.8 tps", 4, 426);
    tooltip.render(draw, context);
  }

  private void columnB(UiDraw draw, RenderContext context, long time) {
    int left = 264;
    caption(draw, context.set(-1, -1, time), "tabs: hover on Profiler", left, 4);
    List<String> names = List.of("Overview", "Costs", "Profiler", "Snapshots", "Maps");
    List<Glyph> glyphs = List.of(Glyph.WORLD, Glyph.OWNER, Glyph.PROFILER, Glyph.SNAPSHOT, Glyph.MAP);
    Tabs tabs = new Tabs(names, glyphs);
    tabs.bounds(left, 14, 244, 18);
    tabs.select(1);
    tabs.render(draw, context.set(left + 120, 20, time));
    caption(draw, context.set(-1, -1, time), "focused / narrow: glyphs only", left, 36);
    Tabs focused = new Tabs(names, glyphs);
    focused.bounds(left, 46, 150, 18);
    focused.select(3);
    focused.focus(true, true);
    focused.render(draw, context);
    Tabs plain = new Tabs(List.of("Live", "Range"), List.of());
    plain.bounds(left + 160, 46, 84, 18);
    plain.render(draw, context);

    String[] states = {"idle", "hover", "pressed", "focused", "disabled"};
    for (int row = 0; row < 2; row++) {
      for (int column = 0; column < 5; column++) {
        int bx = left + column * 49;
        int by = 84 + row * 22;
        if (row == 0) {
          caption(draw, context.set(-1, -1, time), states[column], bx, 74);
        }
        Button button = new Button(row == 0 ? "Open" : "Snapshot", row == 0 ? Glyph.PROFILER : null, () -> {
        });
        button.primary(row == 0);
        button.bounds(bx, by, 45, 16);
        int mx = -1;
        int my = -1;
        if (column == 1 || column == 2) {
          mx = bx + 10;
          my = by + 8;
        }
        if (column == 2) {
          button.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, mx, my, 0, 0));
        }
        if (column == 3) {
          button.focus(true, true);
        }
        if (column == 4) {
          button.enabled(false);
        }
        button.render(draw, context.set(mx, my, time));
      }
    }

    caption(draw, context.set(-1, -1, time), "toggles: off, on, hover, focused, disabled", left, 130);
    for (int index = 0; index < 5; index++) {
      Toggle toggle = new Toggle(index == 0 ? "Replace monitor" : index == 1 ? "Reduced motion" : index == 2 ? "Hover"
          : index == 3 ? "Focused" : "Disabled", index != 0 && index != 2, (Boolean value) -> {
          });
      int tx = left + (index % 2) * 124;
      int ty = 140 + (index / 2) * 14;
      toggle.bounds(tx, ty, 118, 12);
      if (index == 3) {
        toggle.focus(true, true);
      }
      if (index == 4) {
        toggle.enabled(false);
      }
      toggle.render(draw, context.set(index == 2 ? tx + 5 : -1, index == 2 ? ty + 5 : -1, time));
    }

    caption(draw, context.set(-1, -1, time), "sliders: idle, hover, focused, disabled", left, 184);
    for (int index = 0; index < 4; index++) {
      Slider slider = new Slider(0, 100, 5, 20 + index * 20, (double value) -> {
      });
      int sx = left + (index % 2) * 124;
      int sy = 194 + (index / 2) * 14;
      slider.bounds(sx, sy, 116, 10);
      if (index == 2) {
        slider.focus(true, true);
      }
      if (index == 3) {
        slider.enabled(false);
      }
      slider.render(draw, context.set(index == 1 ? sx + 30 : -1, index == 1 ? sy + 5 : -1, time));
    }

    caption(draw, context.set(-1, -1, time), "steppers: at minimum, focused + hover, disabled", left, 224);
    for (int index = 0; index < 3; index++) {
      Stepper stepper = new Stepper(0, 50, 5, index == 0 ? 0 : 25, (long value) -> {
      });
      int sx = left + index * 82;
      stepper.bounds(sx, 234, 76, 14);
      if (index == 1) {
        stepper.focus(true, true);
      }
      if (index == 2) {
        stepper.enabled(false);
      }
      stepper.render(draw, context.set(index == 1 ? sx + 70 : -1, index == 1 ? 240 : -1, time));
    }

    caption(draw, context.set(-1, -1, time), "text: placeholder, value, focused + selection, disabled", left, 254);
    for (int index = 0; index < 4; index++) {
      TextField field = new TextField(index == 0 ? "" : "KineticNetwork", (String value) -> {
      });
      field.placeholder("Filter");
      int fx = left + (index % 2) * 124;
      int fy = 264 + (index / 2) * 18;
      field.bounds(fx, fy, 118, 14);
      if (index == 2) {
        field.focused(true);
        field.caret(0, false);
        field.caret(7, true);
      }
      if (index == 3) {
        field.enabled(false);
      }
      field.render(draw, context.set(-1, -1, time));
    }

    caption(draw, context.set(-1, -1, time), "confirm, focus on Cancel", left, 302);
    Confirm confirm = new Confirm();
    confirm.bounds(left, 312, 244, 106);
    confirm.open("Delete snapshot react-profile-0412?", "Delete", () -> {
    });
    now[0] = time + 1_000L;
    confirm.render(draw, context.set(-1, -1, now[0]));
    now[0] = time;
  }

  private void columnC(UiDraw draw, RenderContext context, long time) {
    int left = 524;
    caption(draw, context.set(-1, -1, time), "stat chips: plain, good, warn, bad, missing, bar", left, 4);
    String[][] chips = {{"Chunks", "2,814", ""}, {"TPS", "19.8", ""}, {"Entities", "1,206", ""}, {"MSPT", "72", "ms"},
        {"Players", Tokens.MISSING, ""}, {"Memory", "6.1", "/ 12 GB"}};
    Glyph[] chipGlyphs = {Glyph.CHUNK, Glyph.TPS, Glyph.ENTITY, Glyph.MSPT, Glyph.PLAYER, Glyph.MEMORY};
    int[] statuses = {0, Tokens.GOOD, Tokens.WARN, Tokens.BAD, 0, 0};
    for (int index = 0; index < 6; index++) {
      StatChip chip = new StatChip(chips[index][0], chipGlyphs[index]);
      chip.value(chips[index][1], chips[index][2], statuses[index]);
      if (index == 5) {
        chip.bar(0.51F);
      }
      chip.bounds(left + (index % 3) * 88, 14 + (index / 3) * 42, 84, 38);
      now[0] = time + 1_000L;
      chip.render(draw, context.set(-1, -1, now[0]));
    }
    now[0] = time;

    caption(draw, context.set(-1, -1, time), "sparkline with limit / rank 2", left, 100);
    Sparkline spark = hold(new Sparkline());
    spark.data(Fixtures.wave(120, 38, 4, 0, 70, 30));
    spark.threshold(50);
    spark.bounds(left, 110, 128, 26);
    spark.render(draw, context.set(-1, -1, time));
    Sparkline second = hold(new Sparkline());
    second.data(Fixtures.wave(120, 10, 3, 30, -1, 0));
    second.rank(2);
    second.bounds(left + 136, 110, 128, 26);
    second.render(draw, context);

    caption(draw, context, "area graph, two series, hover", left, 140);
    AreaGraph graph = hold(new AreaGraph());
    FloatRing tps = Fixtures.wave(200, 18.5F, 1.0F, 0, 120, -4);
    graph.series(0, tps, "tps");
    graph.series(1, Fixtures.wave(200, 12, 2, 50, -1, 0), "load");
    graph.range(0, 20);
    graph.bounds(left, 150, 264, 60);
    graph.render(draw, context.set(left + 180, 175, time));

    caption(draw, context.set(-1, -1, time), "donut hover, gauge good, gauge bad", left, 214);
    Donut donut = hold(new Donut());
    donut.data(new float[] {38, 21, 12, 9, 3, 2, 1, 1}, 8);
    donut.center("34.1", "ms / tick");
    donut.bounds(left, 224, 84, 84);
    donut.render(draw, context.set(left + 42 + 30, 224 + 42 - 12, time));
    donut.render(draw, context.set(left + 42 + 30, 224 + 42 - 12, time));
    Gauge good = hold(new Gauge("TPS"));
    good.value(0.99F, "19.8", "", Tokens.GOOD);
    good.bounds(left + 90, 224, 84, 84);
    now[0] = time + 1_000L;
    good.render(draw, context.set(-1, -1, now[0]));
    Gauge bad = hold(new Gauge("MSPT"));
    bad.value(0.72F, "72", "ms", Tokens.BAD);
    bad.bounds(left + 180, 224, 84, 84);
    now[0] = time + 2_000L;
    bad.render(draw, context.set(-1, -1, now[0]));
    now[0] = time;

    caption(draw, context.set(-1, -1, time), "share bar", left, 312);
    ShareBar share = new ShareBar();
    share.data(Fixtures.SHARES, Fixtures.SHARES.length);
    share.bounds(left, 322, 264, 5);
    share.render(draw, context);

    caption(draw, context, "flame rows, hover", left, 332);
    FlameRows flame = new FlameRows();
    flame.bars(6, new FlameRows.Bars() {
      private final int[] depth = {0, 1, 1, 2, 2, 3};
      private final float[] start = {0, 0, 0.62F, 0, 0.36F, 0.36F};
      private final float[] width = {1, 0.6F, 0.3F, 0.33F, 0.22F, 0.14F};
      private final int[] rank = {0, 0, 2, 0, 1, 1};

      @Override
      public int depth(int bar) {
        return depth[bar];
      }

      @Override
      public float start(int bar) {
        return start[bar];
      }

      @Override
      public float width(int bar) {
        return width[bar];
      }

      @Override
      public String label(int bar) {
        return Fixtures.METHODS[Math.min(bar, Fixtures.METHODS.length - 1)];
      }

      @Override
      public int rank(int bar) {
        return rank[bar];
      }
    });
    flame.bounds(left, 342, 264, 48);
    flame.select(4);
    flame.render(draw, context.set(left + 200, 342 + 18, time));

    caption(draw, context.set(-1, -1, time), "heat grid: selected, hover, empty cells", left, 394);
    HeatGrid heat = hold(new HeatGrid());
    float[] cells = new float[32 * 7];
    for (int index = 0; index < cells.length; index++) {
      int column = index % 32;
      int row = index / 32;
      double distance = Math.hypot(column - 20, (row - 3) * 2.5);
      cells[index] = (column + row) % 11 == 0 ? Float.NaN : (float) Math.max(0, 1 - distance / 18);
    }
    heat.data(32, 7, cells, 0, 1);
    heat.bounds(left, 404, 264, 58);
    heat.key(new art.arcane.react.client.ui.UiKeyEvent(art.arcane.react.client.ui.UiKeyEvent.Action.PRESS,
        art.arcane.react.client.ui.UiKeys.RIGHT, 0, 0));
    heat.render(draw, context.set(left + 165, 430, time));
  }

  private static int status(Glyph glyph, RenderContext context) {
    switch (glyph) {
      case GOOD:
        return Tokens.GOOD;
      case WARN:
        return Tokens.WARN;
      case BAD:
        return Tokens.BAD;
      default:
        return context.theme().line();
    }
  }

  private void glyphs(UiDraw draw, RenderContext context) {
    int top = 470;
    Glyph[] all = Glyph.values();
    for (int size : new int[] {8, 12, 16, 24, 32}) {
      caption(draw, context, "glyphs " + size, 12, top);
      top += 10;
      int perRow = (WIDTH - 24) / (size + 6);
      for (int index = 0; index < all.length; index++) {
        int gx = 12 + (index % perRow) * (size + 6);
        int gy = top + (index / perRow) * (size + 6);
        draw.glyph(all[index], gx, gy, size, status(all[index], context));
      }
      top += ((all.length + perRow - 1) / perRow) * (size + 6) + 4;
    }
  }
}
