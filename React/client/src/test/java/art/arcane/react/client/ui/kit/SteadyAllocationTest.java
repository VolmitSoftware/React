package art.arcane.react.client.ui.kit;

import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.FrameRole;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.Icon;
import art.arcane.react.client.ui.LookReset;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.NullDraw;
import art.arcane.react.client.ui.PaneRole;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 1000 renders of each component with steady data allocate nothing once warm. */
class SteadyAllocationTest {
  private static final int WARM = 60;
  private static final int FRAMES = 1000;
  private final long[] now = {1_000_000L};

  @BeforeEach
  void clock() {
    Motion.clock(() -> now[0]);
  }

  @AfterEach
  void restore() {
    LookReset.reset();
  }

  private static long allocated() {
    return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes();
  }

  private static FloatRing ring(int phase) {
    FloatRing ring = new FloatRing(300);
    for (int index = 0; index < 300; index++) {
      ring.push(18.0F + (float) Math.sin((index + phase) / 9.0) * 1.5F + (index == 150 ? 6.0F : 0.0F));
    }
    return ring;
  }

  private static Map<String, Component> components() {
    Map<String, Component> all = new LinkedHashMap<>();
    Sparkline sparkline = new Sparkline();
    sparkline.data(ring(0));
    sparkline.threshold(21.0F);
    all.put("sparkline", sparkline);
    AreaGraph area = new AreaGraph();
    area.series(0, ring(0), "tps");
    area.series(1, ring(40), "mspt");
    area.unit(" ms");
    all.put("area", area);
    Donut donut = new Donut();
    donut.data(new float[] {38, 21, 12, 9, 3, 2, 1, 1}, 8);
    donut.center("34.1", "ms / tick");
    all.put("donut", donut);
    Gauge gauge = new Gauge("tps");
    gauge.value(0.9F, "19.8", "", Tokens.GOOD);
    all.put("gauge", gauge);
    ShareBar share = new ShareBar();
    share.data(new float[] {38, 21, 12, 9, 3, 17}, 6);
    all.put("share", share);
    FlameRows flame = new FlameRows();
    String[] flameLabels = {"tickServer", "tickChunks", "KineticNetwork.update", "GridNode.tick"};
    flame.bars(4, new FlameRows.Bars() {
      @Override
      public int depth(int bar) {
        return bar == 0 ? 0 : bar == 3 ? 1 : bar;
      }

      @Override
      public float start(int bar) {
        return bar == 3 ? 0.6F : 0.0F;
      }

      @Override
      public float width(int bar) {
        return bar == 0 ? 1.0F : 0.5F;
      }

      @Override
      public String label(int bar) {
        return flameLabels[bar];
      }

      @Override
      public int rank(int bar) {
        return bar;
      }
    });
    all.put("flame", flame);
    HeatGrid heat = new HeatGrid();
    float[] cells = new float[16 * 12];
    for (int index = 0; index < cells.length; index++) {
      cells[index] = index % 7 == 0 ? Float.NaN : (index * 37 % 100) / 100.0F;
    }
    heat.data(16, 12, cells, 0, 1);
    all.put("heat", heat);
    String[][] text = {{"Minecraft", "13.0"}, {"Create", "7.2"}, {"Applied Energistics 2", "4.1"}};
    Icon[] icons = {Icon.owner("minecraft"), Icon.owner("create"), Icon.owner("ae2")};
    Table table = new Table(List.of(new Table.Column("Mod", 2, 0, Table.Align.LEFT),
        new Table.Column("ms", 1, 0, Table.Align.RIGHT)));
    table.rows(3, new Table.Cells() {
      @Override
      public String text(int row, int column) {
        return text[row][column];
      }

      @Override
      public Icon icon(int row, int column) {
        return column == 0 ? icons[row] : null;
      }

      @Override
      public int status(int row, int column) {
        return row == 1 && column == 1 ? Tokens.WARN : 0;
      }
    });
    table.select(1);
    all.put("table", table);
    TreeList tree = new TreeList();
    tree.rows(3, new TreeList.Rows() {
      @Override
      public int depth(int row) {
        return row;
      }

      @Override
      public String label(int row) {
        return text[row][0];
      }

      @Override
      public String value(int row) {
        return text[row][1];
      }

      @Override
      public float share(int row) {
        return 1.0F / (row + 1);
      }

      @Override
      public boolean expandable(int row) {
        return row < 2;
      }

      @Override
      public boolean expanded(int row) {
        return true;
      }
    });
    all.put("tree", tree);
    StatChip chip = new StatChip("tps", Glyph.TPS);
    chip.value("19.8", "", Tokens.GOOD);
    chip.bar(0.9F);
    all.put("chip", chip);
    all.put("tabs", new Tabs(List.of("Overview", "Costs", "Profiler"), List.of(Glyph.WORLD, Glyph.OWNER, Glyph.PROFILER)));
    Button button = new Button("Open profiler", Glyph.PROFILER, () -> {
    });
    button.primary(true);
    all.put("button", button);
    all.put("toggle", new Toggle("Replace monitor", true, (Boolean value) -> {
    }));
    all.put("slider", new Slider(0, 100, 5, 40, (double value) -> {
    }));
    all.put("stepper", new Stepper(0, 100, 1, 40, (long value) -> {
    }));
    TextField field = new TextField("search", (String value) -> {
    });
    field.focused(true);
    all.put("field", field);
    Frame frame = new Frame("REACT", FrameRole.CONSOLE);
    frame.header().value("Survival");
    all.put("frame", frame);
    Pane pane = new Pane(PaneRole.NAV, true);
    pane.title("Owners");
    pane.meta("68.4 ms/s");
    all.put("pane", pane);
    Inspector<String> inspector = new Inspector<>(true);
    inspector.title("Iris");
    all.put("inspector", inspector);
    Facts facts = new Facts();
    facts.add("Cost", "18.9 ms/s");
    facts.add("Backlog", "64", Tokens.BAD);
    all.put("facts", facts);
    FootStrip strip = new FootStrip();
    strip.add("Chunk", "12, -4");
    strip.add("Score", "9.80");
    all.put("footStrip", strip);
    Breadcrumbs crumbs = new Breadcrumbs((int index) -> {
    });
    crumbs.crumbs(List.of("LOAD", "Owner", "Minecraft"));
    all.put("crumbs", crumbs);
    Segments segments = new Segments(List.of("All", "Entities", "Blocks"), (int index) -> {
    });
    segments.focus(true, true);
    all.put("segments", segments);
    Dropdown dropdown = new Dropdown(List.of("overworld", "the_nether", "the_end"), 1, (int index) -> {
    });
    dropdown.activate();
    all.put("dropdown", dropdown);
    Metric metric = new Metric("Cost");
    metric.value("18.9", "ms/s");
    metric.status(Tokens.WARN);
    all.put("metric", metric);
    Slip slip = new Slip();
    slip.pending("Applying...");
    all.put("slip", slip);
    Toggle pending = new Toggle("Pending", true, (Boolean value) -> {
    });
    pending.state(art.arcane.react.client.ui.ControlState.PENDING);
    all.put("togglePending", pending);
    Button confirming = new Button("Apply preset", null, () -> {
    });
    confirming.confirm(true);
    confirming.activate();
    all.put("buttonConfirm", confirming);
    Sheet sheet = new Sheet();
    sheet.open("Reset the profiler", "763 samples", "Reset", art.arcane.react.client.ui.ButtonWeight.DESTRUCTIVE, () -> {
    });
    all.put("sheet", sheet);
    Popover popover = new Popover();
    Facts inside = new Facts();
    inside.add("Layout", "Operator");
    popover.content(inside);
    popover.open(10, 10, 120, 40, null);
    all.put("popover", popover);
    ScrollArea scroll = new ScrollArea();
    scroll.contentHeight(400);
    scroll.scrollTo(40);
    all.put("scroll", scroll);
    Tooltip tooltip = new Tooltip();
    tooltip.show("19.8 tps", 20, 20);
    all.put("tooltip", tooltip);
    Confirm confirm = new Confirm();
    confirm.open("Delete snapshot", "Delete", () -> {
    });
    all.put("confirm", confirm);
    return all;
  }

