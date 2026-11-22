package art.arcane.react.client.hud;

import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads and writes {@code react-client.json}. Reading is lenient: unknown widget types are dropped, missing fields take
 * defaults and values are clamped. A file from a newer version, or one that is not JSON, is refused.
 */
public final class HudConfigCodec {
  private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

  private HudConfigCodec() {
  }

  public static String write(HudConfig config) {
    ObjectNode root = MAPPER.createObjectNode();
    root.put("version", HudConfig.VERSION);
    root.put("style", config.look().style().id());
    root.put("theme", config.look().theme().id());
    root.put("reducedMotion", config.reducedMotion());
    root.put("replaceVanilla", config.replaceVanilla());
    root.put("hudPeriodMs", config.hudPeriodMs());
    ObjectNode defaults = root.putObject("defaults");
    defaults.put("scale", config.defaultScale());
    defaults.put("opacity", config.defaultOpacity());
    root.put("active", config.active());
    ArrayNode layouts = root.putArray("layouts");
    for (HudLayout layout : config.layouts()) {
      layouts.add(layoutNode(layout));
    }
    return text(root);
  }

  /** One layout on its own, as export puts it on the clipboard. */
  public static String writeLayout(HudLayout layout) {
    ObjectNode root = layoutNode(layout);
    root.put("version", HudConfig.VERSION);
    return text(root);
  }

  public static HudConfig read(String json) throws HudConfigException {
    JsonNode root = parse(json);
    int version = checkVersion(root);
    HudConfig fallback = HudConfig.defaults();
    ClientLook look = new ClientLook(Theme.byId(root.path("theme").asText(Theme.MONO.id())),
        Style.byId(root.path("style").asText(Style.WIRE.id())));
    JsonNode defaults = root.path("defaults");
    List<HudLayout> layouts = new ArrayList<>();
    Set<String> names = new HashSet<>();
    for (JsonNode node : root.path("layouts")) {
      HudLayout layout = layout(node, version);
      if (layout != null && names.add(layout.name())) {
        layouts.add(layout);
      }
    }
    return new HudConfig(look, root.path("reducedMotion").asBoolean(false),
        root.path("replaceVanilla").asBoolean(false),
        root.path("hudPeriodMs").asInt(fallback.hudPeriodMs()),
        defaults.path("scale").asDouble(1.0), defaults.path("opacity").asDouble(1.0),
        root.path("active").asText(fallback.active()), layouts);
  }

  public static HudLayout readLayout(String json) throws HudConfigException {
    JsonNode root = parse(json);
    HudLayout layout = layout(root, checkVersion(root));
    if (layout == null) {
      throw new HudConfigException("not a layout");
    }
    return layout;
  }

  private static ObjectNode layoutNode(HudLayout layout) {
    ObjectNode node = MAPPER.createObjectNode();
    node.put("name", layout.name());
    ArrayNode widgets = node.putArray("widgets");
    for (HudWidgetSpec spec : layout.widgets()) {
      ObjectNode widget = widgets.addObject();
      HudPlacement placement = spec.placement();
      widget.put("key", spec.key());
      widget.put("type", spec.type().id());
      widget.put("source", spec.source());
      widget.put("variant", spec.variant());
      widget.put("anchor", placement.anchor().name().toLowerCase(Locale.ROOT));
      widget.put("x", placement.offsetX());
      widget.put("y", placement.offsetY());
      widget.put("width", placement.width());
      widget.put("height", placement.height());
      widget.put("scale", placement.scale());
      widget.put("opacity", placement.opacity());
      widget.put("visible", placement.visible());
    }
    return node;
  }

  /**
   * Version 1 kept the width in the widget's own units before its scale and had no height; the box is now the width
   * times the scale, and the height follows the widget until it is set.
   */
  private static HudLayout layout(JsonNode node, int version) {
    String name = node.path("name").asText("").trim();
    if (name.isEmpty() || !node.path("widgets").isArray()) {
      return null;
    }
    List<HudWidgetSpec> widgets = new ArrayList<>();
    Set<String> keys = new HashSet<>();
    for (JsonNode widget : node.path("widgets")) {
      HudWidgetType type = HudWidgetType.byId(widget.path("type").asText(""));
      String key = widget.path("key").asText("");
      if (type == null || key.isEmpty() || !keys.add(key)) {
        continue;
      }
      double scale = widget.path("scale").asDouble(1.0);
      double width = widget.path("width").asDouble(0.0);
      double height = widget.path("height").asDouble(0.0);
      if (version < 2) {
        width = width > 0.0 ? HudGeometry.units(width * HudPlacement.clamp(scale, HudPlacement.MIN_SCALE,
            HudPlacement.MAX_SCALE)) : 0.0;
        height = 0.0;
      }
      HudPlacement placement = new HudPlacement(anchor(widget.path("anchor").asText("")),
          widget.path("x").asDouble(0.0), widget.path("y").asDouble(0.0), width, height, scale,
          widget.path("opacity").asDouble(1.0), widget.path("visible").asBoolean(true));
      widgets.add(new HudWidgetSpec(key, type, widget.path("source").asText(""), widget.path("variant").asText(""),
          placement));
    }
    return new HudLayout(name, widgets);
  }

  private static HudAnchor anchor(String name) {
    try {
      return HudAnchor.valueOf(name.toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException exception) {
      return HudAnchor.TOP_LEFT;
    }
  }

  private static JsonNode parse(String json) throws HudConfigException {
    try {
      JsonNode root = MAPPER.readTree(json);
      if (root == null || !root.isObject()) {
        throw new HudConfigException("not a JSON object");
      }
      return root;
    } catch (JsonProcessingException exception) {
      throw new HudConfigException("unreadable JSON: " + exception.getOriginalMessage());
    }
  }

  private static int checkVersion(JsonNode root) throws HudConfigException {
    int version = root.path("version").asInt(0);
    if (version < 1 || version > HudConfig.VERSION) {
      throw new HudConfigException("unsupported version " + version);
    }
    return version;
  }

  private static String text(JsonNode node) {
    try {
      return MAPPER.writeValueAsString(node);
    } catch (JsonProcessingException exception) {
      throw new IllegalStateException(exception);
    }
  }
}
