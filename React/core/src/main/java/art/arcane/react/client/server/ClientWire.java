package art.arcane.react.client.server;

import art.arcane.react.client.link.ClientLink;
import art.arcane.react.client.protocol.ClientFrame;
import art.arcane.react.client.protocol.ClientProtocolException;
import art.arcane.react.client.protocol.FrameCodec;
import art.arcane.react.client.protocol.FrameFragments;
import art.arcane.react.client.protocol.FrameLimits;
import art.arcane.react.client.protocol.FrameRateLimiter;
import art.arcane.react.client.protocol.ServerFrame;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Bytes in and out of {@code react:ui} for every player: inbound rate limits, fragment assembly and decoding, outbound
 * encoding and fragmentation. Thread-safe; one player's outbound payloads never interleave.
 */
final class ClientWire {
  /** What an inbound payload became. */
  interface Inbound {
    void frame(UUID playerId, ClientFrame frame);

    /** Three violations inside the window; the session is dropped. */
    void violated(UUID playerId, String summary);
  }

  private final Supplier<ClientLink> link;
  private final LongSupplier clock;
  private final FrameFragments fragments = new FrameFragments();
  private final Map<UUID, FrameRateLimiter> limiters = new ConcurrentHashMap<>();
  private final Map<UUID, FrameFragments.Assembler> assemblers = new ConcurrentHashMap<>();
  private final Map<UUID, Object> outbound = new ConcurrentHashMap<>();

  ClientWire(Supplier<ClientLink> link, LongSupplier clock) {
    this.link = Objects.requireNonNull(link, "link");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  void receive(UUID playerId, byte[] payload, Inbound inbound) {
    FrameRateLimiter limiter = limiters.computeIfAbsent(playerId, (UUID ignored) -> new FrameRateLimiter());
    long now = clock.getAsLong();
    FrameRateLimiter.Verdict verdict = limiter.admit(now, payload.length);
    if (verdict != FrameRateLimiter.Verdict.ACCEPT) {
      refuse(playerId, limiter, verdict, inbound);
      return;
    }
    FrameFragments.Assembler assembler = assemblers.computeIfAbsent(playerId,
        (UUID ignored) -> new FrameFragments.Assembler(FrameLimits.MAX_C2S_FRAME_BYTES));
    ClientFrame frame;
    try {
      byte[] whole;
      synchronized (assembler) {
        whole = assembler.accept(payload);
      }
      if (whole == null) {
        return;
      }
      frame = FrameCodec.decodeClient(whole);
    } catch (ClientProtocolException exception) {
      refuse(playerId, limiter, limiter.violation(now, exception.getMessage()), inbound);
      return;
    }
    inbound.frame(playerId, frame);
  }

  /** Encodes and sends {@code frame}; the payload bytes written, or -1 when the channel is closed or the send failed. */
  int send(UUID playerId, ServerFrame frame) {
    ClientLink active = link.get();
    if (!active.open(playerId)) {
      return -1;
    }
    try {
      return deliver(active, playerId, FrameCodec.encode(frame));
    } catch (ClientProtocolException | RuntimeException exception) {
      return -1;
    }
  }

  /** True when an encoded frame of {@code frameBytes} fits in the fragments the bound transport allows. */
  boolean fits(int frameBytes) {
    return FrameFragments.fits(frameBytes, link.get().maxPayloadBytes());
  }

  void forget(UUID playerId) {
    limiters.remove(playerId);
    assemblers.remove(playerId);
    outbound.remove(playerId);
  }

  void clear() {
    limiters.clear();
    assemblers.clear();
    outbound.clear();
  }

  private int deliver(ClientLink active, UUID playerId, byte[] frame) throws ClientProtocolException {
    List<byte[]> payloads = fragments.split(frame, active.maxPayloadBytes());
    int written = 0;
    synchronized (outbound.computeIfAbsent(playerId, (UUID ignored) -> new Object())) {
      for (byte[] payload : payloads) {
        active.send(playerId, payload);
        written += payload.length;
      }
    }
    return written;
  }

  private void refuse(UUID playerId, FrameRateLimiter limiter, FrameRateLimiter.Verdict verdict, Inbound inbound) {
    if (verdict == FrameRateLimiter.Verdict.RESET) {
      String summary = limiter.summary();
      forget(playerId);
      inbound.violated(playerId, summary);
    }
  }
}
