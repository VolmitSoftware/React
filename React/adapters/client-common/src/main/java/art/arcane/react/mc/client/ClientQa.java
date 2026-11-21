package art.arcane.react.mc.client;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.screen.ConsoleScreen;
import art.arcane.react.client.settings.ClientSettingsScreen;
import art.arcane.react.client.ui.Style;
import art.arcane.react.client.ui.Theme;
import art.arcane.react.client.ui.Tokens;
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
 * {@code theme <id>}, {@code style <id>}, {@code close}, {@code shot <name>}, {@code quit}.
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
            case "close":
                host.close();
                McCompat.show(null);
                log("ok close");
                break;
            case "shot":
                shot(argument);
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
