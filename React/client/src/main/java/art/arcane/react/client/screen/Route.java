package art.arcane.react.client.screen;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A console address: {@code place/segment/segment?key=value&key=value}. The first segment names the place. Routes are
 * immutable and compare by value; {@link #format()} round-trips through {@link #parse}.
 */
public final class Route {
  public static final Route EMPTY = new Route(List.of(), Map.of());

  private final List<String> segments;
  private final Map<String, String> params;

  private Route(List<String> segments, Map<String, String> params) {
    this.segments = segments;
    this.params = params;
  }

  public static Route of(String... segments) {
    List<String> list = new ArrayList<>();
    for (String segment : segments) {
      if (segment != null && !segment.isEmpty()) {
        list.add(segment);
      }
    }
    return new Route(Collections.unmodifiableList(list), Map.of());
  }

  /** Parses {@code text}; blank text gives {@link #EMPTY}. Empty segments are dropped. */
  public static Route parse(String text) {
    if (text == null || text.isBlank()) {
      return EMPTY;
    }
    String trimmed = text.trim();
    int query = trimmed.indexOf('?');
    String path = query < 0 ? trimmed : trimmed.substring(0, query);
    List<String> list = new ArrayList<>();
    for (String segment : path.split("/")) {
      if (!segment.isEmpty()) {
        list.add(decode(segment));
      }
    }
    Map<String, String> map = new LinkedHashMap<>();
    if (query >= 0) {
      for (String pair : trimmed.substring(query + 1).split("&")) {
        if (pair.isEmpty()) {
          continue;
        }
        int equals = pair.indexOf('=');
        String key = decode(equals < 0 ? pair : pair.substring(0, equals));
        map.put(key, equals < 0 ? "" : decode(pair.substring(equals + 1)));
      }
    }
    return new Route(Collections.unmodifiableList(list), Collections.unmodifiableMap(map));
  }

  public String format() {
    StringBuilder out = new StringBuilder();
    for (int index = 0; index < segments.size(); index++) {
      if (index > 0) {
        out.append('/');
      }
      out.append(encode(segments.get(index)));
    }
    char separator = '?';
    for (Map.Entry<String, String> entry : params.entrySet()) {
      out.append(separator).append(encode(entry.getKey())).append('=').append(encode(entry.getValue()));
      separator = '&';
    }
    return out.toString();
  }

  /** The place id, or the empty string for {@link #EMPTY}. */
  public String place() {
    return segments.isEmpty() ? "" : segments.get(0);
  }

  public List<String> segments() {
    return segments;
  }

  /** Segment {@code index}, or null past the end. */
  public String segment(int index) {
    return index >= 0 && index < segments.size() ? segments.get(index) : null;
  }

  public int depth() {
    return segments.size();
  }

  public Map<String, String> params() {
    return params;
  }

  /** The value of {@code key}, or null. */
  public String param(String key) {
    return params.get(key);
  }

  public boolean isEmpty() {
    return segments.isEmpty();
  }

  /** This route one segment deeper; the parameters stay. */
  public Route child(String segment) {
    List<String> list = new ArrayList<>(segments);
    list.add(segment);
    return new Route(Collections.unmodifiableList(list), params);
  }

  /** This route one segment up, without parameters; a place route's parent is itself. */
  public Route parent() {
    if (segments.size() <= 1) {
      return params.isEmpty() ? this : new Route(segments, Map.of());
    }
    return new Route(Collections.unmodifiableList(new ArrayList<>(segments.subList(0, segments.size() - 1))),
        Map.of());
  }

  /** This route with {@code key} set to {@code value}, or removed when {@code value} is null. */
  public Route with(String key, String value) {
    Map<String, String> map = new LinkedHashMap<>(params);
    if (value == null) {
      map.remove(key);
    } else {
      map.put(key, value);
    }
    return new Route(segments, Collections.unmodifiableMap(map));
  }

  /** The first {@code count} segments, without parameters. */
  public Route prefix(int count) {
    int end = Math.max(0, Math.min(count, segments.size()));
    return new Route(Collections.unmodifiableList(new ArrayList<>(segments.subList(0, end))), Map.of());
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof Route route && route.segments.equals(segments) && route.params.equals(params);
  }

  @Override
  public int hashCode() {
    return segments.hashCode() * 31 + params.hashCode();
  }

  @Override
  public String toString() {
    return format();
  }

  private static String encode(String text) {
    return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
  }

  private static String decode(String text) {
    return URLDecoder.decode(text, StandardCharsets.UTF_8);
  }
}
