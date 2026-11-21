package art.arcane.react.client;

import art.arcane.react.client.protocol.FrameLimits;

/** The client end of {@code react:ui}. */
public interface ClientTransport {
  ClientTransport NONE = new ClientTransport() {
    @Override
    public boolean open() {
      return false;
    }

    @Override
    public void send(byte[] payload) {
    }
  };

  /** True when connected to a server that registered the channel. */
  boolean open();

  /** Sends one payload, a whole frame or a fragment. */
  void send(byte[] payload);

  default int maxPayloadBytes() {
    return FrameLimits.MAX_C2S_PAYLOAD_BYTES;
  }
}
