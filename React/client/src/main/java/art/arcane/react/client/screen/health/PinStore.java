package art.arcane.react.client.screen.health;

import art.arcane.react.client.data.Json;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The metrics pinned to HEALTH, in {@code react-health.json} beside the client settings: at most {@link #MAX} sampler
 * ids in the order they were pinned. Written atomically; an unreadable file loads as no pins.
 */
final class PinStore {
  static final String FILE = "react-health.json";
  static final int MAX = 8;

  private final Path file;
  private final Consumer<String> warn;
  private final List<String> pins = new ArrayList<>();

  PinStore(Path directory, Consumer<String> warn) {
    this.file = directory == null ? null : directory.resolve(FILE);
    this.warn = warn;
    load();
  }

  List<String> pins() {
    return pins;
  }

  boolean pinned(String id) {
    return pins.contains(id);
  }

  /** Pins {@code id}; false when it is already pinned, blank, or the store is full. */
  boolean pin(String id) {
    if (id == null || id.isBlank() || pins.contains(id) || pins.size() >= MAX) {
      return false;
    }
    pins.add(id);
    save();
    return true;
  }

  boolean unpin(String id) {
    if (!pins.remove(id)) {
      return false;
    }
    save();
    return true;
  }

  private void load() {
    pins.clear();
    if (file == null || !Files.isRegularFile(file)) {
      return;
    }
    try {
      JsonNode root = Json.MAPPER.readTree(Files.readAllBytes(file));
      for (JsonNode node : root.path("pins")) {
        String id = node.asText("");
        if (!id.isBlank() && !pins.contains(id) && pins.size() < MAX) {
          pins.add(id);
        }
      }
    } catch (IOException exception) {
      warn.accept("React health pins in " + file + " are unreadable (" + exception.getMessage() + ")");
    }
  }

  private void save() {
    if (file == null) {
      return;
    }
    ObjectNode root = Json.MAPPER.createObjectNode();
    ArrayNode list = root.putArray("pins");
    for (String id : pins) {
      list.add(id);
    }
    Path temp = file.resolveSibling(FILE + ".tmp");
    try {
      Files.createDirectories(file.toAbsolutePath().getParent());
      Files.write(temp, Json.MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(root)
          .getBytes(StandardCharsets.UTF_8));
      try {
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException exception) {
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException exception) {
      warn.accept("Could not save React health pins to " + file + ": " + exception.getMessage());
    }
  }
}
