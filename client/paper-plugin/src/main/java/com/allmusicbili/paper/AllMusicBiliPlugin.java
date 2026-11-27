package com.allmusicbili.paper;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

/**
 * Server-side counterpart of the AllMusicBili client mod.
 *
 * <p>The server only receives and stores each client's reported playback
 * position. It never downloads a video, never runs ffmpeg and never serves an
 * audio file; the client mod does all of that locally.</p>
 */
public final class AllMusicBiliPlugin extends JavaPlugin implements PluginMessageListener, Listener {
    public static final String CHANNEL = "allmusic_bili:progress";

    private final ProgressStore store = new ProgressStore();

    @Override
    public void onEnable() {
        getServer().getMessenger().registerIncomingPluginChannel(this, CHANNEL, this);
        // Registering as outgoing makes Paper advertise the channel to clients,
        // which lets Fabric's ClientPlayNetworking.canSend() return true.
        getServer().getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
        getCommand("allmusicbili").setExecutor(new ProgressCommand(this, store));
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("AllMusicBili enabled: tracking client-side Bilibili playback progress");
    }

    @Override
    public void onDisable() {
        getServer().getMessenger().unregisterIncomingPluginChannel(this, CHANNEL, this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, CHANNEL);
        store.clear();
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!CHANNEL.equals(channel)) return;
        if (!player.hasPermission("allmusicbili.use")) return;
        store.update(player.getUniqueId(), message);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        store.remove(event.getPlayer().getUniqueId());
    }

    public ProgressStore store() {
        return store;
    }
}
