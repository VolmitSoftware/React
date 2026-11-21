package art.arcane.react.client.screen.observe;

import art.arcane.react.api.web.dto.MetricHistoryDescriptorDto;
import art.arcane.react.api.web.dto.MetricRangeDto;
import art.arcane.react.api.web.dto.MetricRangeSeriesDto;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.screen.Loading;
import art.arcane.react.client.ui.Glyph;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.UiFont;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.kit.AreaGraph;
import art.arcane.react.client.ui.kit.ScrollArea;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Time metrics from the catalog: pick up to six, see them over the last hour, six hours or day with live values. */
public final class TimingsTab extends ObserveTab {
  static final List<String> DEFAULTS = List.of("tick-time", "tick-ms-p95", "tick-ms-p99");
  static final String[] RANGES = {"1h", "6h", "24h"};
  static final long[] RANGE_AGE_MS = {30_000L, 60_000L, 120_000L};
  static final String TIME_UNIT = "ms";

  private final String metricsLabel = caption("react.client.observe.timings.metrics");
  private final ApiHandle<MetricHistoryDescriptorDto[]> catalog;
  private final AreaGraph graph = held(new AreaGraph());
  private final ScrollArea picker = held(new ScrollArea());
  private final Choice range = new Choice((int index) -> requestRange());
  private final List<MetricHistoryDescriptorDto> metrics = new ArrayList<>();
  private final List<String> names = new ArrayList<>();
  private final List<String> selected = new ArrayList<>();
  private final Map<String, String> nameById = new HashMap<>();
  private ApiHandle<MetricRangeDto> data;
  private long catalogRevision = -1L;
  private long dataRevision = -1L;
  private boolean chosen;
  private int pickerW;
  private int graphX;
  private int graphW;
  private int legendY;

  public TimingsTab() {
    this(Sources.live());
  }

  public TimingsTab(Sources sources) {
    super(sources, "timings", Glyph.MSPT);
    catalog = sources.api().get("/api/v1/metrics/catalog", MetricHistoryDescriptorDto[].class, 30_000L);
    graph.unit(label("react.client.observe.unit.ms"));
    graph.range(0.0F, Float.NaN);
    range.options(List.of(label("react.client.observe.timings.range.1h"),
        label("react.client.observe.timings.range.6h"), label("react.client.observe.timings.range.24h")));
  }

  /** The chosen metric ids, in series order. */
  public List<String> selectedIds() {
    return selected;
  }

  @Override
  protected Set<String> samplers() {
    return new LinkedHashSet<>(selected);
  }

  @Override
  protected void layout() {
    pickerW = columnW(4);
    graphX = columnX(4);
    graphW = x + w - graphX;
    picker.bounds(x, y + ROW, pickerW, Math.max(0, h - ROW));
    range.bounds(graphX, y, graphW);
    int legendRows = AreaGraph.MAX_SERIES / 2;
    legendY = y + h - legendRows * ROW;
    graph.bounds(graphX, y + Choice.HEIGHT + Tokens.GUTTER, graphW,
        Math.max(0, legendY - Tokens.GRID - (y + Choice.HEIGHT + Tokens.GUTTER)));
  }

  @Override
  public void render(UiDraw draw, RenderContext context) {
    Theme theme = context.theme();
    refresh();
    caption(draw, metricsLabel, x, y + 2, theme);
    if (Loading.gate(draw, catalog, x, y + ROW, pickerW, h - ROW, theme, context.nowMs())) {
      renderPicker(draw, context, theme);
    }
    range.render(draw, context);
    if (data != null && Loading.gate(draw, data, graph.x(), graph.y(), graph.w(), graph.h(), theme,
        context.nowMs())) {
      graph.render(draw, context);
    }
    renderLegend(draw, theme);
  }

  private void renderPicker(UiDraw draw, RenderContext context, Theme theme) {
    picker.contentHeight(metrics.size() * ROW);
    picker.begin(draw);
    int first = Math.max(0, picker.offset() / ROW);
    int last = Math.min(metrics.size(), first + picker.h() / ROW + 2);
    int hovered = inside(context.mouseX(), context.mouseY(), picker.x(), picker.y(), picker.w(), picker.h())
        ? (context.mouseY() - picker.y() + picker.offset()) / ROW : -1;
    for (int index = first; index < last; index++) {
      int rowY = index * ROW;
      int rank = selected.indexOf(metrics.get(index).id());
      if (index == hovered) {
        draw.fill(0, rowY, pickerW, rowY + ROW, theme.faint());
      }
      int swatch = rank >= 0 ? Tokens.series(theme, rank) : theme.dim();
      draw.fill(2, rowY + 5, 6, rowY + 9, swatch);
      draw.text(names.get(index), 10, rowY + (ROW - draw.lineHeight(UiFont.CAPTION)) / 2,
          rank >= 0 ? theme.text() : theme.sub(), UiFont.CAPTION, rank >= 0);
    }
    picker.end(draw);
    picker.render(draw, context);
  }

