package com.allmusicbili.paper;

/**
 * One client's last reported Bilibili playback state. Everything here is
 * reported by the client mod; the server never downloads or transcodes media.
 */
public final class Progress {
    public final String bvid;
    public final String title;
    public final String artist;
    public final String cover;
    public final long positionMs;
    public final long durationMs;
    public final boolean playing;
    public final String state;
    public final long updatedAt;

    public Progress(String bvid, String title, String artist, String cover,
                    long positionMs, long durationMs, boolean playing, String state, long updatedAt) {
        this.bvid = bvid == null ? "" : bvid;
        this.title = title == null ? "" : title;
        this.artist = artist == null ? "" : artist;
        this.cover = cover == null ? "" : cover;
        this.positionMs = Math.max(0L, positionMs);
        this.durationMs = Math.max(0L, durationMs);
        this.playing = playing;
        this.state = state == null ? "" : state;
        this.updatedAt = updatedAt;
    }

    public long ageMs() {
        return Math.max(0L, System.currentTimeMillis() - updatedAt);
    }

    public String clock(long ms) {
        long total = Math.max(0L, ms) / 1000L;
        return String.format("%d:%02d", total / 60L, total % 60L);
    }

    public String line() {
        String who = title.isEmpty() ? bvid : title;
        return who + (artist.isEmpty() ? "" : " - " + artist)
                + " [" + (bvid.isEmpty() ? "?" : bvid) + "] "
                + clock(positionMs) + "/" + clock(durationMs)
                + (playing ? " 播放中" : " 已暂停")
                + (state.isEmpty() ? "" : " (" + state + ")")
                + " 更新于 " + (ageMs() / 1000L) + "s 前";
    }
}
