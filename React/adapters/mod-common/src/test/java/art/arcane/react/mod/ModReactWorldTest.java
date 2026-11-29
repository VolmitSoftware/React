package art.arcane.react.mod;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

class ModReactWorldTest {
    @Test
    void dimensionNameIsFormattedOnceAndReused() {
        ResourceKey<Level> overworld = dimension("overworld");

        String first = ModReactWorld.nameOf(overworld);
        String second = ModReactWorld.nameOf(dimension("overworld"));

        Assertions.assertEquals("minecraft:overworld", first);
        Assertions.assertSame(first, second);
    }

    @Test
    void dimensionIdIsStableAndReused() {
        UUID first = ModReactWorld.idOf(dimension("the_nether"));
        UUID second = ModReactWorld.idOf(dimension("the_nether"));

        Assertions.assertEquals(UUID.nameUUIDFromBytes("react-dimension:minecraft:the_nether".getBytes(StandardCharsets.UTF_8)), first);
        Assertions.assertSame(first, second);
        Assertions.assertNotEquals(first, ModReactWorld.idOf(dimension("overworld")));
    }

    /** Older targets cannot build registry keys without a bootstrapped game, so the checks only run where they can. */
    private static ResourceKey<Level> dimension(String path) {
        try {
            return ResourceKey.create(Registries.DIMENSION, VanillaApi.id("minecraft", path));
        } catch (LinkageError unavailable) {
            Assumptions.abort("registry keys need a bootstrapped game on this target");
            return null;
        }
    }
}
