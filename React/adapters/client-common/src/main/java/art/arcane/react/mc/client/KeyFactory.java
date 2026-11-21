package art.arcane.react.mc.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;

/** Builds a key mapping the loader's way. Loaders with key modifiers bind Alt into the mapping itself. */
public interface KeyFactory {
    /** {@code altModifier} asks for a default that holds Alt with {@code key}. */
    KeyMapping create(String name, InputConstants.Key key, boolean altModifier, KeyMapping.Category category);

    /** True when the mappings this factory builds check their modifier themselves. */
    boolean nativeModifiers();
}
