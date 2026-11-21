package art.arcane.react.neoforge.client;

import art.arcane.react.mc.client.OwnerLogos;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

import java.io.IOException;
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
            return info.getOwningFile().getFile().getContents().readFile(logo.get());
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }
}
