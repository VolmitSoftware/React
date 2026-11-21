package art.arcane.react.platform;

import java.util.UUID;

/**
 * Shows React's settings menu as a chest menu. Item movement is blocked; a left click fires a tick later and a
 * double click is dropped, as on Bukkit. Clicks on a tile with an action for the click reach the handler on the
 * viewer's owner thread.
 */
public interface SettingsScreenHost {
  /**
   * Opens the screen, reusing the viewer's open settings menu when it has the same size and title.
   */
  void open(UUID viewerId, SettingsScreen screen, ClickHandler handler);

  void close(UUID viewerId);

  void playPageTurn(UUID viewerId);

  /**
   * Whether the viewer sees menus as native client screens, which take whole lists, typed values and the actions a
   * chest has no click for. A chest viewer keeps the paged chest layout.
   */
  default boolean rich(UUID viewerId) {
    return false;
  }

  @FunctionalInterface
  interface ClickHandler {
    void onClick(UUID viewerId, SettingsTile tile, SettingsClick click, SettingsAction action);

    /**
     * The screen this handler was opened with went away: the viewer closed it or left, React closed it, or a screen
     * with another size or title replaced it. A screen shown in its place reports nothing.
     */
    default void onClosed(UUID viewerId) {
    }

    /** A native screen viewer typed {@code text} into {@code tile}, such as a value, a name or a hex colour. */
    default void onInput(UUID viewerId, SettingsTile tile, String text) {
    }
  }
}
