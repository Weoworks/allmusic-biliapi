package com.allmusicbili.fabric;

import com.allmusicbili.Platform;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;

public final class FabricPlatform implements Platform {
    private final Logger logger;

    public FabricPlatform(Logger logger) {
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
                // Send directly: the Paper plugin receives vanilla custom payloads
                // even when it does not advertise the channel back to the client.
                ClientPlayNetworking.send(new ProgressPayload(json));
            } catch (Throwable e) {
                logger.debug("[allmusic-bili] progress packet skipped: {}", e.toString());
            }
        });
    }
}