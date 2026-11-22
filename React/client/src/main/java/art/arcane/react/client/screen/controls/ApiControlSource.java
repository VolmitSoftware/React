package art.arcane.react.client.screen.controls;

import art.arcane.react.api.web.dto.ConfigSectionDto;
import art.arcane.react.api.web.dto.ControlItemDto;
import art.arcane.react.client.Lang;
import art.arcane.react.client.data.ApiHandle;
import art.arcane.react.client.data.Format;
import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.protocol.RequestMethod;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A CONTROLS section over the web API: features grouped by their server category, tweaks as one group, or the global
 * config with its sections as items. Lists refresh every few seconds and right after a change is accepted.
 */
public final class ApiControlSource implements ControlSource {
  public static final long LIST_MS = 5000L;
  public static final String ALL = "all";
  public static final String MAIN = "main";
  static final String[] PRESETS = {"off", "light", "balanced", "high"};

  /** Which collection the source reads. */
  public enum Kind {
    FEATURES(ControlBodies.FEATURES),
    TWEAKS(ControlBodies.TWEAKS),
    CONFIG(ControlBodies.CONFIG);

    final String path;

    Kind(String path) {
      this.path = path;
    }
  }

  private final OperateApi api;
  private final Kind kind;
  private final Map<String, List<Field>> fields = new HashMap<>();
  private final Map<String, Object> fieldSources = new HashMap<>();
  private final List<Group> groups = new ArrayList<>();
  private final Map<String, List<Item>> items = new LinkedHashMap<>();
  private final List<Preset> presets = new ArrayList<>();
  private Object shownFrom;

  public ApiControlSource(OperateApi api, Kind kind) {
    this.api = api;
    this.kind = kind;
    if (kind == Kind.CONFIG) {
      for (String id : PRESETS) {
        presets.add(new Preset(id, Lang.get("react.client.controls.preset." + id)));
      }
    }
  }

  public Kind kind() {
    return kind;
  }

  private OperateApi.Resource<?> resource() {
    return kind == Kind.CONFIG ? api.get(kind.path, ControlBodies.Config.class, LIST_MS)
        : api.get(kind.path, ControlBodies.Controls.class, LIST_MS);
  }

  @Override
  public State state() {
    OperateApi.Resource<?> resource = resource();
    if (resource.value() != null) {
      rebuild(resource.value());
      return State.READY;
    }
    return resource.state() == ApiHandle.State.ERROR ? State.ERROR : State.LOADING;
  }

  @Override
  public String error() {
    return Request.status(resource().status());
  }

  /** The raw items, for the palette and the sweep; empty until loaded. */
  public ControlItemDto[] controls() {
    if (kind == Kind.CONFIG) {
      return new ControlItemDto[0];
    }
    OperateApi.Resource<ControlBodies.Controls> resource = api.get(kind.path, ControlBodies.Controls.class, LIST_MS);
    return resource.value() == null || resource.value().data() == null ? new ControlItemDto[0]
        : resource.value().data();
  }

  /** The raw sections, empty until loaded. */
  public ConfigSectionDto[] sections() {
    if (kind != Kind.CONFIG) {
      return new ConfigSectionDto[0];
    }
    OperateApi.Resource<ControlBodies.Config> resource = api.get(kind.path, ControlBodies.Config.class, LIST_MS);
    ControlBodies.Config config = resource.value();
    return config == null || config.data() == null || config.data().sections() == null ? new ConfigSectionDto[0]
        : config.data().sections();
  }

