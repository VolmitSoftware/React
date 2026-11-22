package art.arcane.react.client.server;

import art.arcane.react.client.protocol.ClientCapabilities;
import art.arcane.react.client.protocol.ClientRole;
import art.arcane.react.client.protocol.FrameLimits;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One negotiated player. The HUD and monitor fields belong to the client service thread; role, mask and the request
 * bookkeeping are read by request threads too.
 */
final class ClientSession {
  final UUID id;
  final HudStream hud = new HudStream();
  final Semaphore requests = new Semaphore(FrameLimits.REQUESTS_PER_PLAYER);
  final Set<Integer> cancelled = ConcurrentHashMap.newKeySet();
  final AtomicLong bytes = new AtomicLong();
  final AtomicLong served = new AtomicLong();
  volatile String name;
  volatile ClientRole role;
  volatile int mask;
  boolean replaceVanilla;
  volatile Boolean monitorVisible;
  int monitorHash;
  List<String> monitorIds = List.of();

  ClientSession(UUID id, String name, int mask, ClientRole role) {
    this.id = id;
    this.name = name;
    this.mask = mask;
    this.role = role;
  }

  boolean has(int capability) {
    return ClientCapabilities.has(mask, capability);
  }
}
