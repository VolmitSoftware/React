package art.arcane.react.client.hud;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Consumer;

/** {@code react-client.json}: written atomically; a corrupt file is set aside and the defaults load. */
public final class HudStore {
  public static final String FILE = "react-client.json";

  private final Path file;
  private final Consumer<String> warn;

  public HudStore(Path directory, Consumer<String> warn) {
    this.file = directory.resolve(FILE);
    this.warn = warn;
  }

  public HudConfig load() {
    if (!Files.isRegularFile(file)) {
      return HudConfig.defaults();
    }
    try {
      return HudConfigCodec.read(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
    } catch (IOException | HudConfigException exception) {
      warn.accept("React client settings in " + file + " are unreadable (" + exception.getMessage()
          + "); using defaults");
      setAside();
      return HudConfig.defaults();
    }
  }

  public void save(HudConfig config) {
    Path temp = file.resolveSibling(FILE + ".tmp");
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Files.write(temp, HudConfigCodec.write(config).getBytes(StandardCharsets.UTF_8));
      try {
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException exception) {
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException exception) {
      warn.accept("Could not save React client settings to " + file + ": " + exception.getMessage());
    }
  }

  private void setAside() {
    try {
      Files.move(file, file.resolveSibling(FILE + ".corrupt"), StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException exception) {
      warn.accept("Could not move aside " + file + ": " + exception.getMessage());
    }
  }
}
