package art.arcane.react.client.screen;

/** How one console tab sends the player to another. */
@FunctionalInterface
public interface ConsoleNavigator {
  /** Selects tab {@code tabId} and hands it {@code argument} through {@link ConsoleTab#focus}; null for none. */
  void open(String tabId, String argument);
}
