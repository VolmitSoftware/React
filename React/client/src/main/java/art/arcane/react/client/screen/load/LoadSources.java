package art.arcane.react.client.screen.load;

import art.arcane.react.client.ReactClient;
import art.arcane.react.client.data.ApiClient;
import art.arcane.react.client.data.ClientSession;
import art.arcane.react.client.data.HudFeed;

import java.time.ZoneId;

/** Where LOAD reads from: the live client in game, a fixture server in tests. */
public record LoadSources(ApiClient api, HudFeed feed, ClientSession session, ZoneId zone) {
  public static LoadSources live() {
    return new LoadSources(ReactClient.api(), ReactClient.feed(), ReactClient.session(), ZoneId.systemDefault());
  }
}
