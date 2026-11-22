package art.arcane.react.client.screen.controls;

import art.arcane.react.client.data.OperateApi;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.screen.PlaceHost;
import art.arcane.react.client.screen.Route;
import art.arcane.react.client.ui.ButtonWeight;

/** What {@link ControlsPlace} offers the views it hosts. */
interface ControlsHost {
  PlaceHost shell();

  OperateApi api();

  MenuSession menu();

  ClientRole role();

  Undo undo();

  /** Goes to {@code route}; a route inside CONTROLS keeps the console where it is. */
  void go(Route route);

  /**
   * Follows {@code request}: the slip prints {@code verb} until the answer, then {@code ok} or {@code failed} runs and
   * a refusal prints the server's reason.
   */
  void track(Request request, String verb, Runnable ok, Runnable failed);

  /** The modal sheet for destructive acts, focus starting on Cancel. */
  void sheet(String title, String body, String action, ButtonWeight weight, Runnable confirmed);

  /** Sends a command as the player, such as {@code react config monitor}; false when not connected. */
  boolean command(String commandWithoutSlash);
}
