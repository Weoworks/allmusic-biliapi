package com.allmusicbili;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ClientConfig {
    public int cacheDays = 3;
    public int mp3Bitrate = 192;
    public int maxDownloadMb = 80;
    public boolean syncToServer = true;
    public boolean subtitles = true;
    public int progressIntervalMs = 1000;
    public String bilibiliCookie = "";
    public String userAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    public static ClientConfig load(Path file) {
        ClientConfig cfg = new ClientConfig();
        try {
            if (!Files.exists(file)) {
                cfg.save(file);
                return cfg;
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            cfg.cacheDays = intVal(o, "cacheDays", cfg.cacheDays);
            cfg.mp3Bitrate = intVal(o, "mp3Bitrate", cfg.mp3Bitrate);
            cfg.maxDownloadMb = intVal(o, "maxDownloadMb", cfg.maxDownloadMb);
            cfg.syncToServer = boolVal(o, "syncToServer", cfg.syncToServer);
            cfg.subtitles = boolVal(o, "subtitles", cfg.subtitles);
            cfg.progressIntervalMs = intVal(o, "progressIntervalMs", cfg.progressIntervalMs);
            cfg.bilibiliCookie = strVal(o, "bilibiliCookie", cfg.bilibiliCookie);
            cfg.userAgent = strVal(o, "userAgent", cfg.userAgent);
        } catch (Exception e) {
            System.err.println("[allmusic-bili] config load failed: " + e);
        }
        if (cfg.cacheDays < 1) cfg.cacheDays = 1;
        if (cfg.mp3Bitrate < 64) cfg.mp3Bitrate = 64;
        if (cfg.mp3Bitrate > 320) cfg.mp3Bitrate = 320;
        if (cfg.maxDownloadMb < 8) cfg.maxDownloadMb = 8;
        if (cfg.progressIntervalMs < 500) cfg.progressIntervalMs = 500;
        return cfg;
    }

    public void save(Path file) {
        try {
            Path parent = file.getParent();
            if (parent != null) Files.createDirectories(parent);
            JsonObject o = new JsonObject();
            o.addProperty("cacheDays", cacheDays);
            o.addProperty("mp3Bitrate", mp3Bitrate);
            o.addProperty("maxDownloadMb", maxDownloadMb);
            o.addProperty("syncToServer", syncToServer);
            o.addProperty("subtitles", subtitles);
            o.addProperty("progressIntervalMs", progressIntervalMs);
            o.addProperty("bilibiliCookie", bilibiliCookie);
            o.addProperty("userAgent", userAgent);
            Files.writeString(file, o.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[allmusic-bili] config save failed: " + e);
        }
    }

    private static int intVal(JsonObject o, String key, int def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsInt() : def;
    }

    private static boolean boolVal(JsonObject o, String key, boolean def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsBoolean() : def;
    }

    private static String strVal(JsonObject o, String key, String def) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : def;
    }
}
