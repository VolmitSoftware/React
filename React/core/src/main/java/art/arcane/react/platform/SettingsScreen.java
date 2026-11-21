package art.arcane.react.platform;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A menu screen. {@code columns} is 9 for a chest of {@code rows} rows, or 3 for a 3x3 dropper. {@code data} names the
 * screen's view and carries what a native client screen shows beyond the tiles; chests ignore it.
 */
public record SettingsScreen(String title, int rows, String background, List<SettingsTile> tiles, int columns,
                             Map<String, Object> data) {
  public static final int CHEST_COLUMNS = 9;
  public static final int DROPPER_COLUMNS = 3;

  public SettingsScreen {
    tiles = tiles == null ? List.of() : List.copyOf(tiles);
    columns = columns == DROPPER_COLUMNS ? DROPPER_COLUMNS : CHEST_COLUMNS;
    if (columns == DROPPER_COLUMNS) {
      rows = 3;
    }
    data = data == null || data.isEmpty() ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(data));
  }

  public SettingsScreen(String title, int rows, String background, List<SettingsTile> tiles, int columns) {
    this(title, rows, background, tiles, columns, null);
  }

  public SettingsScreen(String title, int rows, String background, List<SettingsTile> tiles) {
    this(title, rows, background, tiles, CHEST_COLUMNS, null);
  }

  /** This screen with {@code next} as its native screen data. */
  public SettingsScreen withData(Map<String, Object> next) {
    return new SettingsScreen(title, rows, background, tiles, columns, next);
  }

  public boolean dropper() {
    return columns == DROPPER_COLUMNS;
  }
}
