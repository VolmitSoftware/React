package art.arcane.react.neoforge.client;

import art.arcane.react.mc.client.OwnerLogos;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** Mod logos from {@code neoforge.mods.toml}'s {@code logoFile}. */
public final class NeoForgeOwnerLogos implements OwnerLogos {
    @Override
    public byte[] logo(String modId) {
        Optional<? extends ModContainer> container = ModList.get().getModContainerById(modId);
        if (container.isEmpty()) {
            return null;
        }
        IModInfo info = container.get().getModInfo();
        Optional<String> logo = info.getLogoFile();
        if (logo.isEmpty()) {
            return null;
        }
        try {
            Path file = info.getOwningFile().getFile().findResource(logo.get());
            return Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }
}
