package art.arcane.react.mc.client;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.hud.HudEditScreen;
import art.arcane.react.client.hud.HudLayout;
import art.arcane.react.client.hud.HudPresets;
import art.arcane.react.client.hud.HudWidgetSpec;
import art.arcane.react.client.hud.MapPickerScreen;
import art.arcane.react.client.hud.HudWidgetType;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.screen.maps.MapsTab;
import art.arcane.react.client.screen.menu.MenuScreen;
import art.arcane.react.client.screen.menu.ScreenClient;
import art.arcane.react.client.screen.observe.HeatmapTab;
import art.arcane.react.client.screen.operate.OperateSweep;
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
 * {@code wait-world <s>}, {@code wait-ready <s>}, {@code console}, {@code hud-edit}, {@code settings}, {@code probe},
 * {@code theme <id>}, {@code style <id>}, {@code tab <id>}, {@code click <x> <y> [button]},
 * {@code scroll <x> <y> <amount>}, {@code key <glfw code> [mods]}, {@code type <text>}, {@code controls-sweep},
 * {@code profiler-cycle <runs>}, {@code pose controls|config|revert},
 * {@code heatmap-check}, {@code close}, {@code shot <name>}, {@code press|drag|release <x> <y>},
 * {@code gui-scale <n>}, {@code hud-layout <preset>}, {@code hud-size <key> <w> <h>}, {@code hud-select <key>},
 * {@code hud-add <type>}, {@code hud-pick-map <key>},
 * {@code map-pick search|category|open|first|grid|back|use|cancel|state [arg]},
 * {@code quit}. Coordinates are GUI units. The sweeps and poses need the console open and hold the script until
 * {@link OperateSweep} finishes.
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
    private OperateSweep sweep;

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
        McCompat.clearToasts();
        if (sweep != null) {
            sweep.pump();
            if (!sweep.done()) {
                return;
            }
            sweep = null;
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
            case "controls-sweep":
                if (host.current() instanceof ConsoleScreen console) {
                    sweep = OperateSweep.controls(console, this::log);
                    sweep.start();
                    log("ok controls-sweep started");
                } else {
                    log("FAIL controls-sweep: console not open");
                }
                break;
            case "profiler-cycle":
                if (host.current() instanceof ConsoleScreen console) {
                    sweep = OperateSweep.profiler(console, this::log, Integer.parseInt(argument.trim()));
                    sweep.start();
                    log("ok profiler-cycle started");
                } else {
                    log("FAIL profiler-cycle: console not open");
                }
                break;
            case "heatmap-check":
                if (host.current() instanceof ConsoleScreen console
                        && console.selected() instanceof HeatmapTab heatmap) {
                    log((heatmap.activeCells() > 0 ? "PASS" : "FAIL") + " heatmap " + heatmap.detailPath()
                            + " active chunks=" + heatmap.activeCells());
                } else {
                    log("FAIL heatmap-check: heatmap tab not open");
                }
                break;
            case "pose":
                if (host.current() instanceof ConsoleScreen console) {
                    sweep = OperateSweep.pose(console, this::log, argument.trim());
                    sweep.start();
                    log("ok pose " + argument);
                } else {
                    log("FAIL pose: console not open");
                }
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
            case "menu-press":
                menuPress(argument, false);
                break;
            case "menu-input":
                menuPress(argument, true);
                break;
            case "menu-role":
                menuRole(argument);
                break;
            case "menu-view":
                menuView(argument);
                break;
            case "menu-answer":
                menuAnswer(argument);
                break;
            case "hand":
                hand(minecraft);
                break;
            case "hud-state":
                hudState();
                break;
            case "maps":
                maps(host, argument);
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
            case "hud-layout":
                hudLayout(argument.trim());
                break;
            case "hud-size":
                hudSize(argument);
                break;
            case "hud-select":
                if (host.current() instanceof HudEditScreen edit) {
                    edit.select(argument.trim());
                    log("ok hud-select " + edit.selected());
                } else {
                    log("FAIL hud-select: editor not open");
                }
                break;
            case "hud-add":
                if (host.current() instanceof HudEditScreen edit) {
                    edit.add(HudWidgetType.byId(argument.trim()));
                    log("ok hud-add " + argument + " selected=" + edit.selected() + " screen=" + screenName());
                } else {
                    log("FAIL hud-add: editor not open");
                }
                break;
            case "map-pick":
                mapPick(host, argument);
                break;
            case "hud-pick-map":
                if (host.current() instanceof HudEditScreen edit) {
                    edit.pickMap(argument.trim(), false);
                    log("ok hud-pick-map " + argument + " screen=" + screenName());
                } else {
                    log("FAIL hud-pick-map: editor not open");
                }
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

    private void menuRole(String argument) {
        String[] parts = argument.trim().split("\\s+", 4);
        MenuScreen menu = ScreenClient.get().menu();
        String key = menu == null || parts.length < 3 ? null : menu.keyOf(parts[0], Integer.parseInt(parts[1]));
        if (key == null) {
            log("FAIL menu-role " + argument + ": no such tile");
            return;
        }
        boolean pressed = menu.press(key, parts[2], parts.length > 3 ? parts[3] : null);
        log((pressed ? "ok" : "FAIL") + " menu-role #" + menu.screenId() + " " + menu.view() + " " + key + " " + argument);
    }

    private void menuView(String argument) {
        String[] parts = argument.trim().split("\\s+");
        MenuScreen menu = ScreenClient.get().menu();
        boolean pressed = menu != null && menu.pressView(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
        log((pressed ? "ok" : "FAIL") + " menu-view " + argument);
    }

    private void menuAnswer(String argument) {
        MenuScreen menu = ScreenClient.get().menu();
        boolean answered = menu != null && menu.answer(!argument.trim().equals("no"));
        log((answered ? "ok" : "FAIL") + " menu-answer " + argument);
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
            case "search":
                maps.search(rest);
                break;
            case "category":
                maps.category(rest);
                break;
            case "open":
                ok = maps.select(rest);
                break;
            case "grid":
                maps.grid(Integer.parseInt(rest));
                break;
            case "create":
                ok = maps.createMap(false);
                break;
            case "inventory":
                ok = maps.createMap(true);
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

    private void mouse(MinecraftUiHost host, UiMouseEvent.Action action, String argument) {
        String[] xy = argument.trim().split("\\s+");
        UiScreen screen = host.current();
        boolean handled = screen != null && screen.mouse(new UiMouseEvent(action, Double.parseDouble(xy[0]),
                Double.parseDouble(xy[1]), UiKeys.MOUSE_LEFT, 0));
        log("ok " + action.name().toLowerCase(Locale.ROOT) + " " + argument + " handled=" + handled);
    }

    private void hudLayout(String name) {
        HudLayout preset = HudPresets.named(name);
        if (preset == null) {
            log("FAIL hud-layout " + name);
            return;
        }
        ReactClient.hud().applyLayout(preset);
        log("ok hud-layout " + name);
    }

    /** {@code <key> <width> <height>} in layout units; 0 follows the widget. */
    private void hudSize(String argument) {
        String[] parts = argument.trim().split("\\s+");
        HudLayout layout = ReactClient.hud().config().activeLayout();
        HudWidgetSpec spec = layout.widget(parts[0]);
        if (spec == null || parts.length < 3) {
            log("FAIL hud-size " + argument);
            return;
        }
        ReactClient.hud().applyLayout(layout.replaced(spec.placed(spec.placement().sized(Double.parseDouble(parts[1]),
                Double.parseDouble(parts[2])))));
        log("ok hud-size " + argument);
    }

    private void mapPick(MinecraftUiHost host, String argument) {
        String[] parts = argument.trim().split("\\s+", 2);
        String rest = parts.length > 1 ? parts[1] : "";
        if (!(host.current() instanceof MapPickerScreen picker)) {
            log("FAIL map-pick " + argument + ": picker not open, screen=" + screenName());
            return;
        }
        MapsTab maps = picker.tab();
        boolean ok = true;
        switch (parts[0]) {
            case "search":
                maps.search(rest);
                break;
            case "category":
                maps.category(rest);
                break;
            case "open":
                ok = maps.select(rest);
                break;
            case "grid":
                maps.grid(Integer.parseInt(rest));
                break;
            case "back":
                maps.back();
                break;
            case "first":
                ok = maps.openFirst();
                break;
            case "use":
                ok = maps.confirm();
                break;
            case "cancel":
                picker.cancel();
                break;
            case "state":
                break;
            default:
                ok = false;
                break;
        }
        log((ok ? "ok" : "FAIL") + " map-pick " + argument + " -> " + maps.summary());
    }

    private void hudState() {
        StringBuilder monitors = new StringBuilder();
        for (HudWidgetSpec spec : ReactClient.hud().config().activeLayout().widgets()) {
            if (spec.type() == HudWidgetType.MONITOR) {
                monitors.append(spec.key()).append('=').append(spec.placement().visible()).append(' ');
            }
        }
        log("ok hud-state visible=" + ReactClient.hud().visible() + " replaceVanilla=" + ReactClient.hud().config().replaceVanilla()
                + " monitors=" + monitors.toString().trim() + " monitorShown=" + ReactClient.hud().monitorShown());
        for (HudWidgetSpec spec : ReactClient.hud().config().activeLayout().widgets()) {
            log("hud-widget " + spec.key() + " source=" + spec.source() + " variant=" + spec.variant() + " "
                    + spec.placement());
        }
        for (HudFeed.Group group : ReactClient.feed().monitorGroups()) {
            log("monitor-group " + group.name() + " #" + Integer.toHexString(group.argb() & 0xFFFFFF) + " " + group.samplerIds());
        }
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
