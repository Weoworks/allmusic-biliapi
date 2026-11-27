package com.allmusicbili.fabric;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.nio.charset.StandardCharsets;

public record ProgressPayload(String json) implements CustomPacketPayload {
    public static final Type<ProgressPayload> ID =
            new Type<>(ResourceLocation.fromNamespaceAndPath("allmusic_bili", "progress"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ProgressPayload> CODEC = StreamCodec.of(
            (buf, value) -> {
                byte[] bytes = value.json.getBytes(StandardCharsets.UTF_8);
                if (bytes.length > 32767) {
                    throw new IllegalArgumentException("progress payload too large");
                }
                buf.writeBytes(bytes);
            },
            buf -> {
                int length = buf.readableBytes();
                if (length > 32767) {
                    throw new IllegalArgumentException("progress payload too large");
                }
                byte[] bytes = new byte[length];
                buf.readBytes(bytes);
                return new ProgressPayload(new String(bytes, StandardCharsets.UTF_8));
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
