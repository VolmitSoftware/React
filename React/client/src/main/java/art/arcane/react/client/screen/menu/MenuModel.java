package art.arcane.react.client.screen.menu;

import art.arcane.react.client.protocol.ScreenClickKind;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A server menu from a {@code MENU} screen frame. */
final class MenuModel {
  private static final ObjectMapper JSON = new ObjectMapper();
  static final int MAX_ROWS = 6;

  record Tile(int slot, String key, String icon, LegacyText name, List<LegacyText> lore, boolean enchanted, int dye,
      Map<ScreenClickKind, String> actions) {
    boolean clickable() {
      return !actions.isEmpty();
    }
  }

  final int screenId;
  final LegacyText title;
  final int rows;
  final int columns;
  final List<Tile> tiles;
  private final Tile[] bySlot;

  private MenuModel(int screenId, LegacyText title, int rows, int columns, List<Tile> tiles) {
    this.screenId = screenId;
    this.title = title;
    this.rows = rows;
    this.columns = columns;
    this.tiles = tiles;
    this.bySlot = new Tile[rows * columns];
    for (Tile tile : tiles) {
      bySlot[tile.slot()] = tile;
    }
  }

  /** The tile at {@code slot}, or null. */
  Tile at(int slot) {
    return slot < 0 || slot >= bySlot.length ? null : bySlot[slot];
  }

  /** The menu in {@code json}; malformed JSON gives an empty one-row menu. */
  static MenuModel parse(int screenId, byte[] json) {
    JsonNode root;
    try {
      root = JSON.readTree(json);
    } catch (IOException exception) {
      root = null;
    }
    if (root == null || !root.isObject()) {
      return new MenuModel(screenId, LegacyText.EMPTY, 1, 9, Collections.emptyList());
    }
    int columns = root.path("columns").asInt(9) == 3 ? 3 : 9;
    int rows = columns == 3 ? 3 : Math.max(1, Math.min(MAX_ROWS, root.path("rows").asInt(1)));
    List<Tile> tiles = new ArrayList<>();
    boolean[] taken = new boolean[rows * columns];
    for (JsonNode node : root.path("tiles")) {
      int slot = node.path("slot").asInt(-1);
      if (slot < 0 || slot >= taken.length || taken[slot]) {
        continue;
      }
      taken[slot] = true;
      List<LegacyText> lore = new ArrayList<>();
      for (JsonNode line : node.path("lore")) {
        lore.add(LegacyText.parse(line.asText(""), LegacyText.Role.SUB));
      }
      Map<ScreenClickKind, String> actions = new EnumMap<>(ScreenClickKind.class);
      JsonNode actionNode = node.path("actions");
      for (ScreenClickKind kind : ScreenClickKind.values()) {
        JsonNode action = actionNode.path(kind.name());
        if (action.isTextual()) {
          actions.put(kind, action.asText().toLowerCase(Locale.ROOT));
        }
      }
      JsonNode dye = node.path("dye");
      tiles.add(new Tile(slot, node.path("key").asText(""), node.path("icon").asText(""),
          LegacyText.parse(node.path("name").asText(""), LegacyText.Role.TEXT), Collections.unmodifiableList(lore),
          node.path("enchanted").asBoolean(false), dye.isNumber() ? 0xFF000000 | (dye.asInt() & 0xFFFFFF) : 0,
          Collections.unmodifiableMap(actions)));
    }
    tiles.sort((Tile a, Tile b) -> Integer.compare(a.slot(), b.slot()));
    return new MenuModel(screenId, LegacyText.parse(root.path("title").asText(""), LegacyText.Role.TEXT), rows, columns,
        Collections.unmodifiableList(tiles));
  }
}
