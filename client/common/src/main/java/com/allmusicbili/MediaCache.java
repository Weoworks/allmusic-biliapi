package com.allmusicbili;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class MediaCache {
    public static final class Entry {
        public final BiliVideo video;
        public final Path file;

        Entry(BiliVideo video, Path file) {
            this.video = video;
            this.file = file;
        }
    }

    private final Path dir;
    private final long ttlMs;

    public MediaCache(Path dir, int days) throws IOException {
        this.dir = dir;
        this.ttlMs = Math.max(1, days) * 24L * 60L * 60L * 1000L;
        Files.createDirectories(dir);
    }

    public Path getFile(String bv) {
        return dir.resolve(bv + ".mp3");
    }

    public Entry get(String bv) {
        Path mp3 = getFile(bv);
        Path meta = dir.resolve(bv + ".json");
        if (!Files.isRegularFile(mp3) || !Files.isRegularFile(meta)) {
            return null;
        }
        try {
            JsonObject o = JsonParser.parseString(Files.readString(meta, StandardCharsets.UTF_8)).getAsJsonObject();
            long expiresAt = o.has("expiresAt") ? o.get("expiresAt").getAsLong() : 0L;
            if (expiresAt > 0 && expiresAt < System.currentTimeMillis()) {
                delete(bv);
                return null;
            }
            BiliVideo video = BiliVideo.fromJson(o);
            if (video.durationMs <= 0) {
                delete(bv);
                return null;
            }
            return new Entry(video, mp3);
        } catch (Exception e) {
            delete(bv);
            return null;
        }
    }

    /**
     * Subtitles are cached beside the MP3 so a cached song also works offline
     * for the full cache lifetime. A missing file means "never fetched"; an
     * empty list is a cached negative result (the video has no subtitles).
     */
    public List<SubtitleLine> getSubtitles(String bv) {
        Path file = dir.resolve(bv + ".subs.json");
        if (!Files.isRegularFile(file)) return null;
        try {
            JsonObject o = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            long expiresAt = o.has("expiresAt") ? o.get("expiresAt").getAsLong() : 0L;
            if (expiresAt > 0 && expiresAt < System.currentTimeMillis()) {
                Files.deleteIfExists(file);
                return null;
            }
            JsonArray array = o.has("lines") ? o.getAsJsonArray("lines") : new JsonArray();
            List<SubtitleLine> lines = new ArrayList<>();
            for (JsonElement e : array) {
                if (!e.isJsonObject()) continue;
                JsonObject line = e.getAsJsonObject();
                long from = line.has("fromMs") ? line.get("fromMs").getAsLong() : 0L;
                long to = line.has("toMs") ? line.get("toMs").getAsLong() : 0L;
                String text = line.has("text") && !line.get("text").isJsonNull() ? line.get("text").getAsString() : "";
                if (!text.isEmpty()) lines.add(new SubtitleLine(from, to, text));
            }
            return lines;
        } catch (Exception e) {
            try { Files.deleteIfExists(file); } catch (IOException ignored) { }
            return null;
        }
    }

    public void putSubtitles(String bv, List<SubtitleLine> lines) throws IOException {
        JsonObject o = new JsonObject();
        o.addProperty("expiresAt", System.currentTimeMillis() + ttlMs);
        JsonArray array = new JsonArray();
        if (lines != null) {
            for (SubtitleLine line : lines) {
                JsonObject item = new JsonObject();
                item.addProperty("fromMs", line.fromMs);
                item.addProperty("toMs", line.toMs);
                item.addProperty("text", line.text);
                array.add(item);
            }
        }
        o.add("lines", array);
        Path file = dir.resolve(bv + ".subs.json");
        Path tmp = dir.resolve(bv + ".subs.json.tmp");
        Files.writeString(tmp, o.toString(), StandardCharsets.UTF_8);
        try {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public void put(BiliVideo video, byte[] mp3Bytes) throws IOException {
        Path mp3 = getFile(video.bv);
        Path meta = dir.resolve(video.bv + ".json");
        Path mp3Tmp = dir.resolve(video.bv + ".mp3.tmp");
        Path metaTmp = dir.resolve(video.bv + ".json.tmp");

        Files.write(mp3Tmp, mp3Bytes);
        try {
            Files.move(mp3Tmp, mp3, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            Files.move(mp3Tmp, mp3, StandardCopyOption.REPLACE_EXISTING);
        }

        JsonObject o = video.toJson();
        o.addProperty("expiresAt", System.currentTimeMillis() + ttlMs);
        Files.writeString(metaTmp, o.toString(), StandardCharsets.UTF_8);
        try {
            Files.move(metaTmp, meta, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            Files.move(metaTmp, meta, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public void delete(String bv) {
        try {
            Files.deleteIfExists(getFile(bv));
            Files.deleteIfExists(dir.resolve(bv + ".json"));
            Files.deleteIfExists(dir.resolve(bv + ".mp3.tmp"));
            Files.deleteIfExists(dir.resolve(bv + ".json.tmp"));
            Files.deleteIfExists(dir.resolve(bv + ".subs.json"));
            Files.deleteIfExists(dir.resolve(bv + ".subs.json.tmp"));
        } catch (IOException ignored) {
        }
    }

    public void cleanup() {
        long now = System.currentTimeMillis();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(meta -> {
                try {
                    JsonObject o = JsonParser.parseString(Files.readString(meta, StandardCharsets.UTF_8)).getAsJsonObject();
                    long expiresAt = o.has("expiresAt") ? o.get("expiresAt").getAsLong() : 0L;
                    if (expiresAt > 0 && expiresAt < now) {
                        String name = meta.getFileName().toString();
                        if (name.endsWith(".subs.json")) {
                            Files.deleteIfExists(meta);
                        } else {
                            delete(name.substring(0, name.length() - 5));
                        }
                    }
                } catch (Exception ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    public Path dir() {
        return dir;
    }
}
