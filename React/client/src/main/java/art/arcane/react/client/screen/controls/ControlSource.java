package art.arcane.react.client.screen.controls;

import java.util.List;

/**
 * Where a CONTROLS section reads its tree and sends its changes: groups (the navigator), items (the stage, each with
 * its switch when it has one) and fields (the inspector). {@link ApiControlSource} reads the web API; {@link
 * MenuControlSource} drives the server's settings menu for players whose role does not reach the API.
 */
public interface ControlSource {
  /** Whether the source has data to show. */
  enum State {
    LOADING,
    READY,
    ERROR,
    CLOSED
  }

  /** A navigator group; {@code total} is -1 when the group has no on-count. */
  record Group(String id, String label, int on, int total) {
  }

  /** A stage row; {@code on} is null when the item has no switch. */
  record Item(String id, String label, Boolean on, String description) {
  }

  record Preset(String id, String label) {
  }

  State state();

  /** The status or reason behind {@link State#ERROR}. */
  String error();

  List<Group> groups();

  /** The items of {@code group}, null until they arrive. */
  List<Item> items(String group);

  /** The fields of {@code item}, null until they arrive. The same list comes back while the item's keys stay. */
  List<Field> fields(String group, String item);

  /** The panes show {@code item} of {@code group} (either may be null); a menu source moves the server there. */
  void select(String group, String item);

  Request toggle(String group, String item, boolean on);

  /** Sends {@code text} as the new value of {@code field}; the field is pending until the answer. */
  Request set(String group, String item, Field field, String text);

  List<Preset> presets();

  Request preset(String id);

  /** True while the source can take changes. */
  boolean writable();
}
