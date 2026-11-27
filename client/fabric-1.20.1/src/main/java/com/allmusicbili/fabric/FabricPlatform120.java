package com.allmusicbili.fabric;

import com.allmusicbili.Platform;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

import java.nio.charset.StandardCharsets;

public final class FabricPlatform120 implements Platform {
    private static final ResourceLocation CHANNEL = new ResourceLocation("allmusic_bili", "progress");

    private final Logger logger;

    public FabricPlatform120(Logger logger) {
        this.logger = logger;
    }

    @Override
    public void log(String message) {
        logger.info(message);
    }

    @Override
    public void actionBar(String message) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(Component.literal(message), true);
            }
        });
    }

    @Override
    public void runOnClientThread(Runnable task) {
        Minecraft.getInstance().execute(task);
    }

    @Override
    public void sendProgress(String json) {
        Minecraft.getInstance().execute(() -> {
            try {
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                buf.writeBytes(json.getBytes(StandardCharsets.UTF_8));
                // The networking stack owns the buffer after send; releasing it
                // here would invalidate the payload before it is encoded.
                ClientPlayNetworking.send(CHANNEL, buf);
            } catch (Throwable e) {
                logger.debug("[allmusic-bili] progress packet skipped: {}", e.toString());
            }
        });
    }
}
