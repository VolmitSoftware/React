package art.arcane.react.client.screen.controls;

import art.arcane.react.client.Lang;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CONTROLS over the server's settings menu, for players allowed to configure React without the API role. The menu's
 * categories and its configuration links are the groups, the screen a group opens gives the items (an index of
 * entries, or the sections of a field screen), and the screen an item opens gives the fields. Every change is the tile
 * act the menu expects, sent at the level it belongs to.
 */
public final class MenuControlSource implements ControlSource {
  /** The item of a field screen that holds its plain fields, beside its sections. */
  public static final String PLAIN = "";

  private final MenuSession session;
  private final Map<String, List<Field>> fields = new HashMap<>();
  private final List<Group> groups = new ArrayList<>();
  private final List<Group> links = new ArrayList<>();
  private final List<Preset> presets = new ArrayList<>();
  private List<Item> items = new ArrayList<>();
  private MenuModel itemsFrom;
  private long builtAt = -1L;
  private String wantGroup;
  private String wantItem;

  public MenuControlSource(MenuSession session) {
    this.session = session;
  }

  @Override
  public State state() {
    if (session.kind() != MenuSession.Kind.SETTINGS || session.level(0) == null) {
      return session.open() ? State.LOADING : State.CLOSED;
    }
    return session.open() ? State.READY : State.CLOSED;
  }

  @Override
  public String error() {
    return Lang.get("react.client.controls.menu.closed");
  }

  private void build() {
    if (builtAt == session.revision()) {
      return;
    }
    builtAt = session.revision();
    groups.clear();
    links.clear();
    presets.clear();
    MenuModel root = session.level(0);
    if (root == null || !root.view.equals("settings.root")) {
      return;
    }
    for (MenuModel.Tile tile : root.role("category")) {
      groups.add(new Group(tile.key(), tile.label(), tile.data().path("on").asInt(0),
          tile.data().path("total").asInt(0)));
    }
    for (MenuModel.Tile tile : root.role("link")) {
      links.add(new Group(tile.key(), tile.label(), 0, -1));
    }
    for (MenuModel.Tile tile : root.role("preset")) {
      presets.add(new Preset(tile.key(), tile.label()));
    }
  }

  @Override
  public List<Group> groups() {
    build();
    return groups;
  }

  /** The configuration links of the menu root: main and advanced. */
  public List<Group> links() {
    build();
    return links;
  }

  /** The screen {@code group} opened, or null while the server is elsewhere. */
  private MenuModel groupScreen(String group) {
    return group != null && group.equals(session.keyOf(1)) ? session.level(1) : null;
  }

  @Override
  public List<Item> items(String group) {
    MenuModel screen = groupScreen(group);
    if (screen == null) {
      return null;
    }
    if (screen == itemsFrom) {
      return items;
    }
    itemsFrom = screen;
    items = new ArrayList<>();
    if (screen.view.equals("settings.index")) {
      for (MenuModel.Tile tile : screen.role("entry")) {
        items.add(new Item(tile.key(), tile.label(), tile.has("toggle") ? tile.data().path("on").asBoolean(false)
            : null, ""));
      }
      return items;
    }
    boolean plain = false;
    for (MenuModel.Tile tile : screen.role("field")) {
      if (tile.text("kind").equals("section")) {
        items.add(new Item(tile.key(), tile.label(), null, ""));
      } else {
        plain = true;
      }
    }
    if (plain) {
      items.add(0, new Item(PLAIN, screen.text("label"), null, ""));
    }
    return items;
  }

  /** The level whose screen holds the fields of {@code item}, -1 when it is not on hand. */
  private int fieldLevel(String group, String item) {
    MenuModel screen = groupScreen(group);
    if (screen == null || item == null) {
      return -1;
    }
    if (screen.view.equals("settings.fields") && PLAIN.equals(item)) {
      return 1;
    }
    return item.equals(session.keyOf(2)) ? 2 : -1;
  }

  /** The level the inspector shows for {@code item}: its own screen, or the section opened below it. */
  private int shownLevel(String group, String item) {
    int level = fieldLevel(group, item);
    return level == 2 ? Math.max(level, session.levels() - 1) : level;
  }

  /** The labels of the sections opened below {@code item}, outermost first. */
  public List<String> sections(String group, String item) {
    List<String> out = new ArrayList<>();
    int level = fieldLevel(group, item);
    for (int index = 3; level == 2 && index <= shownLevel(group, item); index++) {
      out.add(session.level(index).text("label"));
    }
    return out;
  }