  private void renderLegend(UiDraw draw, Theme theme) {
    int columnW = graphW / 2;
    for (int rank = 0; rank < selected.size(); rank++) {
      int legendX = graphX + (rank % 2) * columnW;
      int rowY = legendY + (rank / 2) * ROW;
      String id = selected.get(rank);
      draw.fill(legendX, rowY + 5, legendX + 8, rowY + 9, Tokens.series(theme, rank));
      draw.text(nameOf(id), legendX + 12, rowY + 3, theme.text(), UiFont.CAPTION);
      HudFeed.Sample sample = feed().value(id);
      valueRight(draw, sample.display, sample.suffix, legendX + columnW - Tokens.GUTTER, rowY + 3, 0, theme,
          UiFont.CAPTION);
    }
  }

  @Override
  public boolean mouse(UiMouseEvent event) {
    if (range.mouse(event)) {
      return true;
    }
    if (picker.mouse(event)) {
      return true;
    }
    if (event.action() == UiMouseEvent.Action.PRESS && event.button() == UiKeys.MOUSE_LEFT
        && picker.contains(event.x(), event.y())) {
      int index = (int) ((event.y() - picker.y() + picker.offset()) / ROW);
      if (index >= 0 && index < metrics.size()) {
        toggle(metrics.get(index).id());
      }
      return true;
    }
    return false;
  }

  @Override
  public boolean scroll(double mouseX, double mouseY, double amount) {
    if (!picker.contains(mouseX, mouseY)) {
      return false;
    }
    if (!picker.scroll(mouseX, mouseY, amount)) {
      picker.scrollTo(picker.offset() - (int) Math.round(amount * ROW * 2));
    }
    return true;
  }

  /** Adds or removes a metric; at most {@link AreaGraph#MAX_SERIES}, and never the last one. */
  void toggle(String id) {
    chosen = true;
    if (selected.remove(id)) {
      if (selected.isEmpty()) {
        selected.add(id);
        return;
      }
    } else if (selected.size() < AreaGraph.MAX_SERIES) {
      selected.add(id);
    } else {
      return;
    }
    feed().subscribe(owner(), samplers());
    requestRange();
  }

  private void refresh() {
    if (catalog.revision() != catalogRevision) {
      catalogRevision = catalog.revision();
      rebuildCatalog(catalog.value());
    }
    if (data != null && data.revision() != dataRevision) {
      dataRevision = data.revision();
      rebuildSeries(data.value());
    }
  }

  private void rebuildCatalog(MetricHistoryDescriptorDto[] list) {
    metrics.clear();
    names.clear();
    nameById.clear();
    if (list == null) {
      return;
    }
    MetricHistoryDescriptorDto[] sorted = list.clone();
    Arrays.sort(sorted, Comparator.comparing((MetricHistoryDescriptorDto metric) -> metric.name() == null ? metric.id()
        : metric.name(), String.CASE_INSENSITIVE_ORDER));
    for (MetricHistoryDescriptorDto metric : sorted) {
      if (metric.available() && isTime(metric)) {
        metrics.add(metric);
        names.add(metric.name() == null ? metric.id() : metric.name());
        nameById.put(metric.id(), names.get(names.size() - 1));
      }
    }
    if (!chosen) {
      selected.clear();
      for (String id : DEFAULTS) {
        if (contains(id)) {
          selected.add(id);
        }
      }
      if (selected.isEmpty() && !metrics.isEmpty()) {
        selected.add(metrics.get(0).id());
      }
      feed().subscribe(owner(), samplers());
      requestRange();
    }
  }

  /** A per-tick or per-call time in ms; rates such as ms/s are not timings. */
  static boolean isTime(MetricHistoryDescriptorDto metric) {
    String suffix = metric.suffix() == null ? "" : metric.suffix();
    return TIME_UNIT.equals(metric.unit()) || suffix.equals(TIME_UNIT) || suffix.startsWith(TIME_UNIT + " ");
  }

  private String nameOf(String id) {
    String name = nameById.get(id);
    return name == null ? id : name;
  }

  private boolean contains(String id) {
    for (MetricHistoryDescriptorDto metric : metrics) {
      if (metric.id().equals(id)) {
        return true;
      }
    }
    return false;
  }

  private void requestRange() {
    if (selected.isEmpty()) {
      data = null;
      return;
    }
    int index = range.selected();
    data = sources.api().get("/api/v1/metrics/range?range=" + RANGES[index] + "&ids=" + String.join(",", selected),
        MetricRangeDto.class, RANGE_AGE_MS[index]);
    dataRevision = -1L;
  }

  private void rebuildSeries(MetricRangeDto dto) {
    graph.clear();
    if (dto == null || dto.series() == null) {
      return;
    }
    for (int rank = 0; rank < selected.size(); rank++) {
      MetricRangeSeriesDto series = find(dto, selected.get(rank));
      Double[] values = series == null || series.values() == null ? new Double[0] : series.values();
      int count = 0;
      for (Double value : values) {
        if (value != null && !value.isNaN()) {
          count++;
        }
      }
      FloatRing ring = new FloatRing(Math.max(1, count));
      for (Double value : values) {
        if (value != null && !value.isNaN()) {
          ring.push(value.floatValue());
        }
      }
      graph.series(rank, ring, nameOf(selected.get(rank)));
    }
  }

  private static MetricRangeSeriesDto find(MetricRangeDto dto, String id) {
    for (MetricRangeSeriesDto series : dto.series()) {
      if (id.equals(series.id())) {
        return series;
      }
    }
    return null;
  }
}
