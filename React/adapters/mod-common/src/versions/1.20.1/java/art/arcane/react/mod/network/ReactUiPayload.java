package art.arcane.react.mod.network;

import art.arcane.react.client.protocol.ClientProtocol;
import art.arcane.react.client.protocol.FrameLimits;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/** One raw {@code react:ui} payload; 1.20.1 channels carry plain buffers, not payload types. */
public record ReactUiPayload(byte[] data) {
    public static final ResourceLocation ID = new ResourceLocation(ClientProtocol.NAMESPACE, ClientProtocol.PATH);

    public ReactUiPayload {
        Objects.requireNonNull(data, "data");
    }

    public FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
    }

    public static ReactUiPayload readClientbound(FriendlyByteBuf buffer) {
        return read(buffer, FrameLimits.MAX_S2C_PAYLOAD_BYTES);
    }

    public static ReactUiPayload readServerbound(FriendlyByteBuf buffer) {
        return read(buffer, FrameLimits.MAX_C2S_PAYLOAD_BYTES);
    }

    /** Reads the rest of the buffer as one payload, refusing payloads over {@code maxBytes}. */
    public static ReactUiPayload read(FriendlyByteBuf buffer, int maxBytes) {
        int length = buffer.readableBytes();
        if (length > maxBytes) {
            throw new IllegalArgumentException(ClientProtocol.CHANNEL + " payload of " + length + " bytes exceeds " + maxBytes);
        }
        byte[] bytes = new byte[length];
        buffer.readBytes(bytes);
        return new ReactUiPayload(bytes);
    }
}
