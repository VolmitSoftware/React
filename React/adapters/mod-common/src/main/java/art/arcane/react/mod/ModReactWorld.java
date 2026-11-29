package art.arcane.react.mod;

import art.arcane.react.platform.ReactWorld;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** A loaded dimension. Vanilla levels carry no UUID, so the id is derived from the dimension key and stays stable. */
public record ModReactWorld(ServerLevel level) implements ReactWorld {
    private static final Map<ResourceKey<Level>, UUID> IDS = new ConcurrentHashMap<>();

    public ModReactWorld {
        Objects.requireNonNull(level, "level");
    }

    public static UUID idOf(ServerLevel level) {
        return idOf(level.dimension());
    }

    /** Hot path (block physics, entity events): the hash is computed once per dimension and cached. */
    public static UUID idOf(ResourceKey<Level> dimension) {
        UUID cached = IDS.get(dimension);
        if (cached != null) {
            return cached;
        }
        return IDS.computeIfAbsent(dimension, (ResourceKey<Level> key) ->
                UUID.nameUUIDFromBytes(("react-dimension:" + VanillaApi.dimensionId(key)).getBytes(StandardCharsets.UTF_8)));
    }

    public static String nameOf(ServerLevel level) {
        return VanillaApi.dimensionId(level.dimension());
    }

    @Override
    public UUID id() {
        return idOf(level);
    }

    @Override
    public String name() {
        return nameOf(level);
    }

    @Override
    public Object handle() {
        return level;
    }
}
