package com.allmusicbili.paper;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Thread-safe per-player progress store fed by the client mod. */
public final class ProgressStore {
    private final Map<UUID, Progress> byPlayer = new ConcurrentHashMap<>();

    public void update(UUID player, byte[] payload) {
        if (payload == null || payload.length == 0 || payload.length > 32767) return;
        try {
            String text = decode(payload);
            JsonObject json = JsonParser.parseString(text).getAsJsonObject();
            Progress p = new Progress(
                    string(json, "bvid"),
                    string(json, "title"),
                    string(json, "artist"),
                    string(json, "cover"),
                    number(json, "positionMs"),
                    number(json, "durationMs"),
                    bool(json, "playing"),
                    string(json, "state"),
                    System.currentTimeMillis()
            );
            byPlayer.put(player, p);
        } catch (RuntimeException ignored) {
            // A malformed packet must never break the server tick.
        }
    }

    public Progress get(UUID player) {
        return byPlayer.get(player);
    }

    public Collection<Map.Entry<UUID, Progress>> all() {
        return byPlayer.entrySet();
    }

    public void remove(UUID player) {
        byPlayer.remove(player);
    }

    public void clear() {
        byPlayer.clear();
    }

    /**
     * 新客户端发送裸 UTF-8 JSON；旧客户端使用 FriendlyByteBuf.writeUtf，
     * 前面带 VarInt 长度，这里两种都接受。
     */
    private static String decode(byte[] payload) {
        String direct = new String(payload, StandardCharsets.UTF_8).trim();
        if (direct.startsWith("{")) return direct;
        int value = 0;
        int shift = 0;
        for (int i = 0; i < Math.min(5, payload.length); i++) {
            int b = payload[i] & 0xFF;
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                int offset = i + 1;
                if (value <= payload.length - offset) {
                    String nested = new String(payload, offset, value, StandardCharsets.UTF_8).trim();
                    if (nested.startsWith("{")) return nested;
                }
                break;
            }
            shift += 7;
        }
        return direct;
    }

    private static String string(JsonObject json, String name) {
        return json.has(name) && !json.get(name).isJsonNull() ? json.get(name).getAsString() : "";
    }

    private static long number(JsonObject json, String name) {
        try {
            return json.has(name) && !json.get(name).isJsonNull() ? json.get(name).getAsLong() : 0L;
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private static boolean bool(JsonObject json, String name) {
        try {
            return json.has(name) && !json.get(name).isJsonNull() && json.get(name).getAsBoolean();
        } catch (RuntimeException e) {
            return false;
        }
    }
}