  /** Closes the deepest section opened below {@code item}; false when none is open. */
  public boolean closeSection(String group, String item) {
    int shown = shownLevel(group, item);
    if (fieldLevel(group, item) != 2 || shown <= 2) {
      return false;
    }
    session.trim(shown);
    return true;
  }

  @Override
  public List<Field> fields(String group, String item) {
    int level = shownLevel(group, item);
    MenuModel screen = session.level(level);
    if (screen == null) {
      return null;
    }
    boolean onlyPlain = level == 1;
    List<Field> fresh = new ArrayList<>();
    for (MenuModel.Tile tile : screen.role("field")) {
      if (onlyPlain && tile.text("kind").equals("section")) {
        continue;
      }
      fresh.add(field(tile));
    }
    String id = MenuSession.identity(screen) + (onlyPlain ? "|plain" : "");
    List<Field> kept = fields.get(id);
    if (kept == null || kept.size() != fresh.size()) {
      fields.put(id, fresh);
      return fresh;
    }
    for (int index = 0; index < fresh.size(); index++) {
      if (!kept.get(index).key().equals(fresh.get(index).key())) {
        fields.put(id, fresh);
        return fresh;
      }
      kept.get(index).reload(fresh.get(index).value());
    }
    return kept;
  }

  static Field field(MenuModel.Tile tile) {
    Field.Kind kind = Field.Kind.of(tile.text("kind"));
    Object value = kind == Field.Kind.BOOL ? (Object) tile.data().path("on").asBoolean(false)
        : kind == Field.Kind.SECTION ? count(tile.data().path("count")) : tile.text("value");
    List<String> options = new ArrayList<>();
    for (JsonNode option : tile.data().path("options")) {
      options.add(option.asText(""));
    }
    boolean editable = kind == Field.Kind.BOOL ? tile.has("apply") : kind == Field.Kind.ENUM || kind.typed()
        ? tile.has("input") || tile.has("next") : kind == Field.Kind.SECTION ? tile.has("open")
        : kind == Field.Kind.LANGUAGE && tile.has("language");
    return new Field(tile.key(), tile.label(), editable ? kind : Field.Kind.OTHER, value, options, "",
        kind != Field.Kind.STRING);
  }

  private static String count(JsonNode count) {
    return count.isNumber() ? Integer.toString(count.asInt()) : "";
  }

  @Override
  public void select(String group, String item) {
    if (state() != State.READY || session.busy()) {
      return;
    }
    boolean same = group != null && group.equals(wantGroup) && (item == null ? wantItem == null
        : item.equals(wantItem));
    if (group == null) {
      return;
    }
    if (groupScreen(group) == null) {
      if (!same || session.keyOf(1) != null) {
        wantGroup = group;
        wantItem = item;
        session.open(0, group, "open");
      }
      return;
    }
    if (item == null || PLAIN.equals(item) || item.equals(session.keyOf(2))) {
      wantGroup = group;
      wantItem = item;
      return;
    }
    if (!same) {
      wantGroup = group;
      wantItem = item;
      session.open(1, item, "open");
    }
  }

  @Override
  public Request toggle(String group, String item, boolean on) {
    return groupScreen(group) == null ? Request.REFUSED : session.click(1, item, "toggle");
  }

  @Override
  public Request set(String group, String item, Field field, String text) {
    int level = shownLevel(group, item);
    if (level < 0) {
      return Request.REFUSED;
    }
    if (field.kind() == Field.Kind.BOOL) {
      return session.click(level, field.key(), "apply");
    }
    return session.input(level, field.key(), text);
  }

  /** Opens the section {@code field} of {@code item}; the inspector follows it one level deeper. */
  public Request openSection(String group, String item, Field field) {
    int level = shownLevel(group, item);
    return level < 0 ? Request.REFUSED : session.open(level, field.key(), "open");
  }

  /** Asks the server to change its language through the field's own button. */
  public Request language(String group, String item, Field field) {
    int level = shownLevel(group, item);
    return level < 0 ? Request.REFUSED : session.click(level, field.key(), "language");
  }

  @Override
  public List<Preset> presets() {
    build();
    return presets;
  }

  @Override
  public Request preset(String id) {
    return session.click(0, id, "preset");
  }

  @Override
  public boolean writable() {
    return session.open() && session.kind() == MenuSession.Kind.SETTINGS;
  }
}
