package art.arcane.react.platform;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.Locale;
import java.util.UUID;

/**
 * Opaque handle to an online player. {@link #handle()} is the platform's own player object and is only meaningful
 * to the platform module that produced it.
 */
public interface ReactPlayer {
  UUID id();

  String name();

  Locale locale();

  boolean hasPermission(String node);

  void sendMessage(String message);

  /** Whether the player sits at the server's own computer: the single player, a LAN host, or a connection over loopback. */
  boolean nearby();

  Object handle();

  static boolean atLoopback(SocketAddress address) {
    return address instanceof InetSocketAddress remote && remote.getAddress() != null && remote.getAddress().isLoopbackAddress();
  }
}