  /**
   * Bytes allocated over {@link #FRAMES} steady frames. A second window runs when the first saw any, so a one-off
   * allocation by the JIT re-materialising an eliminated object does not count; a per-frame allocation shows in both.
   */
  private long window(Component component, NullDraw draw, RenderContext context, int mouseX, int mouseY) {
    long before = allocated();
    long baseline = allocated() - before;
    before = allocated();
    for (int frame = 0; frame < FRAMES; frame++) {
      now[0] += 16L;
      component.render(draw, context.set(mouseX, mouseY, now[0]));
    }
    return allocated() - before - baseline;
  }

  @ParameterizedTest
  @EnumSource(Style.class)
  void steadyRendersAllocateNothing(Style style) {
    Tokens.look(new ClientLook(Theme.CYAN, style));
    now[0] += 10_000L;
    NullDraw draw = new NullDraw(640, 360, 2.0);
    RenderContext context = new RenderContext();
    Map<String, Component> all = components();
    for (Component component : all.values()) {
      component.bounds(10, 10, 220, 120);
    }
    for (Map.Entry<String, Component> entry : all.entrySet()) {
      Component component = entry.getValue();
      int mouseX = component.x() + component.w() / 2 + 7;
      int mouseY = component.y() + component.h() / 2 + 3;
      for (int frame = 0; frame < WARM; frame++) {
        now[0] += 16L;
        component.render(draw, context.set(mouseX, mouseY, now[0]));
      }
      long bytes = Long.MAX_VALUE;
      for (int window = 0; window < 2 && bytes > 0L; window++) {
        bytes = Math.min(bytes, window(component, draw, context, mouseX, mouseY));
      }
      assertEquals(0L, bytes, entry.getKey() + " allocated " + bytes + " bytes in " + FRAMES + " frames under " + style);
      component.close();
    }
  }
}
