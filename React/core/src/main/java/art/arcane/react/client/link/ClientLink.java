package art.arcane.react.client.link;

import art.arcane.react.client.protocol.FrameLimits;

import java.util.UUID;

/**
 * The platform transport for {@code react:ui} payloads: plugin messages on Bukkit, an optional custom payload on mods.
 * Installed through {@link ClientLinks}; {@link #NONE} reaches no client.
 */
public interface ClientLink {
  ClientLink NONE = new ClientLink() {
    @Override
    public boolean open(UUID playerId) {
      return false;
    }

    @Override
    public void send(UUID playerId, byte[] payload) {
    }
  };

  /** True when the player's connection has the channel registered and can receive payloads now. */
  boolean open(UUID playerId);

  /** Sends one payload: a whole frame or a fragment of one. Payloads to one player arrive in call order. */
  void send(UUID playerId, byte[] payload);

  /** The largest payload this transport delivers to a client; larger frames are sent as fragments. */
  default int maxPayloadBytes() {
    return FrameLimits.MAX_S2C_PAYLOAD_BYTES;
  }
}
