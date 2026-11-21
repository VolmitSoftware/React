package art.arcane.react.client;

import art.arcane.react.client.ui.UiHost;
import art.arcane.react.client.ui.UiSurfaces;

/** What a loader supplies to {@link ReactClient#init}. */
public interface ClientPlatform {
  UiHost host();

  ClientTransport transport();

  UiSurfaces surfaces();

  /** Registers {@code bind} with the game; called during {@link ReactClient#init}. */
  ClientKey registerKey(ClientKeyBind bind);

  /** "fabric", "forge" or "neoforge". */
  String loader();

  String minecraftVersion();

  void warn(String message);
}
