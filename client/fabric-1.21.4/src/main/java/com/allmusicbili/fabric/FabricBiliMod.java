package com.allmusicbili.fabric;

import com.allmusicbili.BiliSync;
import com.allmusicbili.ui.ScreenHooks;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class FabricBiliMod implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("allmusic-bili");

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playC2S().register(ProgressPayload.ID, ProgressPayload.CODEC);

        BiliSync.init(FabricLoader.getInstance().getGameDir(), new FabricPlatform(LOGGER));
        ScreenHooks.setSoundScreenDetector(screen -> screen instanceof SoundOptionsScreen);
        LOGGER.info("[allmusic-bili] client initialized");

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ScreenHooks.tick();
            BiliSync sync = BiliSync.get();
            if (sync != null) {
                sync.tick();
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> ScreenHooks.onScreenInit(screen));
    }
}
