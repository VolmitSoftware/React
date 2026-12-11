package art.arcane.react.fabric;

import art.arcane.react.fabric.client.FabricClientChannel;
import art.arcane.react.fabric.client.FabricOwnerLogos;
import art.arcane.react.mc.client.KeyFactory;
import art.arcane.react.mc.client.MinecraftClientPlatform;
import art.arcane.react.mod.network.ReactUiPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ServerboundPlayChannelEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;

public final class ReactFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MinecraftClientPlatform.start("fabric", FabricLoader.getInstance().getConfigDir(), FabricClientChannel.register(), new KeyFactory() {
            @Override
            public KeyMapping create(String name, InputConstants.Key key, boolean altModifier, KeyMapping.Category category) {
                return new KeyMapping(name, key.getType(), key.getValue(), category);
            }

            @Override
            public boolean nativeModifiers() {
                return false;
            }
        }, new FabricOwnerLogos());
        for (KeyMapping mapping : MinecraftClientPlatform.keyMappings()) {
            KeyMappingHelper.registerKeyMapping(mapping);
        }
        HudElementRegistry.addLast(MinecraftClientPlatform.hudLayer(), (graphics, tracker) -> MinecraftClientPlatform.renderHud(graphics));
        ClientTickEvents.END_CLIENT_TICK.register(minecraft -> MinecraftClientPlatform.tick());
        ClientPlayConnectionEvents.JOIN.register((handler, sender, minecraft) -> MinecraftClientPlatform.joined());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, minecraft) -> MinecraftClientPlatform.left());
        ServerboundPlayChannelEvents.REGISTER.register((handler, sender, minecraft, channels) -> {
            if (channels.contains(ReactUiPayload.ID)) {
                MinecraftClientPlatform.channelOpened();
            }
        });
    }
}
