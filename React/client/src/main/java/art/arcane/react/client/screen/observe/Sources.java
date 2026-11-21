package art.arcane.react.client.screen.observe;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ApiClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.data.HudFeed;

/** Where an observe tab reads from: the live client in game, fixtures in tests. */
public record Sources(ApiClient api, HudFeed feed, ClientSession session) {
  public static Sources live() {
    return new Sources(ReactClient.api(), ReactClient.feed(), ReactClient.session());
  }
}
