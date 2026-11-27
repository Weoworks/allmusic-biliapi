package com.allmusicbili;

import com.google.gson.JsonObject;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Client-side session controller. It intercepts AllMusic's PLAY url, resolves
 * the Bilibili id, makes sure an MP3 exists in the local cache (downloading and
 * transcoding when needed) and then hands a loopback HTTP url to AllMusic's
 * own player. AllMusic keeps doing OpenAL playback and seeking; this class only
 * supplies the local media and mirrors the current position to the server.
 */
public final class BiliSync {
    private static final Pattern BV_PATTERN = Pattern.compile("BV[0-9A-Za-z]{10}");
    private static final String LOCAL_PREFIX = "http://127.0.0.1:";

    public static final class Snapshot {
        public final boolean active;
        public final String bvid;
        public final String title;
        public final String artist;
        public final long positionMs;
        public final long durationMs;
        public final String state;

        Snapshot(boolean active, String bvid, String title, String artist, long positionMs, long durationMs, String state) {
            this.active = active;
            this.bvid = bvid;
            this.title = title;
            this.artist = artist;
            this.positionMs = positionMs;
            this.durationMs = durationMs;
            this.state = state;
        }
    }

    private static volatile BiliSync instance;

    private final ClientConfig config;
    private final MediaCache cache;
    private final LocalHttpServer http;
    private final BiliApi api;
    private final Platform platform;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "allmusic-bili-worker");
        t.setDaemon(true);
        return t;
    });
    private final Object lock = new Object();

    private volatile boolean active;
    private volatile String bvid = "";
    private volatile BiliVideo video;
    private volatile List<SubtitleLine> subtitles = Collections.emptyList();
    private volatile Object player;
    private volatile long durationMs;
    private volatile long positionMs;
    private volatile long basePosition;
    private volatile long playWallMs;
    private volatile long pendingSeekMs = -1L;
    private volatile int generation;
    private volatile String state = "idle";
    private volatile long lastTickMs;
    private volatile long lastProgressMs;
    private volatile int lastSubtitleIndex = -1;
    private volatile long lastInfoMs;

    private volatile boolean aligned;
    private volatile boolean userSeeked;
    private volatile boolean serverTimeSeen;
    private volatile long serverTotalMs;
    private volatile long serverNowMs;
    private volatile long serverWallMs;

    private BiliSync(ClientConfig config, MediaCache cache, LocalHttpServer http, BiliApi api, Platform platform) {
        this.config = config;
        this.cache = cache;
        this.http = http;
        this.api = api;
        this.platform = platform;
    }

    public static BiliSync get() {
        return instance;
    }

    public static synchronized BiliSync init(Path gameDir, Platform platform) {
        if (instance != null) return instance;
        try {
            Path dir = gameDir.resolve("allmusic-bili");
            Files.createDirectories(dir);
            ClientConfig config = ClientConfig.load(dir.resolve("config.json"));
            MediaCache cache = new MediaCache(dir.resolve("cache"), config.cacheDays);
            LocalHttpServer http = new LocalHttpServer(cache);
            http.start();
            BiliApi api = new BiliApi(config);
            BiliSync sync = new BiliSync(config, cache, http, api, platform);
            cache.cleanup();
            instance = sync;
            platform.log("[allmusic-bili] local cache: " + cache.dir() + " (ttl " + config.cacheDays + "d), http port " + http.port());
            return sync;
        } catch (Throwable e) {
            platform.log("[allmusic-bili] init failed: " + e);
            return null;
        }
    }

    public void close() {
        active = false;
        generation++;
        http.close();
        worker.shutdownNow();
        instance = null;
    }

    /**
     * @return true when the original AllMusic playback must be cancelled.
     */
    public boolean onSetMusic(Object player, String url) {
        if (url == null || url.isEmpty()) return false;
        // 只有打过补丁的 biliapi（legacyServerFfmpeg=false）会发 bili://。
        // 旧服务端返回 http(s) URL 时保持 AllMusic 原样播放，避免无意中绕过服务端缓存。
        if (!url.startsWith("bili://")) return false;
        if (url.startsWith(LOCAL_PREFIX)) return false;
        String bv = bvidOf(url);
        if (bv.isEmpty()) return false;
        platform.log("[allmusic-bili] intercept " + bv);

        synchronized (lock) {
            if (active && bv.equals(bvid)) {
                return true;
            }
            generation++;
            final int gen = generation;
            active = true;
            state = "preparing";
            this.player = player;
            bvid = bv;
            video = null;
            durationMs = 0;
            positionMs = 0;
            basePosition = 0;
            pendingSeekMs = -1;
            subtitles = Collections.emptyList();
            lastSubtitleIndex = -1;
            lastProgressMs = 0;
            lastInfoMs = 0;
            aligned = false;
            userSeeked = false;
            serverTimeSeen = false;
            serverTotalMs = 0;
            serverNowMs = 0;
            serverWallMs = 0;
            platform.log("[allmusic-bili] play request " + bv);
            worker.submit(() -> prepare(gen, bv));
        }
        platform.actionBar("§b[AllMusicBili] §f准备 " + bv + " ...");
        return true;
    }

    private void prepare(int gen, String bv) {
        try {
            MediaCache.Entry entry = cache.get(bv);
            BiliVideo found;
            if (entry != null) {
                found = entry.video;
                platform.log("[allmusic-bili] cache hit " + bv);
            } else {
                platform.actionBar("§b[AllMusicBili] §f读取视频信息 ...");
                found = api.fetchVideo(bv);
                if (!isCurrent(gen)) return;
                platform.actionBar("§b[AllMusicBili] §f下载音频: " + trim(found.title));
                List<String> candidates = api.audioCandidates(found);
                byte[] m4s = null;
                IOException last = null;
                for (String candidate : candidates) {
                    if (!isCurrent(gen)) return;
                    try {
                        m4s = api.download(candidate, config.maxDownloadMb, percent -> {
                            if (percent % 10 == 0) {
                                platform.actionBar("§b[AllMusicBili] §f下载 " + percent + "%");
                            }
                        });
                        break;
                    } catch (IOException e) {
                        last = e;
                        platform.log("[allmusic-bili] audio candidate failed: " + e.getMessage());
                    }
                }
                if (m4s == null) {
                    throw last != null ? last : new IOException("no downloadable audio track");
                }
                platform.actionBar("§b[AllMusicBili] §f转码 MP3 ...");
                byte[] mp3 = AacToMp3.convert(m4s, config.mp3Bitrate, percent -> {
                    if (percent % 20 == 0) {
                        platform.actionBar("§b[AllMusicBili] §f转码 " + percent + "%");
                    }
                });
                if (!isCurrent(gen)) return;
                cache.put(found, mp3);
                platform.log("[allmusic-bili] cached " + bv + " (" + mp3.length + " bytes)");
            }

            if (!isCurrent(gen)) return;
            List<SubtitleLine> subs = Collections.emptyList();
            if (config.subtitles) {
                subs = cache.getSubtitles(bv);
                if (subs == null) {
                    platform.actionBar("§b[AllMusicBili] §f获取字幕 ...");
                    subs = api.fetchSubtitles(found);
                    if (!isCurrent(gen)) return;
                    try {
                        cache.putSubtitles(bv, subs);
                    } catch (IOException e) {
                        platform.log("[allmusic-bili] subtitle cache failed: " + e.getMessage());
                    }
                }
            }
            if (!isCurrent(gen)) return;
            startPlayback(gen, found, subs);
        } catch (Throwable e) {
            if (!isCurrent(gen)) return;
            active = false;
            state = "error";
            platform.log("[allmusic-bili] prepare failed for " + bv + ": " + e);
            platform.actionBar("§c[AllMusicBili] §f加载失败: " + trim(String.valueOf(e.getMessage())));
            sendProgress(false);
        }
    }

    private void startPlayback(int gen, BiliVideo found, List<SubtitleLine> subs) {
        if (!isCurrent(gen)) return;
        if (config.syncToServer) {
            waitForServerTime(gen);
        }
        if (!isCurrent(gen)) return;

        long total = found.durationMs > 0 ? found.durationMs : serverTotalMs;
        long offset = 0;
        if (config.syncToServer) {
            offset = desiredServerOffset();
        }
        if (total > 0 && offset >= total) {
            offset = Math.max(0, total - 1000);
        }
        video = found;
        durationMs = total;
        subtitles = subs;
        positionMs = offset;
        basePosition = offset;
        playWallMs = System.currentTimeMillis();
        pendingSeekMs = offset > 0 ? offset : -1;
        aligned = serverTimeSeen;
        userSeeked = false;
        lastSubtitleIndex = -1;
        lastProgressMs = 0;
        lastInfoMs = 0;
        state = "playing";

        final long startOffset = offset;
        platform.runOnClientThread(() -> {
            if (!isCurrent(gen)) return;
            Object p = player;
            AllMusicAccess.hudInfo("§b" + found.title + " §7- " + (found.artist == null ? "" : found.artist));
            AllMusicAccess.hudImg(found.coverUrl);
            AllMusicAccess.setMusic(p, http.url(found.bv));
            if (startOffset > 0) {
                // setMusic is asynchronous; tick() will call setTime once nowTask exists.
                pendingSeekMs = startOffset;
            }
        });
        platform.actionBar("§b[AllMusicBili] §f播放: " + trim(found.title));
        sendProgress(true);
    }

    private void waitForServerTime(int gen) {
        for (int i = 0; i < 10 && isCurrent(gen) && !serverTimeSeen; i++) {
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private long desiredServerOffset() {
        if (!serverTimeSeen) return 0;
        long age = System.currentTimeMillis() - serverWallMs;
        if (age < 0 || age > 15000) return 0;
        long offset = serverNowMs + age;
        if (serverTotalMs > 0 && offset > serverTotalMs) offset = serverTotalMs;
        return Math.max(0, offset);
    }

    private boolean isCurrent(int gen) {
        return active && generation == gen;
    }

    /**
     * Called from the AllMusicCore mixin for every inbound packet.
     *
     * @return true to cancel AllMusic's own handling.
     */
    public boolean onPacket(Object pack) {
        if (pack == null) return false;
        String type = String.valueOf(field(pack, "type"));
        if ("TIME".equals(type)) {
            long total = longField(pack, "time");
            long now = longField(pack, "now");
            serverTotalMs = total;
            serverNowMs = now;
            serverWallMs = System.currentTimeMillis();
            serverTimeSeen = true;
            if (active && !aligned && !userSeeked) {
                long desired = desiredServerOffset();
                if (desired > 1000) {
                    pendingSeekMs = desired;
                }
                aligned = true;
            }
            return active;
        }
        if ("POS".equals(type)) {
            if (active && !aligned && !userSeeked) {
                long pos = longField(pack, "data");
                if (pos > 0) pendingSeekMs = pos;
                aligned = true;
            }
            return active;
        }
        if ("LYRIC".equals(type)) {
            return active;
        }
        return false;
    }

    public void onStop() {
        synchronized (lock) {
            if (!active) return;
            active = false;
            state = "idle";
            generation++;
            pendingSeekMs = -1;
            aligned = false;
            userSeeked = false;
            subtitles = Collections.emptyList();
            lastSubtitleIndex = -1;
        }
        sendProgress(false);
    }

    public void tick() {
        if (!active) return;
        Object p = player;
        if (p == null) return;
        long now = System.currentTimeMillis();

        long seek = pendingSeekMs;
        if (seek >= 0 && AllMusicAccess.hasTask(p)) {
            AllMusicAccess.setTime(p, (int) Math.min(Integer.MAX_VALUE, seek));
            pendingSeekMs = -1;
            basePosition = seek;
            playWallMs = now;
            positionMs = seek;
            lastTickMs = 0;
        }

        if (now - lastTickMs < 120) return;
        lastTickMs = now;

        int measured = AllMusicAccess.positionMs(p);
        long pos;
        if (measured >= 0) {
            pos = measured;
        } else {
            pos = basePosition + Math.max(0, now - playWallMs);
        }
        long total = durationMs > 0 ? durationMs : serverTotalMs;
        if (total > 0 && pos > total) pos = total;
        positionMs = pos;
        AllMusicAccess.hudTime(total, pos);
        if (now - lastInfoMs > 10000 && video != null) {
            lastInfoMs = now;
            AllMusicAccess.hudInfo("§b" + video.title + " §7- " + (video.artist == null ? "" : video.artist));
        }
        updateSubtitle(pos);

        if (now - lastProgressMs >= Math.max(500, config.progressIntervalMs)) {
            lastProgressMs = now;
            sendProgress(true);
        }
    }

    private void updateSubtitle(long pos) {
        List<SubtitleLine> lines = subtitles;
        if (lines == null || lines.isEmpty()) return;
        int idx = -1;
        for (int i = 0; i < lines.size(); i++) {
            SubtitleLine line = lines.get(i);
            if (pos >= line.fromMs && pos < line.toMs) {
                idx = i;
                break;
            }
            if (line.fromMs > pos) break;
        }
        if (idx == lastSubtitleIndex) return;
        lastSubtitleIndex = idx;
        if (idx >= 0) {
            AllMusicAccess.hudLyric(lines.get(idx).text);
        } else {
            AllMusicAccess.hudLyric("");
        }
    }

    public void seekToFraction(double fraction) {
        long total = durationMs;
        if (!active || total <= 0) return;
        double f = Math.max(0.0, Math.min(1.0, fraction));
        seekTo((long) (total * f));
    }

    public void seekTo(long ms) {
        if (!active) return;
        long total = durationMs > 0 ? durationMs : serverTotalMs;
        long target = Math.max(0, ms);
        if (total > 0) target = Math.min(target, Math.max(0, total - 500));
        pendingSeekMs = target;
        positionMs = target;
        basePosition = target;
        playWallMs = System.currentTimeMillis();
        aligned = true;
        userSeeked = true;
        final long seek = target;
        platform.runOnClientThread(() -> {
            Object p = player;
            if (p != null && AllMusicAccess.hasTask(p)) {
                AllMusicAccess.setTime(p, (int) Math.min(Integer.MAX_VALUE, seek));
                pendingSeekMs = -1;
            }
        });
        updateSubtitle(target);
        sendProgress(true);
    }

    public Snapshot snapshot() {
        BiliVideo v = video;
        return new Snapshot(active, bvid, v == null ? "" : v.title, v == null ? "" : v.artist,
                positionMs, durationMs, state);
    }

    private void sendProgress(boolean playing) {
        if (platform == null) return;
        try {
            JsonObject o = new JsonObject();
            o.addProperty("bvid", bvid);
            BiliVideo v = video;
            o.addProperty("title", v == null ? "" : v.title);
            o.addProperty("artist", v == null ? "" : v.artist);
            o.addProperty("cover", v == null ? "" : v.coverUrl);
            o.addProperty("positionMs", positionMs);
            o.addProperty("durationMs", durationMs > 0 ? durationMs : serverTotalMs);
            o.addProperty("playing", playing);
            o.addProperty("state", state);
            platform.sendProgress(o.toString());
        } catch (Throwable e) {
            platform.log("[allmusic-bili] progress send failed: " + e);
        }
    }

    public static String bvidOf(String url) {
        if (url == null) return "";
        Matcher matcher = BV_PATTERN.matcher(url);
        return matcher.find() ? matcher.group() : "";
    }

    public ClientConfig config() {
        return config;
    }

    private static Object field(Object target, String name) {
        try {
            Field f = target.getClass().getField(name);
            return f.get(target);
        } catch (Throwable e) {
            return null;
        }
    }

    private static long longField(Object target, String name) {
        try {
            Field f = target.getClass().getField(name);
            return f.getLong(target);
        } catch (Throwable e) {
            return 0L;
        }
    }

    private static String trim(String s) {
        if (s == null) return "";
        return s.length() <= 40 ? s : s.substring(0, 40) + "...";
    }

    public static List<SubtitleLine> emptySubtitles() {
        return new ArrayList<>();
    }
}
