package art.arcane.react.client.screen.controls;

import art.arcane.react.client.ui.UiHost;
import art.arcane.react.client.ui.UiScreen;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

final class MenuTestSupport {
  static final List<String> VIEWS = List.of("settings-root", "settings-index", "settings-fields", "monitor-groups",
      "monitor-group", "monitor-picker", "monitor-color", "language");

  private MenuTestSupport() {
  }

  /** A captured-shape screen JSON from {@code src/test/resources/menu/<name>.json}. */
  static byte[] menu(String name) {
    try (InputStream in = MenuTestSupport.class.getResourceAsStream("/menu/" + name + ".json")) {
      if (in == null) {
        throw new IllegalArgumentException(name);
      }
      return in.readAllBytes();
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
  }

  static byte[] menu() {
    return menu("settings-root");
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

    @Override
    public boolean command(String commandWithoutSlash) {
      return false;
    }
  }
}
