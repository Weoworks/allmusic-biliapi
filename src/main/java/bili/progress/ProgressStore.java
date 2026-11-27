package bili.progress;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端上报的进度缓存。线程安全，按玩家名（忽略大小写）索引。
 */
public final class ProgressStore {
    private static final int MAX_PAYLOAD = 32767;
    private static final String BV_PATTERN = "BV[A-Za-z0-9]{10}";

    private final Map<String, PlayerProgress> byPlayer = new ConcurrentHashMap<>();

    void update(String playerName, byte[] payload) {
        if (!ProgressBridge.isTracking()) return;
        if (playerName == null || playerName.isEmpty()) return;
        if (payload == null || payload.length == 0 || payload.length > MAX_PAYLOAD) return;

        String json = decode(payload);
        if (json == null || json.isEmpty()) return;
        try {
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            String bvid = string(object, "bvid");
            if (!bvid.matches(BV_PATTERN)) return;
            String title = string(object, "title");
            if (title.isEmpty()) title = bvid;
            String artist = string(object, "artist");
            String cover = string(object, "cover");
            long positionMs = number(object, "positionMs");
            long durationMs = number(object, "durationMs");
            boolean playing = bool(object, "playing");
            String state = string(object, "state");

            PlayerProgress progress = byPlayer.computeIfAbsent(
                    playerName.toLowerCase(Locale.ROOT), key -> new PlayerProgress(playerName));
            progress.update(bvid, title, artist, cover, positionMs, durationMs, playing, state);
        } catch (RuntimeException e) {
            ProgressBridge.debug("忽略无法解析的进度包：" + e.getMessage());
        }
    }

    PlayerProgress get(String playerName) {
        if (playerName == null) return null;
        return byPlayer.get(playerName.toLowerCase(Locale.ROOT));
    }

    Collection<PlayerProgress> all() {
        return new ArrayList<>(byPlayer.values());
    }

    void remove(String playerName) {
        if (playerName == null) return;
        byPlayer.remove(playerName.toLowerCase(Locale.ROOT));
    }

    void clear() {
        byPlayer.clear();
    }

    /**
     * 新客户端发送裸 UTF-8 JSON；旧客户端使用 FriendlyByteBuf.writeUtf，
     * 前面带 VarInt 长度，这里两种都接受。
     */
    static String decode(byte[] payload) {
        String direct = new String(payload, StandardCharsets.UTF_8).trim();
        if (direct.startsWith("{")) return direct;

        int[] header = readVarInt(payload);
        if (header != null) {
            int length = header[0];
            int offset = header[1];
            if (length >= 0 && length <= payload.length - offset) {
                String nested = new String(payload, offset, length, StandardCharsets.UTF_8).trim();
                if (nested.startsWith("{")) return nested;
            }
        }
        return direct;
    }

    private static int[] readVarInt(byte[] data) {
        int value = 0;
        int shift = 0;
        for (int i = 0; i < Math.min(5, data.length); i++) {
            int b = data[i] & 0xFF;
            value |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) {
                return new int[]{value, i + 1};
            }
            shift += 7;
        }
        return null;
    }

    private static String string(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) return "";
        try {
            return object.get(key).getAsString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static long number(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) return 0L;
        try {
            return object.get(key).getAsLong();
        } catch (RuntimeException e) {
            return 0L;
        }
    }

    private static boolean bool(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) return false;
        try {
            return object.get(key).getAsBoolean();
        } catch (RuntimeException e) {
            return false;
        }
    }
}
