package art.arcane.react.client.link;

import java.util.UUID;

/**
 * What a transport reports to the session layer. Calls may arrive on a network thread; the receiver moves work where
 * it belongs. Installed through {@link ClientLinks}; {@link #NONE} ignores everything.
 */
public interface ClientInbound {
  ClientInbound NONE = new ClientInbound() {
    @Override
    public void registered(UUID playerId) {
    }

    @Override
    public void received(UUID playerId, byte[] payload) {
    }

    @Override
    public void left(UUID playerId) {
    }
  };

  /** The player's connection can now receive {@code react:ui}; the server answers with {@code Offer}. */
  void registered(UUID playerId);

  /** One serverbound payload, a whole frame or a fragment, before any decoding or rate limiting. */
  void received(UUID playerId, byte[] payload);

  /** The player quit or unregistered the channel. */
  void left(UUID playerId);
}
