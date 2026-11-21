package art.arcane.react.client.hud;

import art.arcane.react.client.data.HudFeed;
import art.arcane.react.client.ui.ClientLook;
import art.arcane.react.client.ui.Tokens;

/** What a widget renders from in one frame. One instance is reused across frames. */
public final class HudFrame {
  private long nowMs;
  private ClientLook look = ClientLook.DEFAULT;
  private HudFeed feed;
  private HudPlacement placement;

  public HudFrame set(long now, HudFeed source, HudPlacement place) {
    nowMs = now;
    look = Tokens.current();
    feed = source;
    placement = place;
    return this;
  }

  public long nowMs() {
    return nowMs;
  }

  public ClientLook look() {
    return look;
  }

  public HudFeed feed() {
    return feed;
  }

  public HudPlacement placement() {
    return placement;
  }
}
