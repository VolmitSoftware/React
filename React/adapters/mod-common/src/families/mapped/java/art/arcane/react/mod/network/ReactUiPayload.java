package art.arcane.react.mod.network;

import art.arcane.react.client.protocol.ClientProtocol;
import art.arcane.react.client.protocol.FrameLimits;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/** One raw {@code react:ui} payload, the same bytes a Bukkit plugin message carries. */
public record ReactUiPayload(byte[] data) implements CustomPacketPayload {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(ClientProtocol.NAMESPACE, ClientProtocol.PATH);
    public static final Type<ReactUiPayload> TYPE = new Type<>(ID);
    public static final StreamCodec<FriendlyByteBuf, ReactUiPayload> CLIENTBOUND_CODEC = codec(FrameLimits.MAX_S2C_PAYLOAD_BYTES);
    public static final StreamCodec<FriendlyByteBuf, ReactUiPayload> SERVERBOUND_CODEC = codec(FrameLimits.MAX_C2S_PAYLOAD_BYTES);

    public ReactUiPayload {
        Objects.requireNonNull(data, "data");
    }

    @Override
    public Type<ReactUiPayload> type() {
        return TYPE;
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

    private static StreamCodec<FriendlyByteBuf, ReactUiPayload> codec(int maxBytes) {
        return CustomPacketPayload.codec((ReactUiPayload payload, FriendlyByteBuf buffer) -> buffer.writeBytes(payload.data()),
                (FriendlyByteBuf buffer) -> read(buffer, maxBytes));
    }
}
