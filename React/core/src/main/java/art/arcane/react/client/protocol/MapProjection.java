package art.arcane.react.client.protocol;

import java.util.List;

public sealed interface MapProjection {
  int MAX_LABEL_BYTES = 512;
  int MAX_POINTS = 512;
  int MAX_BARS = 32;

  String title();

  static String label(String text) {
    if (text == null) {
      return "";
    }
    int count = text.codePointCount(0, text.length());
    return count <= MAX_LABEL_BYTES / 4 ? text : text.substring(0, text.offsetByCodePoints(0, MAX_LABEL_BYTES / 4));
  }

  record Trend(String title, String value, String low, String high, List<Float> samples) implements MapProjection {
    public Trend {
      title = label(title);
      value = label(value);
      low = label(low);
      high = label(high);
      samples = List.copyOf(samples);
      if (samples.size() > MAX_POINTS) {
        throw new IllegalArgumentException("Too many map chart samples");
      }
    }
  }

  record Bars(String title, String status, List<Bar> rows) implements MapProjection {
    public Bars {
      title = label(title);
      status = label(status);
      rows = List.copyOf(rows);
      if (rows.size() > MAX_BARS) {
        throw new IllegalArgumentException("Too many map chart rows");
      }
    }
  }

  record Bar(String label, String value, float fraction) {
    public Bar {
      label = MapProjection.label(label);
      value = MapProjection.label(value);
      if (!Float.isFinite(fraction) || fraction < 0 || fraction > 1) {
        throw new IllegalArgumentException("Map bar fraction must be between zero and one");
      }
    }
  }
}
