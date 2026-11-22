package art.arcane.react.mc.client;

import art.arcane.react.client.ClientKey;
import art.arcane.react.client.ClientKeyBind;
import art.arcane.react.client.ClientPlatform;
import art.arcane.react.client.ClientTransport;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.ui.Motion;
import art.arcane.react.client.ui.UiHost;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiSurfaces;
import art.arcane.react.mod.network.UiClientInbound;
import net.minecraft.SharedConstants;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The Minecraft side of {@link ReactClient}: key mappings, the HUD layer, the screen host and the {@code react:ui}
 * inbound hop to the client thread. Loader client entry points call {@link #start} once, then forward their events.
 */
public final class MinecraftClientPlatform implements ClientPlatform {
    private static final Logger LOGGER = LoggerFactory.getLogger("React");
    private static final Identifier HUD_LAYER = Identifier.fromNamespaceAndPath("react", "hud");
    private static volatile MinecraftClientPlatform platform;

    private final String loader;
    private final ClientTransport transport;
    private final KeyFactory keys;
    private final KeyMapping.Category category;
    private final List<KeyMapping> mappings = new ArrayList<>();
    private final GameIcons icons;
    private final MinecraftUiHost host;
    private final MinecraftUiSurfaces surfaces;
    private final MinecraftUiDraw hud;
    private final ClientQa qa;

    private MinecraftClientPlatform(String loader, Path configDirectory, ClientTransport transport, KeyFactory keys, OwnerLogos logos) {
        this.loader = loader;
        this.transport = transport;
        this.keys = keys;
        this.category = KeyMapping.Category.register(Identifier.parse(ClientKeyBind.CATEGORY_ID));
        this.icons = new GameIcons(logos, this::warn);
        this.host = new MinecraftUiHost(configDirectory, icons);
        this.surfaces = new MinecraftUiSurfaces(this::warn);
        this.hud = new MinecraftUiDraw(icons);
        this.qa = ClientQa.fromSystemProperty(configDirectory.resolveSibling("react-qa"));
    }

    /** Creates the client once, from the loader's client entry point, before its key registration event. */
    public static synchronized void start(String loader, Path configDirectory, ClientTransport transport, KeyFactory keys,
            OwnerLogos logos) {
        if (platform != null) {
            return;
        }
        MinecraftClientPlatform created = new MinecraftClientPlatform(loader, configDirectory, transport, keys, logos);
        platform = created;
        UiClientInbound.handler((byte[] payload) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.isSameThread()) {
                ReactClient.received(payload);
            } else {
                minecraft.execute(() -> ReactClient.received(payload));
            }
        });
        ReactClient.init(created);
        if (created.qa != null) {
            ReactClient.onSession((ClientSession session) -> created.qa.session(session));
        }
    }

    /** The mappings {@link ReactClient#init} registered, for the loader's registration event. */
    public static List<KeyMapping> keyMappings() {
        MinecraftClientPlatform current = platform;
        return current == null ? List.of() : List.copyOf(current.mappings);
    }

    public static Identifier hudLayer() {
        return HUD_LAYER;
    }

    public static void renderHud(GuiGraphicsExtractor graphics) {
        MinecraftClientPlatform current = platform;
        if (current != null && !McCompat.hudHidden() && !(McCompat.screen() instanceof MinecraftUiScreen)) {
            ReactClient.renderHud(current.hud.bind(graphics), Motion.now());
        }
    }

    /** End of every client tick. */
    public static void tick() {
        MinecraftClientPlatform current = platform;
        if (current == null) {
            return;
        }
        ReactClient.tick(Motion.now());
        if (current.qa != null) {
            current.qa.tick(current.host);
        }
    }

    /** The player entered play on a server or in singleplayer; any thread. */
    public static void joined() {
        onClient(ReactClient::joined);
    }

    /** The server announced {@code react:ui} after the join; says hello unless a session already started. Any thread. */
    public static void channelOpened() {
        onClient(() -> {
            if (ReactClient.session().state() == ClientSession.State.OFFLINE) {
                ReactClient.joined();
            }
        });
    }

    /** The player left the server; any thread. */
    public static void left() {
        onClient(() -> {
            ReactClient.left();
            platform.icons.forgetStacks();
        });
    }

    private static void onClient(Runnable action) {
        if (platform == null) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isSameThread()) {
            action.run();
        } else {
            minecraft.execute(action);
        }
    }

    @Override
    public UiHost host() {
        return host;
    }

    @Override
    public ClientTransport transport() {
        return transport;
    }

    @Override
    public UiSurfaces surfaces() {
        return surfaces;
    }

    @Override
    public ClientKey registerKey(ClientKeyBind bind) {
        boolean alt = bind.modifierKey() != UiKeys.UNBOUND;
        KeyMapping mapping = keys.create(bind.translationKey(), McInput.binding(bind.defaultKey()), alt, category);
        mappings.add(mapping);
        boolean checkModifier = alt && !keys.nativeModifiers();
        int modifier = bind.modifierKey();
        return new ClientKey() {
            @Override
            public boolean consumeClick() {
                while (mapping.consumeClick()) {
                    if (!checkModifier || !mapping.isDefault() || McInput.down(modifier)) {
                        return true;
                    }
                }
                return false;
            }

            @Override
            public int boundKey() {
                return McInput.bound(InputConstants.getKey(mapping.saveString()));
            }
        };
    }

    @Override
    public String loader() {
        return loader;
    }

    @Override
    public String minecraftVersion() {
        return SharedConstants.getCurrentVersion().name();
    }

    @Override
    public void warn(String message) {
        LOGGER.warn(message);
    }
}
