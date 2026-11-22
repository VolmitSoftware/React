package art.arcane.react.client.screen.observe;

import art.arcane.react.api.web.dto.EnvironmentDto;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.screen.Loading;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.kit.AreaGraph;
import art.arcane.react.client.ui.kit.Gauge;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Heap use against its maximum, heap and GC time over the stream window, and the collector's numbers. */
public final class MemoryTab extends ObserveTab {
  static final String USED = "memory-used";
  static final String MAX = "jvm-heap-max";
  static final String UTILIZATION = "jvm-heap-utilization";
  static final String GC_TIME = "gc-time-percent";
  /** Detail rows: sampler id and label key. */
  static final List<String[]> DETAILS = List.of(
      new String[] {"jvm-heap-committed", "committed"},
      new String[] {"memory-used-after-gc", "after_gc"},
      new String[] {"memory-garbage", "growth"},
      new String[] {"memory-pressure", "allocation"},
      new String[] {"jvm-nonheap-used", "non_heap"},
      new String[] {"process-resident-memory", "resident"},
      new String[] {"jvm-gc-collections-rate", "collections"},
      new String[] {"gc-pause-p95", "pause_p95"},
      new String[] {"gc-pause-max", "pause_max"});

  private final String heapLabel = caption("react.client.observe.memory.heap");
  private final String gcLabel = caption("react.client.observe.memory.gc");
  private final String collectorLabel = caption("react.client.observe.memory.collector");
  private final String hostLabel = caption("react.client.observe.memory.host");
  private final String[] detailLabels = new String[DETAILS.size()];
  private final Gauge gauge = held(new Gauge(heapLabel));
  private final AreaGraph heapGraph = held(new AreaGraph());
  private final AreaGraph gcGraph = held(new AreaGraph());
  private final ApiHandle<EnvironmentDto> environment;
  private long environmentRevision = -1L;
  private String hostText = Tokens.MISSING;
  private String maxDisplay;
  private String usedSuffix;
  private String gaugeSuffix = "";
  private int leftW;
  private int rightX;
  private int rightW;
  private int detailsY;

  public MemoryTab() {
    this(Sources.live());
  }

  public MemoryTab(Sources sources) {
    super(sources, "memory", Glyph.MEMORY);
    environment = sources.api().get("/api/v1/environment", EnvironmentDto.class, 10_000L);
    for (int index = 0; index < DETAILS.size(); index++) {
      detailLabels[index] = label("react.client.observe.memory." + DETAILS.get(index)[1]);
    }
    heapGraph.range(0.0F, 100.0F);
    heapGraph.unit(label("react.client.observe.unit.percent"));
    gcGraph.range(0.0F, Float.NaN);
    gcGraph.unit(label("react.client.observe.unit.percent"));
  }

  @Override
  protected Set<String> samplers() {
    Set<String> ids = new LinkedHashSet<>(List.of(USED, MAX, UTILIZATION, GC_TIME));
    for (String[] detail : DETAILS) {
      ids.add(detail[0]);
    }
    return ids;
  }

  @Override
  public void opened() {
    super.opened();
    heapGraph.series(0, feed().history(UTILIZATION), heapLabel);
    gcGraph.series(0, feed().history(GC_TIME), gcLabel);
  }

  @Override
  protected void layout() {
    leftW = columnW(4);
    rightX = columnX(4);
    rightW = x + w - rightX;
    int gaugeH = Math.min(leftW, Math.max(0, h - ROW * 3 - Tokens.GUTTER));
    gauge.bounds(x, y, leftW, gaugeH);
    detailsY = y + gaugeH + Tokens.GUTTER;
    int graphsH = Math.max(0, h - ROW * 4 - Tokens.GUTTER);
    int half = (graphsH - Tokens.GUTTER) / 2;
    heapGraph.bounds(rightX, y + ROW, rightW, half - ROW);
    gcGraph.bounds(rightX, y + half + Tokens.GUTTER + ROW, rightW, graphsH - half - Tokens.GUTTER - ROW);
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    refresh();
    HudFeed.Sample used = feed().value(USED);
    HudFeed.Sample max = feed().value(MAX);
    HudFeed.Sample utilization = feed().value(UTILIZATION);
    if (max.display != maxDisplay || used.suffix != usedSuffix) {
      maxDisplay = max.display;
      usedSuffix = used.suffix;
      gaugeSuffix = max.available ? used.suffix + " / " + max.display + " " + max.suffix : used.suffix;
    }
    if (used.available) {
      float fill = utilization.available ? utilization.value / 100.0F : 0.0F;
      gauge.value(fill, used.display, gaugeSuffix, 0);
    } else {
      gauge.value(0.0F, Tokens.MISSING, "", 0);
    }
    gauge.render(draw, context);
    renderHost(draw, context, theme);
    caption(draw, heapLabel, rightX, y + 2, theme);
    valueRight(draw, utilization.display, utilization.suffix, rightX + rightW, y + 2, 0, theme, UiFont.CAPTION);
    heapGraph.render(draw, context);
    int gcTop = gcGraph.y() - ROW;
    caption(draw, gcLabel, rightX, gcTop + 2, theme);
    HudFeed.Sample gc = feed().value(GC_TIME);
    valueRight(draw, gc.display, gc.suffix, rightX + rightW, gcTop + 2, 0, theme, UiFont.CAPTION);
    gcGraph.render(draw, context);
    renderDetails(draw, context, theme);
  }

  private void renderHost(UiDraw draw, RenderContext context, Theme theme) {
    int top = detailsY;
    caption(draw, hostLabel, x, top + 2, theme);
    if (Loading.gate(draw, environment, x, top + ROW, leftW, ROW, theme, context.nowMs())) {
      draw.text(hostText, x, top + ROW + 2, theme.text(), UiFont.BODY);
    }
  }

  private void renderDetails(UiDraw draw, RenderContext context, Theme theme) {
    int top = gcGraph.y() + gcGraph.h() + Tokens.GUTTER;
    section(draw, collectorLabel, rightX, top, rightW, context.skin(), theme);
    int columns = 3;
    int cellW = rightW / columns;
    int rows = (DETAILS.size() + columns - 1) / columns;
    for (int index = 0; index < DETAILS.size(); index++) {
      int cellX = rightX + (index / rows) * cellW;
      int cellY = top + ROW + (index % rows) * ROW;
      if (cellY + ROW > y + h + 1) {
        continue;
      }
      HudFeed.Sample sample = feed().value(DETAILS.get(index)[0]);
      draw.text(detailLabels[index], cellX, cellY + 3, theme.sub(), UiFont.CAPTION);
      int room = cellW - Tokens.GUTTER - draw.textWidth(detailLabels[index], UiFont.CAPTION) - Tokens.GRID;
      boolean unitFits = draw.textWidth(sample.display, UiFont.CAPTION, true) + 2
          + draw.textWidth(sample.suffix, UiFont.CAPTION) <= room;
      valueRight(draw, sample.display, unitFits ? sample.suffix : "", cellX + cellW - Tokens.GUTTER, cellY + 3, 0,
          theme, UiFont.CAPTION);
    }
  }

  private void refresh() {
    if (environment.revision() == environmentRevision) {
      return;
    }
    environmentRevision = environment.revision();
    EnvironmentDto dto = environment.value();
    if (dto == null || dto.memory == null || dto.memory.physicalTotal <= 0L) {
      hostText = Tokens.MISSING;
      return;
    }
    hostText = Format.bytes(dto.memory.physicalUsed) + " / " + Format.bytes(dto.memory.physicalTotal);
  }
}
