package art.arcane.react.mod.network;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Where loader channel code hands clientbound {@code react:ui} payloads. The client entry point sets the handler; on a
 * dedicated server it stays a no-op, so shared channel code reaches the client without naming a client class.
 */
public final class UiClientInbound {
    private static volatile Consumer<byte[]> handler = (byte[] payload) -> {
    };

    private UiClientInbound() {
    }

    public static void handler(Consumer<byte[]> receiver) {
        handler = Objects.requireNonNull(receiver, "receiver");
    }

    public static void accept(byte[] payload) {
        handler.accept(payload);
    }
}
