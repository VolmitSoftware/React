package art.arcane.react.client.qa;

import art.arcane.react.client.ui.UiScreen;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The bridge between the platform's scripted client run and the checks each area registers. The platform attaches
 * its log and current screen once; areas {@link #register} their commands from their {@code install()}. Nothing runs
 * unless a script asks.
 */
public final class Qa {
  private static final Map<String, QaCommand> COMMANDS = new ConcurrentHashMap<>();
  private static volatile Consumer<String> log = (String line) -> {
  };
  private static volatile Supplier<UiScreen> screen = () -> null;

  private Qa() {
  }

  /** Registers {@code command} under {@code name}; a second registration of the name replaces the first. */
  public static void register(String name, QaCommand command) {
    COMMANDS.put(name, command);
  }

  /** Runs command {@code name}; null when no area registered it. */
  public static QaTask run(String name, String[] args) {
    QaCommand command = COMMANDS.get(name);
    return command == null ? null : command.run(args);
  }

  /** The registered command names, sorted. */
  public static Iterable<String> names() {
    return new TreeMap<>(COMMANDS).keySet();
  }

  /** Called by the platform's runner with its log and the React screen on display. */
  public static void attach(Consumer<String> sink, Supplier<UiScreen> current) {
    log = sink;
    screen = current;
  }

  public static void log(String line) {
    log.accept(line);
  }

  /** The React screen on display, or null. */
  public static UiScreen screen() {
    return screen.get();
  }
}
