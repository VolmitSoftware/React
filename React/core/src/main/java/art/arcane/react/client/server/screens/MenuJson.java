package art.arcane.react.client.server.screens;

import art.arcane.react.platform.SettingsAction;
import art.arcane.react.platform.SettingsClick;
import art.arcane.react.platform.SettingsScreen;
import art.arcane.react.platform.SettingsTile;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The {@code MENU} screen JSON: {@code {"title","rows","columns","background","data":{"view",...},"tiles":[{"slot",
 * "key","icon","fallback","name","lore","enchanted","dye","data":{...},"actions":{"LEFT":"open",...},
 * "ops":{"open":"LEFT",...}}]}}. {@code ops} names each action by what it does: a custom action by its kind, any other
 * by its action kind, a second one of the same kind by kind and click; names the tile data gives under {@code ops} win.
 * Text keeps its section-sign colour codes.
 */
final class MenuJson {
  private static final ObjectMapper JSON = JsonMapper.builder().build();

  private MenuJson() {
  }

  static byte[] encode(SettingsScreen screen) {
    Map<String, Object> root = new LinkedHashMap<>();
    root.put("title", screen.title() == null ? "" : screen.title());
    root.put("rows", screen.rows());
    root.put("columns", screen.columns());
    root.put("background", screen.background() == null ? "" : screen.background());
    root.put("data", screen.data());
    List<Map<String, Object>> tiles = new ArrayList<>();
    for (SettingsTile tile : screen.tiles()) {
      Map<String, Object> entry = new LinkedHashMap<>();
      entry.put("slot", tile.slot(screen.columns()));
      entry.put("key", tile.key() == null ? "" : tile.key());
      entry.put("icon", tile.icon() == null ? "" : tile.icon());
      entry.put("fallback", tile.fallbackIcon() == null ? "" : tile.fallbackIcon());
      entry.put("name", tile.name() == null ? "" : tile.name());
      entry.put("lore", tile.lore());
      entry.put("enchanted", tile.enchanted());
      entry.put("dye", tile.dyeColor());
      Map<String, Object> data = new LinkedHashMap<>(tile.data());
      Object named = data.remove("ops");
      entry.put("data", data);
      Map<String, String> actions = new LinkedHashMap<>();
      Map<String, String> ops = new LinkedHashMap<>();
      if (named instanceof Map<?, ?> given) {
        for (Map.Entry<?, ?> op : given.entrySet()) {
          ops.put(String.valueOf(op.getKey()), String.valueOf(op.getValue()));
        }
      }
      for (SettingsClick click : SettingsClick.values()) {
        SettingsAction action = tile.actionFor(click);
        if (action != null) {
          actions.put(click.name(), kind(action));
          if (!ops.containsValue(click.name())) {
            String op = action instanceof SettingsAction.Custom custom ? custom.kind() : kind(action);
            ops.putIfAbsent(ops.containsKey(op) ? op + "-" + click.name().toLowerCase(Locale.ROOT) : op, click.name());
          }
        }
      }
      entry.put("actions", actions);
      entry.put("ops", ops);
      tiles.add(entry);
    }
    root.put("tiles", tiles);
    try {
      return JSON.writeValueAsBytes(root);
    } catch (JsonProcessingException exception) {
      return "{\"title\":\"\",\"rows\":1,\"columns\":9,\"tiles\":[]}".getBytes(StandardCharsets.UTF_8);
    }
  }

  /** Whether {@code screen} was built for a native client only. */
  static boolean rich(SettingsScreen screen) {
    return screen != null && Boolean.TRUE.equals(screen.data().get("rich"));
  }

  static String kind(SettingsAction action) {
    if (action instanceof SettingsAction.Open) {
      return "open";
    }
    if (action instanceof SettingsAction.Apply) {
      return "apply";
    }
    if (action instanceof SettingsAction.Preset) {
      return "preset";
    }
    if (action instanceof SettingsAction.Input) {
      return "input";
    }
    if (action instanceof SettingsAction.ServerLanguage) {
      return "language";
    }
    if (action instanceof SettingsAction.NullSection) {
      return "none";
    }
    return "custom";
  }
}
