package art.arcane.react.api.test;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DisposableTestWorldTest {
  private static final String TEST_NAME = "react-test-01234567";

  @Test
  void locatesTheDimensionBesideThePrimaryWorldDimension(@TempDir Path root) {
    Path storage = root.resolve("world");
    Path primaryDimension = storage.resolve("dimensions/minecraft/overworld");
    Path expected = storage.resolve("dimensions/minecraft").resolve(TEST_NAME);

    assertEquals(expected, DisposableTestWorld.dimensionFolder(storage, "minecraft", "overworld", TEST_NAME));
    assertEquals(expected, DisposableTestWorld.dimensionFolder(primaryDimension, "minecraft", "overworld", TEST_NAME));
  }

  @Test
  void requiresAnExactGeneratedNameBeneathTheRootWithoutSymlinks(@TempDir Path root) throws IOException {
    Path liveWorld = Files.createDirectory(root.resolve("world"));
    Path link = Files.createSymbolicLink(root.resolve("linked-world"), liveWorld);

    assertDoesNotThrow(() -> DisposableTestWorld.validateFolder(root, root.resolve(TEST_NAME), TEST_NAME));
    assertThrows(IOException.class, () -> DisposableTestWorld.validateFolder(root, liveWorld, TEST_NAME));
    assertThrows(IOException.class, () -> DisposableTestWorld.validateFolder(root, root.resolveSibling(TEST_NAME), TEST_NAME));
    assertThrows(IOException.class, () -> DisposableTestWorld.validateFolder(root, link.resolve(TEST_NAME), TEST_NAME));
  }
}
