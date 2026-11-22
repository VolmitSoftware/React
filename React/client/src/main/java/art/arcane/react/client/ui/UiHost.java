package art.arcane.react.client.ui;

import java.nio.file.Path;
import java.nio.file.Paths;

/** The platform services a screen needs. */
public interface UiHost {
  UiHost NONE = new UiHost() {
    @Override
    public void open(UiScreen screen) {
    }

    @Override
    public void close() {
    }

    @Override
    public Path configDirectory() {
      return Paths.get("config");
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
  };

  void open(UiScreen screen);

  /** Closes the open React screen, if any. */
  void close();

  Path configDirectory();

  void clipboard(String text);

  String clipboard();

  /** The game's translation of {@code key}, formatted with {@code args}. */
  String translate(String key, Object... args);

  /** Sends {@code commandWithoutSlash} to the server as the player; false when no world connection is open. */
  boolean command(String commandWithoutSlash);
}
