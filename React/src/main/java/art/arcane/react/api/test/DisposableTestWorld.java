package art.arcane.react.api.test;

import art.arcane.react.React;
import art.arcane.react.util.common.scheduling.J;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

public final class DisposableTestWorld implements AutoCloseable, Listener {
  private static DisposableTestWorld active;

  private final String name;
  private final Path root;
  private final Set<Path> folders;
  private World world;

  private DisposableTestWorld(String name, Path root, Set<Path> folders) {
    this.name = name;
    this.root = root;
    this.folders = folders;
  }

  public static boolean busy() {
    return active != null;
  }

  public static DisposableTestWorld create() throws IOException {
    if (J.isFoliaThreading() || !Bukkit.isPrimaryThread() || !Bukkit.getOnlinePlayers().isEmpty() || busy()) {
      throw new IllegalStateException("A disposable test world requires an idle, non-Folia server.");
    }
    String name = "react-test-" + UUID.randomUUID();
    if (Bukkit.getWorld(name) != null) {
      throw new IOException("Test world name already in use: " + name);
    }
    Path root = Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize();
    Set<Path> folders = new LinkedHashSet<>();
    Path folder = root.resolve(name);
    folders.add(folder);
    if (!Bukkit.getWorlds().isEmpty()) {
      World primary = Bukkit.getWorlds().getFirst();
      Path primaryFolder = primary.getWorldFolder().toPath().toAbsolutePath().normalize();
      folders.add(dimensionFolder(primaryFolder, primary.getKey().getNamespace(), primary.getKey().getKey(), name));
    }
    for (Path candidate : folders) {
      validateFolder(root, candidate, name);
      if (Files.exists(candidate, LinkOption.NOFOLLOW_LINKS)) {
        throw new IOException("Test world folder already exists: " + candidate);
      }
    }
    Files.createDirectory(folder);
    DisposableTestWorld testWorld = new DisposableTestWorld(name, root, folders);
    active = testWorld;
    try {
      testWorld.world = new WorldCreator(name)
          .seed(424242L)
          .type(WorldType.FLAT)
          .generateStructures(false)
          .createWorld();
      if (testWorld.world == null) {
        throw new IOException("Could not create disposable test world " + name);
      }
      Path actual = testWorld.world.getWorldFolder().toPath().toAbsolutePath().normalize();
      if (!folders.contains(actual)) {
        throw new IOException("Unexpected disposable test world folder: " + actual);
      }
      validateFolder(root, actual, name);
      testWorld.world.setAutoSave(false);
      Bukkit.getPluginManager().registerEvents(testWorld, React.instance);
      return testWorld;
    } catch (IOException | RuntimeException | Error failure) {
      try {
        testWorld.close();
      } catch (RuntimeException cleanupFailure) {
        failure.addSuppressed(cleanupFailure);
      }
      throw failure;
    }
  }

  public World world() {
    return world;
  }

  public static void stop() {
    if (active != null) {
      active.close();
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onTeleport(PlayerTeleportEvent event) {
    if (event.getTo() != null && world == event.getTo().getWorld()) {
      event.setCancelled(true);
    }
  }

  @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
  public void onPortal(PlayerPortalEvent event) {
    onTeleport(event);
  }

  @Override
  public void close() {
    if (active != this) {
      return;
    }
    World loaded = world == null ? Bukkit.getWorld(name) : Bukkit.getWorld(world.getUID());
    if (loaded != null && !Bukkit.unloadWorld(loaded, false)) {
      throw new IllegalStateException("Could not unload disposable React test world " + name + ". Its files were kept.");
    }
    HandlerList.unregisterAll(this);
    IOException failure = null;
    for (Path folder : folders) {
      try {
        validateFolder(root, folder, name);
        for (World loadedWorld : Bukkit.getWorlds()) {
          Path liveFolder = loadedWorld.getWorldFolder().toPath().toAbsolutePath().normalize();
          if (liveFolder.startsWith(folder)) {
            throw new IOException("Test world path contains a loaded world: " + folder);
          }
        }
        deleteFolder(folder);
      } catch (IOException cleanupFailure) {
        if (failure == null) {
          failure = cleanupFailure;
        } else {
          failure.addSuppressed(cleanupFailure);
        }
      }
    }
    if (failure != null) {
      throw new IllegalStateException("Could not delete disposable React test world " + name, failure);
    }
    active = null;
  }

  static Path dimensionFolder(Path primary, String namespace, String key, String name) {
    Path dimension = Path.of("dimensions").resolve(namespace).resolve(key);
    Path storage = primary;
    if (primary.endsWith(dimension)) {
      for (int i = 0; i < dimension.getNameCount(); i++) {
        storage = storage.getParent();
      }
    }
    return storage.resolve("dimensions").resolve("minecraft").resolve(name);
  }

  static void validateFolder(Path root, Path folder, String name) throws IOException {
    if (folder.equals(root) || !folder.startsWith(root) || !folder.getFileName().toString().equals(name)) {
      throw new IOException("Invalid disposable test world folder: " + folder);
    }
    for (Path part = folder; !part.equals(root); part = part.getParent()) {
      if (Files.isSymbolicLink(part)) {
        throw new IOException("Disposable test world path contains a symbolic link: " + part);
      }
    }
  }

  private static void deleteFolder(Path folder) throws IOException {
    if (Files.notExists(folder, LinkOption.NOFOLLOW_LINKS)) {
      return;
    }
    Files.walkFileTree(folder, new SimpleFileVisitor<>() {
      @Override
      public FileVisitResult visitFile(Path path, BasicFileAttributes attributes) throws IOException {
        Files.delete(path);
        return FileVisitResult.CONTINUE;
      }

      @Override
      public FileVisitResult postVisitDirectory(Path path, IOException error) throws IOException {
        if (error != null) {
          throw error;
        }
        Files.delete(path);
        return FileVisitResult.CONTINUE;
      }
    });
  }
}
