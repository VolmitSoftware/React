package art.arcane.react.fabric.client;

import art.arcane.react.mc.client.OwnerLogos;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** Mod logos from {@code fabric.mod.json}'s {@code icon}. */
public final class FabricOwnerLogos implements OwnerLogos {
    @Override
    public byte[] logo(String modId) {
        Optional<ModContainer> container = FabricLoader.getInstance().getModContainer(modId);
        if (container.isEmpty()) {
            return null;
        }
        Optional<String> icon = container.get().getMetadata().getIconPath(OwnerLogos.MAX_PIXELS);
        Optional<Path> file = icon.isPresent() ? container.get().findPath(icon.get()) : Optional.empty();
        if (file.isEmpty()) {
            return null;
        }
        try {
            return Files.readAllBytes(file.get());
        } catch (IOException unreadable) {
            return null;
        }
    }
}
