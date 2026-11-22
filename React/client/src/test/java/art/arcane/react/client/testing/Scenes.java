package art.arcane.react.client.testing;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Every scene in the test tree: each class named {@code *Scenes} that implements {@link SceneSet}. Lanes add a class,
 * never a line here.
 */
public final class Scenes {
  private Scenes() {
  }

  public static List<Scene> all() {
    List<Scene> scenes = new ArrayList<>();
    for (SceneSet set : sets()) {
      scenes.addAll(set.scenes());
    }
    return scenes;
  }

  static List<SceneSet> sets() {
    Path root;
    try {
      root = Paths.get(Scenes.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    } catch (URISyntaxException exception) {
      throw new IllegalStateException(exception);
    }
    List<SceneSet> sets = new ArrayList<>();
    try (Stream<Path> files = Files.walk(root)) {
      List<Path> classes = files.filter((Path file) -> file.getFileName().toString().endsWith("Scenes.class")).sorted()
          .toList();
      for (Path file : classes) {
        String name = root.relativize(file).toString().replace(file.getFileSystem().getSeparator(), ".");
        Class<?> type = Class.forName(name.substring(0, name.length() - ".class".length()), false,
            Scenes.class.getClassLoader());
        if (SceneSet.class.isAssignableFrom(type) && !type.isInterface()) {
          sets.add((SceneSet) type.getDeclaredConstructor().newInstance());
        }
      }
    } catch (IOException | ReflectiveOperationException exception) {
      throw new IllegalStateException("Could not load the scene sets", exception);
    }
    return sets;
  }
}
