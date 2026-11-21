package art.arcane.react.mc.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/** Resolves and caches the game media {@link MinecraftUiDraw} draws as icons. Render thread only. */
final class GameIcons {
    private final Map<String, ItemStack> items = new HashMap<>();
    private final Map<String, ItemStack> entities = new HashMap<>();
    private final Map<String, ItemStack> blocks = new HashMap<>();
    private final Map<String, Owner> owners = new HashMap<>();
    private final OwnerLogos logos;
    private final Consumer<String> warn;

    GameIcons(OwnerLogos logos, Consumer<String> warn) {
        this.logos = logos;
        this.warn = warn;
    }

    ItemStack item(String itemId) {
        ItemStack known = items.get(itemId);
        if (known == null) {
            ResourceLocation id = ResourceLocation.tryParse(itemId);
            Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
            known = item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
            items.put(itemId, known);
        }
        return known;
    }

    /** The entity's spawn egg, or an empty stack when it has none. */
    ItemStack entity(String entityTypeId) {
        ItemStack known = entities.get(entityTypeId);
        if (known == null) {
            ResourceLocation id = ResourceLocation.tryParse(entityTypeId);
            Optional<EntityType<?>> type = id == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(id);
            SpawnEggItem egg = type.isPresent() ? SpawnEggItem.byId(type.get()) : null;
            known = egg == null ? ItemStack.EMPTY : new ItemStack(egg);
            entities.put(entityTypeId, known);
        }
        return known;
    }

    /** The block's item, or an empty stack for blocks without one. */
    ItemStack block(String blockId) {
        ItemStack known = blocks.get(blockId);
        if (known == null) {
            ResourceLocation id = ResourceLocation.tryParse(blockId);
            Item item = id == null ? Items.AIR : BuiltInRegistries.BLOCK.get(id).asItem();
            known = item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
            blocks.put(blockId, known);
        }
        return known;
    }

    Owner owner(String ownerId) {
        Owner known = owners.get(ownerId);
        if (known == null) {
            known = loadOwner(ownerId);
            owners.put(ownerId, known);
        }
        return known;
    }

    private Owner loadOwner(String ownerId) {
        String modId = modId(ownerId);
        String monogram = monogram(modId);
        boolean vanilla = "minecraft".equals(modId) || "vanilla".equals(modId);
        byte[] bytes = logos.logo(modId);
        if (bytes == null && modId.indexOf('-') >= 0) {
            bytes = logos.logo(modId.replace('-', '_'));
        }
        if (bytes == null) {
            return new Owner(null, 0, 0, monogram, vanilla);
        }
        try (NativeImage source = NativeImage.read(bytes)) {
            if (banner(source)) {
                return new Owner(null, 0, 0, monogram, vanilla);
            }
            NativeImage scaled = shrink(source);
            ResourceLocation id = ResourceLocation.tryBuild("react", "owner/" + sanitize(modId));
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(scaled));
            return new Owner(id, scaled.getWidth(), scaled.getHeight(), monogram, vanilla);
        } catch (IOException | RuntimeException failure) {
            warn.accept("Could not read the logo of " + modId + ": " + failure.getMessage());
            return new Owner(null, 0, 0, monogram, vanilla);
        }
    }

    /** A wordmark logo, such as Forge's, shrinks to an unreadable sliver in a square slot; its monogram reads better. */
    private static boolean banner(NativeImage source) {
        return Math.max(source.getWidth(), source.getHeight()) > 2 * Math.min(source.getWidth(), source.getHeight());
    }

    /**
     * Area-averages the logo down to at most {@link OwnerLogos#MAX_PIXELS} on its long edge, keeping its aspect. Pixels
     * here are ABGR.
     */
    private static NativeImage shrink(NativeImage source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int longEdge = Math.max(width, height);
        int targetWidth = longEdge <= OwnerLogos.MAX_PIXELS ? width : Math.max(1, width * OwnerLogos.MAX_PIXELS / longEdge);
        int targetHeight = longEdge <= OwnerLogos.MAX_PIXELS ? height : Math.max(1, height * OwnerLogos.MAX_PIXELS / longEdge);
        NativeImage target = new NativeImage(targetWidth, targetHeight, true);
        for (int ty = 0; ty < targetHeight; ty++) {
            int y0 = ty * height / targetHeight;
            int y1 = Math.max(y0 + 1, (ty + 1) * height / targetHeight);
            for (int tx = 0; tx < targetWidth; tx++) {
                int x0 = tx * width / targetWidth;
                int x1 = Math.max(x0 + 1, (tx + 1) * width / targetWidth);
                long a = 0L;
                long b = 0L;
                long g = 0L;
                long r = 0L;
                for (int y = y0; y < y1; y++) {
                    for (int x = x0; x < x1; x++) {
                        int pixel = source.getPixelRGBA(x, y);
                        int alpha = pixel >>> 24;
                        a += alpha;
                        b += (long) ((pixel >> 16) & 0xFF) * alpha;
                        g += (long) ((pixel >> 8) & 0xFF) * alpha;
                        r += (long) (pixel & 0xFF) * alpha;
                    }
                }
                int count = (y1 - y0) * (x1 - x0);
                int abgr = a == 0L ? 0 : (int) (a / count) << 24 | (int) (b / a) << 16 | (int) (g / a) << 8 | (int) (r / a);
                target.setPixelRGBA(tx, ty, abgr);
            }
        }
        return target;
    }

    static String modId(String ownerId) {
        String id = ownerId.toLowerCase(Locale.ROOT);
        if (id.startsWith("mod-")) {
            return id.substring(4);
        }
        if (id.startsWith("plugin-")) {
            return id.substring(7);
        }
        return id;
    }

    static String monogram(String modId) {
        StringBuilder letters = new StringBuilder(2);
        for (int index = 0; index < modId.length() && letters.length() < 2; index++) {
            char character = modId.charAt(index);
            if (Character.isLetterOrDigit(character)) {
                letters.append(Character.toUpperCase(character));
            }
        }
        return letters.length() == 0 ? "?" : letters.toString();
    }

    private static String sanitize(String modId) {
        return modId.replaceAll("[^a-z0-9_.-]", "_");
    }

    /** An owner's logo texture, or none, plus the monogram drawn in its place. */
    record Owner(ResourceLocation texture, int width, int height, String monogram, boolean vanilla) {
    }
}
