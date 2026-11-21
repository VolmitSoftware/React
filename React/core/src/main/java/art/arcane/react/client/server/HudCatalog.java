package art.arcane.react.client.server;

import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.ServerFrame;
import art.arcane.react.platform.WebMetricsSource;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The sampler dictionary {@code Hud} entries index into: catalog index {@code i} is position {@code i} of the metrics
 * frame it was built from, so a frame with the same ids in the same order is read by index without a lookup.
 */
final class HudCatalog {
  static final HudCatalog EMPTY = new HudCatalog(0, new String[0], List.of());

  private final int revision;
  private final String[] ids;
  private final Map<String, Integer> indexes;
  private final ServerFrame.Catalog frame;

  private HudCatalog(int revision, String[] ids, List<ServerFrame.CatalogEntry> entries) {
    this.revision = revision;
    this.ids = ids;
    this.indexes = new HashMap<>(Math.max(16, ids.length * 2));
    for (int index = 0; index < ids.length; index++) {
      indexes.put(ids[index], index);
    }
    this.frame = new ServerFrame.Catalog(revision, entries);
  }

  static HudCatalog of(int revision, List<WebMetricsSource.Value> values) {
    int count = Math.min(values.size(), FrameLimits.MAX_CATALOG);
    String[] ids = new String[count];
    List<ServerFrame.CatalogEntry> entries = new ArrayList<>(count);
    for (int index = 0; index < count; index++) {
      WebMetricsSource.Value value = values.get(index);
      ids[index] = value.id();
      entries.add(new ServerFrame.CatalogEntry(index, value.id(), clip(value.name(), 200), clip(value.unit(), 64), quality(value.quality())));
    }
    return new HudCatalog(revision, ids, entries);
  }

  /** True when {@code values} carries exactly this catalog's ids in its order. Allocation free. */
  boolean matches(List<WebMetricsSource.Value> values) {
    int count = Math.min(values.size(), FrameLimits.MAX_CATALOG);
    if (count != ids.length) {
      return false;
    }
    for (int index = 0; index < count; index++) {
      if (!ids[index].equals(values.get(index).id())) {
        return false;
      }
    }
    return true;
  }

  int revision() {
    return revision;
  }

  int size() {
    return ids.length;
  }

  String id(int index) {
    return ids[index];
  }

  /** The catalog index of {@code id}, or -1. */
  int index(String id) {
    Integer index = indexes.get(id);
    return index == null ? -1 : index;
  }

  ServerFrame.Catalog frame() {
    return frame;
  }

  static int quality(String quality) {
    if ("MEASURED".equals(quality)) {
      return 1;
    }
    if ("ESTIMATED".equals(quality)) {
      return 2;
    }
    return 0;
  }

  /** {@code value} cut to {@code max} characters; null reads as empty. Ids and units travel with a 256 byte bound. */
  static String clip(String value, int max) {
    if (value == null) {
      return "";
    }
    return value.length() > max ? value.substring(0, max) : value;
  }
}
