package art.arcane.react.mod.network;

import art.arcane.react.client.link.ClientLink;

import java.util.UUID;

/** The {@code react:ui} transport on mod servers, integrated ones included. */
public final class ModClientLink implements ClientLink {
    public static final ModClientLink LINK = new ModClientLink();

    private ModClientLink() {
    }

    /** Binds the transport and starts listening; called when the React runtime starts. */
    public void start() {
    }

    /** Unbinds the transport and forgets every connection; called when the React runtime stops. */
    public void stop() {
    }

    @Override
    public boolean open(UUID playerId) {
        return false;
    }

    @Override
    public void send(UUID playerId, byte[] payload) {
    }
}
