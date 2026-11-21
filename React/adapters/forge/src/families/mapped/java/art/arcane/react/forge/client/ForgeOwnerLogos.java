package art.arcane.react.forge.client;

import art.arcane.react.mc.client.OwnerLogos;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/** Mod logos from {@code mods.toml}'s {@code logoFile}. */
public final class ForgeOwnerLogos implements OwnerLogos {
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
