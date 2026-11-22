package art.arcane.react.mc.client;

import art.arcane.react.client.ClientKeyBind;
import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.qa.Qa;
import art.arcane.react.client.qa.QaTask;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Scripted client run for automated checks, active only with {@code -Dreact.client.qa=<script>}. It keeps the window
 * hidden, unfocused and silent, then runs one command per line, writing {@code result.log} and PNGs to
 * {@code -Dreact.client.qaOut} (default {@code <game dir>/react-qa}). Commands: {@code wait <ms>},
 * {@code wait-world <s>}, {@code wait-ready <s>}, {@code console}, {@code hud-edit}, {@code probe}, {@code theme <id>},
 * {@code style <id>}, {@code click <x> <y> [button]}, {@code scroll <x> <y> <amount>}, {@code key <glfw code> [mods]},
 * {@code type <text>}, {@code press|drag|release <x> <y>}, {@code gui-scale <n>}, {@code shot <name>},
 * {@code cmd <command>}, {@code chat <text>}, {@code screen}, {@code hand}, {@code close}, {@code route <route>},
 * {@code palette <text>}, {@code qa <name> [args]} and {@code quit}. Any other name goes to the {@link Qa} bridge, then
 * to the open place. Coordinates are GUI units. A bridge command that returns a task holds the script until it ends.
 */
final class ClientQa {
    private static final Logger LOGGER = LoggerFactory.getLogger("React");

    private final List<String> steps;
    private final Path out;
    private int next;
    private long waitUntil;
    private String waitFor;
    private boolean quieted;
    private volatile boolean shooting;
    private QaTask task;

    private ClientQa(List<String> steps, Path out) {
        this.steps = steps;
        this.out = out;
    }

    static ClientQa fromSystemProperty(Path defaultOut) {
        String script = System.getProperty("react.client.qa");
        if (script == null || script.isBlank()) {
            return null;
        }
        String outProperty = System.getProperty("react.client.qaOut");
        Path out = outProperty == null || outProperty.isBlank() ? defaultOut : Paths.get(outProperty);
        try {
            List<String> steps = new ArrayList<>();
            for (String line : Files.readAllLines(Paths.get(script), StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                    steps.add(trimmed);
                }
            }
            Files.createDirectories(out);
            Files.deleteIfExists(out.resolve("result.log"));
            return new ClientQa(steps, out);
        } catch (IOException failure) {
            LOGGER.error("React QA script {} could not be read: {}", script, failure.toString());
            return null;
        }
    }

    void session(ClientSession session) {
        log("session " + session.state() + " server=" + session.serverName() + " role=" + session.role() + " owner="
                + session.ownerNoun());
    }

