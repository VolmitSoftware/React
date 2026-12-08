package art.arcane.react.client.server.maps;

import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.FrameLimits;

import java.util.UUID;
import java.util.function.IntSupplier;

/**
 * Serves the map frames of sessions that negotiated {@code ClientCapabilities.MAPS}: {@code MapList}, {@code MapOpen},
 * {@code MapClose} and {@code MapInput}. Renderers draw into per-session virtual targets, never into map items.
 */
public interface ClientMapsHandler {
  ClientMapsHandler NONE = new ClientMapsHandler() {
    @Override
    public void received(UUID playerId, ClientFrame frame, ClientMapsSink sink) {
    }

    @Override
    public void left(UUID playerId) {
    }

    @Override
    public void stop() {
    }
  };

  /** The handler over the running map runtime, ticking on the platform's global scheduler while views are open. */
  static ClientMapsHandler create() {
    return create(() -> FrameLimits.MAP_BYTES_PER_SECOND);
  }

  /** As {@link #create()}, with each player's map frames held to {@code bytesPerSecond}, read on every tick. */
  static ClientMapsHandler create(IntSupplier bytesPerSecond) {
    return ClientMapService.platform(bytesPerSecond);
  }

  /** One map frame of the player's session; other frame types are ignored. Any thread. */
  void received(UUID playerId, ClientFrame frame, ClientMapsSink sink);

  default void received(UUID playerId, ClientFrame frame, boolean projections, ClientMapsSink sink) {
    received(playerId, frame, sink);
  }

  /** The session ended: every view of the player closes without a {@code MapClosed}. */
  void left(UUID playerId);

  /** Closes every view of every player. */
  void stop();
}
