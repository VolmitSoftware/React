package art.arcane.react.mod;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class ModChunkGenerationTest {
    @Test
    void storedStatusReadsTheCurrentKey() {
        CompoundTag stored = new CompoundTag();
        stored.putString("status", "minecraft:full");

        Assertions.assertEquals("minecraft:full", ModChunkGeneration.storedStatus(stored));
    }

    @Test
    void storedStatusReadsAChunkSavedWithTheOlderKey() {
        CompoundTag stored = new CompoundTag();
        stored.putString("Status", "minecraft:features");

        Assertions.assertEquals("minecraft:features", ModChunkGeneration.storedStatus(stored));
    }

    @Test
    void storedStatusPrefersTheCurrentKey() {
        CompoundTag stored = new CompoundTag();
        stored.putString("Status", "minecraft:noise");
        stored.putString("status", "minecraft:full");

        Assertions.assertEquals("minecraft:full", ModChunkGeneration.storedStatus(stored));
    }

    @Test
    void storedStatusOfAChunkWithoutOneIsEmpty() {
        Assertions.assertEquals("", ModChunkGeneration.storedStatus(new CompoundTag()));
    }
}
