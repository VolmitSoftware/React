package art.arcane.react.client.screen.menu;

import art.arcane.react.client.ui.UiHost;
import art.arcane.react.client.ui.UiScreen;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

final class MenuTestSupport {
  static final String MENU = "{\"title\":\"§8React Settings\",\"rows\":3,\"columns\":9,\"background\":\"black_stained_glass_pane\","
      + "\"tiles\":["
      + "{\"slot\":10,\"key\":\"main\",\"icon\":\"comparator\",\"fallback\":\"stone\",\"name\":\"§bMain Config\","
      + "\"lore\":[\"§7Server-wide options\",\"\",\"§aLeft click§7: open\"],\"enchanted\":false,\"dye\":null,"
      + "\"actions\":{\"LEFT\":\"open\"}},"
      + "{\"slot\":12,\"key\":\"preset\",\"icon\":\"lime_dye\",\"fallback\":\"stone\",\"name\":\"§aBalanced\","
      + "\"lore\":[\"§eShift right§7: apply\"],\"enchanted\":true,\"dye\":null,"
      + "\"actions\":{\"LEFT\":\"open\",\"SHIFT_RIGHT\":\"preset\"}},"
      + "{\"slot\":14,\"key\":\"color\",\"icon\":\"leather_chestplate\",\"fallback\":\"stone\",\"name\":\"§fColour\","
      + "\"lore\":[],\"enchanted\":false,\"dye\":3989503,\"actions\":{\"RIGHT\":\"custom\"}},"
      + "{\"slot\":22,\"key\":\"info\",\"icon\":\"book\",\"fallback\":\"stone\",\"name\":\"§7Info\",\"lore\":[],"
      + "\"enchanted\":false,\"dye\":null,\"actions\":{}}"
      + "]}";

  private MenuTestSupport() {
  }

  static byte[] menu() {
    return MENU.getBytes(StandardCharsets.UTF_8);
  }

  static final class Host implements UiHost {
    final List<UiScreen> opened = new ArrayList<>();
    UiScreen current;
    int closes;

    @Override
    public void open(UiScreen screen) {
      if (current != null && current != screen) {
        current.closed();
      }
      current = screen;
      opened.add(screen);
    }

    @Override
    public void close() {
      closes++;
      UiScreen closing = current;
      current = null;
      if (closing != null) {
        closing.closed();
      }
    }

    @Override
    public Path configDirectory() {
      return Paths.get("build", "menu-test");
    }

    @Override
    public void clipboard(String text) {
    }

    @Override
    public String clipboard() {
      return "";
    }

    @Override
    public String translate(String key, Object... args) {
      return key;
    }
  }
}
