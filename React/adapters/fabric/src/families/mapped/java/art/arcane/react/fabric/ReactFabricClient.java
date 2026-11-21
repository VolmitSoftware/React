package art.arcane.react.fabric;

import art.arcane.react.fabric.client.FabricClientChannel;
import art.arcane.react.fabric.client.FabricOwnerLogos;
import art.arcane.react.mc.client.KeyFactory;
import art.arcane.react.mc.client.MinecraftClientPlatform;
import art.arcane.react.mod.network.ReactUiPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.C2SPlayChannelEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public final class ReactFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MinecraftClientPlatform.start("fabric", FabricLoader.getInstance().getConfigDir(), FabricClientChannel.register(), new KeyFactory() {
            @Override
            public KeyMapping create(String name, InputConstants.Key key, boolean altModifier, String category) {
                return new KeyMapping(name, key.getType(), key.getValue(), category);
            }

            @Override
            public boolean nativeModifiers() {
                return false;
            }
        }, new FabricOwnerLogos());
        for (KeyMapping mapping : MinecraftClientPlatform.keyMappings()) {
            KeyBindingHelper.registerKeyBinding(mapping);
        }
        HudRenderCallback.EVENT.register((GuiGraphics graphics, DeltaTracker tracker) -> MinecraftClientPlatform.renderHud(graphics));
        ClientTickEvents.END_CLIENT_TICK.register((Minecraft minecraft) -> MinecraftClientPlatform.tick());
        ClientPlayConnectionEvents.JOIN.register((ClientPacketListener handler, PacketSender sender, Minecraft minecraft) ->
                MinecraftClientPlatform.joined());
        ClientPlayConnectionEvents.DISCONNECT.register((ClientPacketListener handler, Minecraft minecraft) -> MinecraftClientPlatform.left());
        C2SPlayChannelEvents.REGISTER.register((ClientPacketListener handler, PacketSender sender, Minecraft minecraft,
                List<ResourceLocation> channels) -> {
            if (channels.contains(ReactUiPayload.ID)) {
                MinecraftClientPlatform.channelOpened();
            }
        });
    }
}
