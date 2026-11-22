package art.arcane.react.mc.client;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.maps.MapsTab;
import art.arcane.react.client.screen.menu.MenuScreen;
import art.arcane.react.client.screen.menu.ScreenClient;
import art.arcane.react.client.settings.ClientSettingsScreen;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
import art.arcane.react.client.ui.UiKeyEvent;
import art.arcane.react.client.ui.UiKeys;
import art.arcane.react.client.ui.UiMouseEvent;
import art.arcane.react.client.ui.UiScreen;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.sounds.SoundSource;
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
 * {@code wait-world <s>}, {@code wait-ready <s>}, {@code console}, {@code hud-edit}, {@code settings}, {@code probe},
 * {@code theme <id>}, {@code style <id>}, {@code tab <id>}, {@code click <x> <y> [button]},
 * {@code scroll <x> <y> <amount>}, {@code key <glfw code> [mods]}, {@code type <text>}, {@code cmd <command>},
 * {@code screen}, {@code menu-press <key> <action>}, {@code menu-input <key> <action> <text>},
 * {@code menu-view <row> <col>}, {@code maps <op> [arg]}, {@code close}, {@code shot <name>}, {@code quit}. Coordinates are GUI units.
 */
final class ClientQa {
    private static final Logger LOGGER = LoggerFactory.getLogger("React");

    private final List<String> steps;
    private final Path out;
    private int next;
    private long waitUntil;
    private String waitFor;
    private boolean quieted;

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
        }
        if (!waiting(minecraft)) {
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
            case "settings":
                ClientSettingsScreen.open();
                log("ok settings screen=" + screenName());
                break;
            case "theme":
                Tokens.theme(Theme.byId(argument));
                log("ok theme " + Tokens.current().theme().id());
                break;
            case "style":
                Tokens.style(Style.byId(argument));
                log("ok style " + Tokens.current().style().id());
                break;
            case "tab":
                tab(host, argument);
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
            case "screen":
                screenState(host);
                break;
            case "menu-press":
                menuPress(argument, false);
                break;
            case "menu-input":
                menuPress(argument, true);
                break;
            case "menu-view":
                menuView(argument);
                break;
            case "maps":
                maps(host, argument);
                break;
            case "quit":
                log("ok quit");
                minecraft.stop();
                break;
            default:
                log("FAIL unknown command " + command);
                break;
        }
    }

    private void screenState(MinecraftUiHost host) {
        UiScreen screen = host.current();
        log("ok screen mc=" + screenName() + " react=" + (screen == null ? "none" : screen.getClass().getSimpleName()));
        if (screen instanceof MenuScreen menu) {
            for (String line : menu.summary()) {
                log("menu " + line);
            }
        } else if (screen instanceof ConsoleScreen console) {
            log("console tab=" + (console.selected() == null ? "none" : console.selected().id()));
        }
    }

    private void menuPress(String argument, boolean typed) {
        String[] parts = argument.trim().split("\\s+", 3);
        MenuScreen menu = ScreenClient.get().menu();
        if (menu == null || parts.length < 2) {
            log("FAIL menu-press: no menu");
            return;
        }
        String text = typed && parts.length > 2 ? parts[2] : null;
        boolean pressed = menu.press(parts[0], parts[1], text);
        log((pressed ? "ok" : "FAIL") + " menu-press #" + menu.screenId() + " " + menu.view() + " " + argument);
    }

    private void menuView(String argument) {
        String[] parts = argument.trim().split("\\s+");
        MenuScreen menu = ScreenClient.get().menu();
        boolean pressed = menu != null && menu.pressView(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        log((pressed ? "ok" : "FAIL") + " menu-view " + argument);
    }

    private void maps(MinecraftUiHost host, String argument) {
        String[] parts = argument.trim().split("\\s+", 2);
        String rest = parts.length > 1 ? parts[1] : "";
        if (!(host.current() instanceof ConsoleScreen console) || !(console.selected() instanceof MapsTab maps)) {
            log("FAIL maps " + argument + ": maps tab not open");
            return;
        }
        boolean ok = true;
        switch (parts[0]) {
            case "open":
                ok = maps.select(rest);
                break;
            case "create":
                ok = maps.createMap(false);
                break;
            case "back":
                maps.back();
                break;
            case "state":
                break;
            default:
                ok = false;
                break;
        }
        log((ok ? "ok" : "FAIL") + " maps " + argument + " -> " + maps.summary());
    }

    private void tab(MinecraftUiHost host, String id) {
        UiScreen screen = host.current();
        if (screen instanceof ConsoleScreen console) {
            console.open(id, null);
            log("ok tab " + (console.selected() == null ? "none" : console.selected().id()));
        } else {
            log("FAIL tab " + id + ": console not open");
        }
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
        try (NativeImage captured = Screenshot.takeScreenshot(McCompat.mainTarget())) {
            captured.writeToFile(file);
            log("ok shot " + file + " " + captured.getWidth() + "x" + captured.getHeight());
        } catch (IOException failure) {
            log("FAIL shot " + name + ": " + failure);
        }
    }

    private static String screenName() {
        Object screen = McCompat.screen();
        return screen == null ? "none" : screen.getClass().getSimpleName();
    }

    private void log(String line) {
        LOGGER.info("[React QA] {}", line);
        try {
            Files.writeString(out.resolve("result.log"), System.currentTimeMillis() + " " + line + System.lineSeparator(),
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException ignored) {
            LOGGER.warn("React QA could not write its log in {}", out);
        }
    }
}