  private void rebuild(Object value) {
    if (value == shownFrom) {
      return;
    }
    shownFrom = value;
    groups.clear();
    items.clear();
    if (kind == Kind.CONFIG) {
      List<Item> sections = new ArrayList<>();
      for (ConfigSectionDto section : sections()) {
        sections.add(new Item(section.name, Format.title(section.name), null, ""));
        reload(section.name, section, Field.nodes(section.nodes));
      }
      items.put(MAIN, sections);
      groups.add(new Group(MAIN, Lang.get("react.client.controls.node.main"), 0, -1));
      return;
    }
    for (ControlItemDto item : controls()) {
      String group = kind == Kind.TWEAKS ? ALL : item.category == null || item.category.isBlank()
          ? Lang.get("react.client.controls.other") : item.category;
      items.computeIfAbsent(group, (String key) -> new ArrayList<>())
          .add(new Item(item.id, item.name == null ? item.id : item.name, item.enabled, item.description));
      reload(item.id, item, Field.knobs(item.knobs));
    }
    for (Map.Entry<String, List<Item>> entry : items.entrySet()) {
      int on = 0;
      for (Item item : entry.getValue()) {
        on += Boolean.TRUE.equals(item.on()) ? 1 : 0;
      }
      groups.add(new Group(entry.getKey(), kind == Kind.TWEAKS ? Lang.get("react.client.controls.node.tweaks")
          : entry.getKey(), on, entry.getValue().size()));
    }
  }

  /** Keeps the field list of {@code id} while its keys stay, following fresh values. */
  private void reload(String id, Object source, List<Field> fresh) {
    List<Field> current = fields.get(id);
    fieldSources.put(id, source);
    if (current == null || !sameKeys(current, fresh)) {
      fields.put(id, fresh);
      return;
    }
    for (int index = 0; index < fresh.size(); index++) {
      current.get(index).reload(fresh.get(index).value());
    }
  }

  private static boolean sameKeys(List<Field> a, List<Field> b) {
    if (a.size() != b.size()) {
      return false;
    }
    for (int index = 0; index < a.size(); index++) {
      if (!a.get(index).key().equals(b.get(index).key()) || a.get(index).kind() != b.get(index).kind()) {
        return false;
      }
    }
    return true;
  }

  @Override
  public List<Group> groups() {
    state();
    return groups;
  }

  @Override
  public List<Item> items(String group) {
    if (state() != State.READY) {
      return null;
    }
    List<Item> list = items.get(group);
    return list == null ? List.of() : list;
  }

  @Override
  public List<Field> fields(String group, String item) {
    if (state() != State.READY || item == null) {
      return null;
    }
    List<Field> list = fields.get(item);
    return list == null ? List.of() : list;
  }

  @Override
  public void select(String group, String item) {
  }

  @Override
  public Request toggle(String group, String item, boolean on) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("enabled", on);
    return track(api.send(RequestMethod.PUT, kind.path + "/" + encode(item), body, ControlBodies.Control.class));
  }

  @Override
  public Request set(String group, String item, Field field, String text) {
    if (!field.valid(text)) {
      return Request.REFUSED;
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put(field.key(), field.encode(text));
    if (kind == Kind.CONFIG) {
      return track(api.send(RequestMethod.PUT, kind.path, body, ControlBodies.Config.class));
    }
    return track(api.send(RequestMethod.PUT, kind.path + "/" + encode(item) + "/config", body,
        ControlBodies.Control.class));
  }

  @Override
  public List<Preset> presets() {
    return presets;
  }

  @Override
  public Request preset(String id) {
    return track(api.send(RequestMethod.POST, ControlBodies.CONFIG + "/preset/" + encode(id), null,
        ControlBodies.Config.class));
  }

  @Override
  public boolean writable() {
    return true;
  }

  /** Refetches the list once {@code sent} is answered, so the panes show the server's own values. */
  private Request track(OperateApi.Resource<?> sent) {
    Request request = Request.of(sent);
    return new Request() {
      private boolean refreshed;

      @Override
      public State state() {
        State state = request.state();
        if (state != State.PENDING && !refreshed) {
          refreshed = true;
          refresh();
        }
        return state;
      }

      @Override
      public String message() {
        return request.message();
      }
    };
  }

  public void refresh() {
    resource().invalidate();
  }

  static String encode(String id) {
    return URLEncoder.encode(id, StandardCharsets.UTF_8);
  }
}
