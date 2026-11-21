package art.arcane.react.client.maps;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** One server renderer from a {@code MapListing}; {@code gridW} by {@code gridH} is the suggested view. */
public record MapEntry(String id, String name, String category, int categoryOrder, int gridW, int gridH, int maxGridW,
    int maxGridH, boolean interactive) {
  private static final ObjectMapper JSON = new ObjectMapper();

  public MapEntry {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(category, "category");
  }

  /** The entries of a listing in server order; malformed entries are skipped, malformed JSON gives none. */
  public static List<MapEntry> parse(byte[] json) {
    JsonNode root;
    try {
      root = JSON.readTree(json);
    } catch (IOException exception) {
      return Collections.emptyList();
    }
    if (root == null || !root.isArray()) {
      return Collections.emptyList();
    }
    List<MapEntry> entries = new ArrayList<>(root.size());
    for (JsonNode node : root) {
      String id = node.path("id").asText("");
      if (id.isEmpty()) {
        continue;
      }
      int maxW = grid(node.path("maxGridW").asInt(1));
      int maxH = grid(node.path("maxGridH").asInt(1));
      entries.add(new MapEntry(id, node.path("name").asText(id), node.path("category").asText(""),
          node.path("categoryOrder").asInt(Integer.MAX_VALUE), Math.min(maxW, grid(node.path("gridW").asInt(1))),
          Math.min(maxH, grid(node.path("gridH").asInt(1))), maxW, maxH, node.path("interactive").asBoolean(false)));
    }
    return Collections.unmodifiableList(entries);
  }

  private static int grid(int tiles) {
    return Math.max(1, Math.min(MapClient.MAX_GRID, tiles));
  }
}
