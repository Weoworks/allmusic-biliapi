package bili.progress;

import java.util.Locale;

/**
 * 单个玩家当前播放的 B 站音频进度。字段只由网络线程写入，读取时允许弱一致。
 */
public final class PlayerProgress {
    private final String playerName;
    private volatile String bvid = "";
    private volatile String title = "";
    private volatile String artist = "";
    private volatile String cover = "";
    private volatile String state = "";
    private volatile long positionMs;
    private volatile long durationMs;
    private volatile boolean playing;
    private volatile long updatedAt;

    PlayerProgress(String playerName) {
        this.playerName = playerName;
    }

    String playerName() {
        return playerName;
    }

    String key() {
        return playerName.toLowerCase(Locale.ROOT);
    }

    void update(String bvid, String title, String artist, String cover,
                long positionMs, long durationMs, boolean playing, String state) {
        this.bvid = clean(bvid);
        this.title = clean(title);
        this.artist = clean(artist);
        this.cover = clean(cover);
        this.state = clean(state);
        this.positionMs = Math.max(0L, positionMs);
        this.durationMs = Math.max(0L, durationMs);
        this.playing = playing;
        this.updatedAt = System.currentTimeMillis();
    }

    String line() {
        long age = Math.max(0L, (System.currentTimeMillis() - updatedAt) / 1000L);
        String status = playing ? "播放中" : "已暂停";
        String detail = state.isEmpty() ? status : status + "/" + state;
        return title + " - " + artist + " [" + bvid + "] "
                + formatTime(positionMs) + "/" + formatTime(durationMs)
                + " " + detail + " 更新于 " + age + "s 前";
    }

    private static String clean(String value) {
        if (value == null) return "";
        String cleaned = value.replaceAll("[\\p{C}]", "").trim();
        if (cleaned.length() > 120) {
            return cleaned.substring(0, 120) + "...";
        }
        return cleaned;
    }

    private static String formatTime(long millis) {
        if (millis <= 0) return "0:00";
        long totalSeconds = millis / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return hours + ":" + two(minutes) + ":" + two(seconds);
        }
        return minutes + ":" + two(seconds);
    }

    private static String two(long value) {
        return value < 10 ? "0" + value : Long.toString(value);
    }
}
