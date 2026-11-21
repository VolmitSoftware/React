package art.arcane.react.forge;

import art.arcane.react.forge.client.ForgeClientChannel;
import art.arcane.react.forge.client.ForgeOwnerLogos;
import art.arcane.react.mc.client.KeyFactory;
import art.arcane.react.mc.client.MinecraftClientPlatform;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;

/** Client wiring; ReactForge calls it only when Forge runs a client. */
final class ReactForgeClient {
    private ReactForgeClient() {
    }

    static void initialize() {
        MinecraftClientPlatform.start("forge", FMLPaths.CONFIGDIR.get(), new ForgeClientChannel(), new KeyFactory() {
            @Override
            public KeyMapping create(String name, InputConstants.Key key, boolean altModifier, String category) {
                return new KeyMapping(name, KeyConflictContext.IN_GAME, altModifier ? KeyModifier.ALT : KeyModifier.NONE, key, category);
            }

            @Override
            public boolean nativeModifiers() {
                return true;
            }
        }, new ForgeOwnerLogos());
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            for (KeyMapping mapping : MinecraftClientPlatform.keyMappings()) {
                event.register(mapping);
            }
        });
        modBus.addListener((RegisterGuiOverlaysEvent event) -> event.registerAboveAll(MinecraftClientPlatform.hudLayer().getPath(),
                (gui, graphics, partialTick, screenWidth, screenHeight) -> MinecraftClientPlatform.renderHud(graphics)));
        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) {
                MinecraftClientPlatform.tick();
            }
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> MinecraftClientPlatform.joined());
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> MinecraftClientPlatform.left());
    }
}
