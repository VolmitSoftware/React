package art.arcane.react.client.screen.load;

import art.arcane.react.api.web.dto.MetricRangeDto;
import art.arcane.react.api.web.dto.MetricRangeSeriesDto;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.FloatRing;
import art.arcane.react.client.ui.RenderContext;
import art.arcane.react.client.ui.UiDraw;
import art.arcane.react.client.ui.kit.AreaGraph;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * One sampler's history over the shared window: the live stream's ring for five minutes, {@code /metrics/range} for
 * an hour. Rebuilds its series only when the sampler, the window or the answer changes.
 */
final class LoadChart {
  static final long RANGE_AGE_MS = 30_000L;
  private static final FloatRing EMPTY = new FloatRing(1);
  private final LoadSources sources;
  private final AreaGraph graph = new AreaGraph();
  private String samplerId;
  private LoadWindow window;
  private ApiHandle<MetricRangeDto> range;
  private long rangeRevision = -1L;

  LoadChart(LoadSources sources) {
    this.sources = sources;
  }

  /** Shows {@code id} (null for none) over {@code next}; a no-op when neither changed. */
  void show(String id, LoadWindow next, String unit) {
    if (equal(id, samplerId) && next == window) {
      return;
    }
    samplerId = id;
    window = next;
    rangeRevision = -1L;
    graph.clear();
    graph.unit(unit == null ? "" : unit);
    if (id == null) {
      range = null;
      graph.series(0, EMPTY, "");
      return;
    }
    if (next == LoadWindow.MINUTES_5) {
      range = null;
      graph.series(0, sources.feed().history(id), id);
    } else {
      range = sources.api().get(rangePath(next, id), MetricRangeDto.class, RANGE_AGE_MS);
      graph.series(0, EMPTY, id);
    }
  }

  static String rangePath(LoadWindow window, String id) {
    return "/api/v1/metrics/range?range=" + window.id() + "&ids=" + URLEncoder.encode(id, StandardCharsets.UTF_8);
  }

  void bounds(int x, int y, int w, int h) {
    graph.bounds(x, y, w, h);
  }

  void render(UiDraw draw, RenderContext context) {
    if (range != null && range.revision() != rangeRevision) {
      rangeRevision = range.revision();
      graph.series(0, ring(range.value(), samplerId), samplerId);
    } else if (range != null) {
      range.state();
    }
    graph.render(draw, context);
  }

  void close() {
    graph.close();
  }

  /** The series' values without gaps, oldest first; an empty ring when the answer has none. */
  static FloatRing ring(MetricRangeDto dto, String id) {
    if (dto == null || dto.series() == null) {
      return EMPTY;
    }
    for (MetricRangeSeriesDto series : dto.series()) {
      if (id.equals(series.id()) && series.values() != null) {
        int count = 0;
        for (Double value : series.values()) {
          if (value != null && !value.isNaN()) {
            count++;
          }
        }
        if (count == 0) {
          return EMPTY;
        }
        FloatRing ring = new FloatRing(count);
        for (Double value : series.values()) {
          if (value != null && !value.isNaN()) {
            ring.push(value.floatValue());
          }
        }
        return ring;
      }
    }
    return EMPTY;
  }

  private static boolean equal(String a, String b) {
    return a == null ? b == null : a.equals(b);
  }
}
