package art.arcane.react.client.screen.controls;

import art.arcane.react.client.protocol.ScreenClickKind;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * A server menu from a {@code MENU} screen frame: the view it asks for, its data, and its tiles. Each tile names its
 * actions by what they do ({@code ops}); a tile is acted on by op name, never by click kind.
 */
public final class MenuModel {
  private static final ObjectMapper JSON = new ObjectMapper();
  public static final int MAX_TILES = 1024;

  public record Tile(int index, int slot, String key, String icon, String name, int dye, JsonNode data,
      Map<String, ScreenClickKind> ops) {
    public boolean has(String op) {
      return ops.containsKey(op);
    }

    public String role() {
      return data.path("role").asText("");
    }

    public String text(String field) {
      return data.path(field).asText("");
    }

    /** The tile's label: its data label, else its plain name. */
    public String label() {
      String label = data.path("label").asText("");
      return label.isEmpty() ? name : label;
    }
  }

  public final int screenId;
  public final String title;
  public final String view;
  public final JsonNode data;
  public final List<Tile> tiles;

  private MenuModel(int screenId, String title, String view, JsonNode data, List<Tile> tiles) {
    this.screenId = screenId;
    this.title = title;
    this.view = view;
    this.data = data;
    this.tiles = tiles;
  }

  /** Tiles whose role is {@code role}, in slot order. */
  public List<Tile> role(String role) {
    List<Tile> out = new ArrayList<>();
    for (Tile tile : tiles) {
      if (tile.role().equals(role)) {
        out.add(tile);
      }
    }
    return out;
  }

  /** The first tile with {@code role}, or null. */
  public Tile first(String role) {
    for (Tile tile : tiles) {
      if (tile.role().equals(role)) {
        return tile;
      }
    }
    return null;
  }

  /** The tile with key {@code key}, or null. */
  public Tile key(String key) {
    for (Tile tile : tiles) {
      if (tile.key().equals(key)) {
        return tile;
      }
    }
    return null;
  }

  public String text(String field) {
    return data.path(field).asText("");
  }

  /** The menu in {@code json}; malformed JSON gives an empty menu. */
  public static MenuModel parse(int screenId, byte[] json) {
    JsonNode root;
    try {
      root = JSON.readTree(json);
    } catch (IOException exception) {
      root = null;
    }
    if (root == null || !root.isObject()) {
      return new MenuModel(screenId, "", "", MissingNode.getInstance(), Collections.emptyList());
    }
    List<Tile> tiles = new ArrayList<>();
    Set<Integer> taken = new HashSet<>();
    for (JsonNode node : root.path("tiles")) {
      int slot = node.path("slot").asInt(-1);
      if (slot < 0 || !taken.add(slot) || tiles.size() >= MAX_TILES) {
        continue;
      }
      Map<String, ScreenClickKind> ops = new LinkedHashMap<>();
      node.path("ops").fields().forEachRemaining((Map.Entry<String, JsonNode> op) -> {
        ScreenClickKind kind = kind(op.getValue().asText(""));
        if (kind != null) {
          ops.put(op.getKey(), kind);
        }
      });
      JsonNode dye = node.path("dye");
      tiles.add(new Tile(0, slot, node.path("key").asText(""), node.path("icon").asText(""),
          plain(node.path("name").asText("")),
          dye.isNumber() ? 0xFF000000 | (dye.asInt() & 0xFFFFFF) : 0, node.path("data"),
          Collections.unmodifiableMap(ops)));
    }
    tiles.sort((Tile a, Tile b) -> Integer.compare(a.slot(), b.slot()));
    List<Tile> indexed = new ArrayList<>(tiles.size());
    for (int index = 0; index < tiles.size(); index++) {
      Tile tile = tiles.get(index);
      indexed.add(new Tile(index, tile.slot(), tile.key(), tile.icon(), tile.name(), tile.dye(), tile.data(), tile.ops()));
    }
    JsonNode data = root.path("data");
    return new MenuModel(screenId, plain(root.path("title").asText("")),
        data.path("view").asText(""), data, Collections.unmodifiableList(indexed));
  }

  /** {@code raw} without its section-sign colour and format codes. */
  public static String plain(String raw) {
    StringBuilder out = new StringBuilder(raw.length());
    for (int index = 0; index < raw.length(); index++) {
      char next = raw.charAt(index);
      if (next == '\u00A7' && index + 1 < raw.length()) {
        index++;
      } else {
        out.append(next);
      }
    }
    return out.toString().strip();
  }

  private static ScreenClickKind kind(String name) {
    try {
      return ScreenClickKind.valueOf(name.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException unknown) {
      return null;
    }
  }
}