    void tick(MinecraftUiHost host) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!quieted) {
            quieted = true;
            McInput.hideWindow();
            minecraft.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0D);
            minecraft.options.pauseOnLostFocus = false;
            minecraft.options.enableVsync().set(false);
            log("quiet: window hidden, master volume 0, vsync off");
            Qa.attach(this::log, host::current);
        }
        McCompat.clearToasts();
        if (task != null) {
            if (!task.pump()) {
                return;
            }
            task = null;
        }
        if (shooting || !waiting(minecraft)) {
            return;
        }
        if (next >= steps.size()) {
            return;
        }
        String step = steps.get(next++);
        String[] parts = step.split("\\s+", 2);
        String argument = parts.length > 1 ? parts[1] : "";
        try {
            run(minecraft, host, parts[0].toLowerCase(Locale.ROOT), argument);
        } catch (RuntimeException failure) {
            log("FAIL " + step + ": " + failure);
        }
    }

    private boolean waiting(Minecraft minecraft) {
        if (waitFor == null) {
            return System.currentTimeMillis() >= waitUntil;
        }
        boolean met = "world".equals(waitFor) ? minecraft.level != null && minecraft.player != null
                : ReactClient.session().state() == ClientSession.State.READY;
        if (met) {
            log("ok wait-" + waitFor + " react:ui=" + (ReactClient.platform().transport().open() ? "open" : "closed"));
            waitFor = null;
            return true;
        }
        if (System.currentTimeMillis() >= waitUntil) {
            log("FAIL wait-" + waitFor + " timed out");
            waitFor = null;
            return true;
        }
        return false;
    }

    private void run(Minecraft minecraft, MinecraftUiHost host, String command, String argument) {
        switch (command) {
            case "wait":
                waitUntil = System.currentTimeMillis() + Long.parseLong(argument);
                break;
            case "wait-world":
            case "wait-ready":
                waitFor = command.substring(5);
                waitUntil = System.currentTimeMillis() + Long.parseLong(argument) * 1000L;
                break;
            case "console":
                ConsoleScreen.open();
                log("ok console screen=" + screenName());
                break;
            case "hud-edit":
                ReactClient.hud().openEditor();
                log("ok hud-edit screen=" + screenName());
                break;
            case "probe":
                host.open(new DrawProbeScreen());
                log("ok probe");
                break;
            case "theme":
                Tokens.theme(Theme.byId(argument));
                log("ok theme " + Tokens.current().theme().id());
                break;
            case "style":
                Tokens.style(Style.byId(argument));
                log("ok style " + Tokens.current().style().id());
                break;
            case "click":
                click(host, argument);
                break;
            case "scroll":
                scroll(host, argument);
                break;
            case "key":
                key(host, argument);
                break;
            case "type":
                type(host, argument);
                break;
            case "close":
                host.close();
                McCompat.show(null);
                log("ok close");
                break;
            case "shot":
                shot(argument);
                break;
            case "cmd":
                minecraft.player.connection.sendCommand(argument);
                log("ok cmd " + argument);
                break;
            case "chat":
                minecraft.player.connection.sendChat(argument);
                log("ok chat " + argument);
                break;
            case "screen":
                screenState(host);
                break;
            case "hand":
                hand(minecraft);
                break;
            case "press":
                mouse(host, UiMouseEvent.Action.PRESS, argument);
                break;
            case "drag":
                mouse(host, UiMouseEvent.Action.DRAG, argument);
                break;
            case "release":
                mouse(host, UiMouseEvent.Action.RELEASE, argument);
                break;
            case "gui-scale":
                minecraft.options.guiScale().set(Integer.parseInt(argument.trim()));
                minecraft.resizeGui();
                log("ok gui-scale " + argument + " screen=" + minecraft.getWindow().getGuiScaledWidth() + "x"
                        + minecraft.getWindow().getGuiScaledHeight() + " scale=" + minecraft.getWindow().getGuiScale());
                break;
            case "route":
                route(host, argument.trim());
                break;
            case "palette":
                palette(host, argument);
                break;
            case "qa":
                bridge(host, argument);
                break;
            case "bind":
                bind(argument);
                break;
            case "press-bind":
                pressBind(argument);
                break;
            case "quit":
                log("ok quit");
                minecraft.stop();
                break;
            default:
                bridge(host, step(command, argument));
                break;
        }
    }

    private void screenState(MinecraftUiHost host) {
        UiScreen screen = host.current();
        log("ok screen mc=" + screenName() + " react=" + (screen == null ? "none" : screen.getClass().getSimpleName()));
        if (screen instanceof ConsoleScreen console) {
            log("console route=" + console.route().format() + " place="
                    + (console.current() == null ? "none" : console.current().id()));
        }
    }






    private void mouse(MinecraftUiHost host, UiMouseEvent.Action action, String argument) {
        String[] xy = argument.trim().split("\\s+");
        UiScreen screen = host.current();
        boolean handled = screen != null && screen.mouse(new UiMouseEvent(action, Double.parseDouble(xy[0]),
                Double.parseDouble(xy[1]), UiKeys.MOUSE_LEFT, 0));
        log("ok " + action.name().toLowerCase(Locale.ROOT) + " " + argument + " handled=" + handled);
    }




    private void hand(Minecraft minecraft) {
        int maps = 0;
        for (int slot = 0; slot < minecraft.player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = minecraft.player.getInventory().getItem(slot);
            if (stack.getItem() == Items.FILLED_MAP) {
                maps += stack.getCount();
            }
        }
        ItemStack held = minecraft.player.getMainHandItem();
        log("ok hand " + held + " name=" + held.getHoverName().getString() + " maps=" + maps + " data="
                + held.get(DataComponents.CUSTOM_DATA) + " map=" + held.get(DataComponents.MAP_ID));
    }


    private void route(MinecraftUiHost host, String text) {
        Route route = Route.parse(text);
        if (host.current() instanceof ConsoleScreen console) {
            console.go(route);
            log("ok route " + console.route().format());
        } else {
            ConsoleScreen.open(route);
            log("ok route " + route.format() + " opened");
        }
    }

    private void palette(MinecraftUiHost host, String text) {
        if (host.current() instanceof ConsoleScreen console) {
            log((console.palette(text) ? "ok" : "FAIL") + " palette " + text);
        } else {
            log("FAIL palette: console not open");
        }
    }

    /** A command registered on the bridge, else the open place's own; {@code line} is the name and its words. */
    private void bridge(MinecraftUiHost host, String line) {
        String[] words = line.trim().split("\\s+");
        String[] args = new String[Math.max(0, words.length - 1)];
        System.arraycopy(words, 1, args, 0, args.length);
        QaTask started = Qa.run(words[0], args);
        if (started != null) {
            task = started;
            return;
        }
        if (host.current() instanceof ConsoleScreen console && console.current() != null) {
            String reply = console.current().qa(words[0], args);
            if (reply != null) {
                log(reply);
                return;
            }
        }
        log("FAIL unknown command " + words[0]);
    }

    private static String step(String command, String argument) {
        return argument.isEmpty() ? command : command + " " + argument;
    }

    private void click(MinecraftUiHost host, String argument) {
        String[] xy = argument.split("\\s+");
        double x = Double.parseDouble(xy[0]);
        double y = Double.parseDouble(xy[1]);
        int button = xy.length > 2 ? Integer.parseInt(xy[2]) : UiKeys.MOUSE_LEFT;
        UiScreen screen = host.current();
        if (screen == null) {
            log("FAIL click: no screen");
            return;
        }
        boolean pressed = screen.mouse(new UiMouseEvent(UiMouseEvent.Action.PRESS, x, y, button, 0));
        boolean released = screen.mouse(new UiMouseEvent(UiMouseEvent.Action.RELEASE, x, y, button, 0));
        log("ok click " + argument + " handled=" + pressed + "/" + released);
    }

    private void scroll(MinecraftUiHost host, String argument) {
        String[] parts = argument.split("\\s+");
        UiScreen screen = host.current();
        boolean handled = screen != null && screen.scroll(Double.parseDouble(parts[0]), Double.parseDouble(parts[1]),
                Double.parseDouble(parts[2]));
        log("ok scroll " + argument + " handled=" + handled);
    }

    /** {@code bind <name> <uiKey>}: binds React's mapping {@code key.react.<name>} to a key, as the controls screen does. */
    private void bind(String argument) {
        String[] parts = argument.trim().split("\\s+");
        KeyMapping mapping = mapping(parts[0]);
        if (mapping == null || parts.length < 2) {
            log("FAIL bind " + argument);
            return;
        }
        mapping.setKey(McInput.binding(Integer.parseInt(parts[1])));
        KeyMapping.resetMapping();
        log("ok bind " + parts[0] + " bound=" + ReactClient.boundKey(bindOf(parts[0])));
    }

    /** {@code press-bind <name>}: presses React's mapping the way the game does outside screens. */
    private void pressBind(String argument) {
        KeyMapping mapping = mapping(argument.trim());
        if (mapping == null) {
            log("FAIL press-bind " + argument);
            return;
        }
        KeyMapping.click(InputConstants.getKey(mapping.saveString()));
        log("ok press-bind " + argument.trim());
    }

    private static KeyMapping mapping(String name) {
        for (KeyMapping mapping : MinecraftClientPlatform.keyMappings()) {
            if (mapping.getName().equals("key.react." + name)) {
                return mapping;
            }
        }
        return null;
    }

    private static ClientKeyBind bindOf(String name) {
        for (ClientKeyBind bind : ClientKeyBind.values()) {
            if (bind.translationKey().equals("key.react." + name)) {
                return bind;
            }
        }
        return ClientKeyBind.CONSOLE;
    }

    private void key(MinecraftUiHost host, String argument) {
        String[] parts = argument.split("\\s+");
        int code = Integer.parseInt(parts[0]);
        int modifiers = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
        UiScreen screen = host.current();
        boolean handled = screen != null && screen.key(new UiKeyEvent(UiKeyEvent.Action.PRESS, code, 0, modifiers));
        if (screen != null) {
            screen.key(new UiKeyEvent(UiKeyEvent.Action.RELEASE, code, 0, modifiers));
        }
        log("ok key " + argument + " handled=" + handled);
    }

    private void type(MinecraftUiHost host, String text) {
        UiScreen screen = host.current();
        if (screen == null) {
            log("FAIL type: no screen");
            return;
        }
        text.codePoints().forEach((int codePoint) -> screen.character(codePoint, 0));
        log("ok type " + text);
    }

    private void shot(String name) {
        Path file = out.resolve(name + ".png");
        shooting = true;
        Screenshot.takeScreenshot(McCompat.mainTarget(), (NativeImage image) -> {
            try (NativeImage captured = image) {
                captured.writeToFile(file);
                log("ok shot " + file + " " + captured.getWidth() + "x" + captured.getHeight());
            } catch (IOException failure) {
                log("FAIL shot " + name + ": " + failure);
            } finally {
                shooting = false;
            }
        });
    }

    private static String screenName() {
        Object screen = McCompat.screen();
        return screen == null ? "none" : screen.getClass().getSimpleName();
    }

    private synchronized void log(String line) {
        LOGGER.info("[React QA] {}", line);
        try {
            Files.writeString(out.resolve("result.log"), System.currentTimeMillis() + " " + line + System.lineSeparator(),
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            LOGGER.warn("React QA could not write its log in {}", out);
        }
    }
}
