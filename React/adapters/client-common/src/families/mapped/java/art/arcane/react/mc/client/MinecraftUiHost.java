package art.arcane.react.mc.client;

import art.arcane.react.client.ui.UiHost;
import art.arcane.react.client.ui.UiScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;

import java.nio.file.Path;

final class MinecraftUiHost implements UiHost {
    private final Path configDirectory;
    private final GameIcons icons;
    private MinecraftUiScreen shown;

    MinecraftUiHost(Path configDirectory, GameIcons icons) {
        this.configDirectory = configDirectory;
        this.icons = icons;
    }

    @Override
    public void open(UiScreen screen) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isSameThread()) {
            McCompat.show(new MinecraftUiScreen(this, screen, new MinecraftUiDraw(icons)));
        } else {
            minecraft.execute(() -> open(screen));
        }
    }

    @Override
    public void close() {
        if (shown != null && McCompat.screen() == shown) {
            shown.onClose();
        }
    }

    @Override
    public Path configDirectory() {
        return configDirectory;
    }

    @Override
    public void clipboard(String text) {
        Minecraft.getInstance().keyboardHandler.setClipboard(text);
    }

    @Override
    public String clipboard() {
        String text = Minecraft.getInstance().keyboardHandler.getClipboard();
        return text == null ? "" : text;
    }

    @Override
    public String translate(String key, Object... args) {
        String pattern = Language.getInstance().getOrDefault(key);
        if (args.length == 0) {
            return pattern;
        }
        try {
            return String.format(pattern, args);
        } catch (RuntimeException malformed) {
            return pattern;
        }
    }

    @Override
    public boolean command(String commandWithoutSlash) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return false;
        }
        String command = commandWithoutSlash.startsWith("/") ? commandWithoutSlash.substring(1) : commandWithoutSlash;
        if (minecraft.isSameThread()) {
            minecraft.player.connection.sendCommand(command);
        } else {
            minecraft.execute(() -> command(command));
        }
        return true;
    }

    void shown(MinecraftUiScreen screen) {
        shown = screen;
    }

    void hidden(MinecraftUiScreen screen) {
        if (shown == screen) {
            shown = null;
        }
    }

    UiScreen current() {
        return shown == null ? null : shown.content();
    }
}
