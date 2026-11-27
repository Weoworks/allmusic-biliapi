package com.allmusicbili;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class BiliApi {
    private static final String API = "https://api.bilibili.com";
    private final ClientConfig config;
    private final HttpClient http;

    public BiliApi(ClientConfig config) {
        this.config = config;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public BiliVideo fetchVideo(String bv) throws IOException {
        JsonObject root = getJson(API + "/x/web-interface/view?bvid=" + bv);
        checkCode(root, "view");
        JsonObject data = root.getAsJsonObject("data");
        if (data == null) throw new IOException("Bilibili view returned no data");

        BiliVideo video = new BiliVideo(bv);
        video.title = str(data, "title");
        video.coverUrl = https(str(data, "pic"));
        video.cid = str(data, "cid");
        video.durationMs = (long) (dbl(data, "duration") * 1000.0);
        JsonObject owner = data.getAsJsonObject("owner");
        if (owner != null) video.artist = str(owner, "name");
        if (video.cid.isEmpty()) {
            JsonArray pages = data.getAsJsonArray("pages");
            if (pages != null && pages.size() > 0) {
                JsonObject page = pages.get(0).getAsJsonObject();
                video.cid = str(page, "cid");
                if (video.durationMs <= 0) video.durationMs = (long) (dbl(page, "duration") * 1000.0);
            }
        }
        if (video.cid.isEmpty()) throw new IOException("Bilibili view returned no cid");
        return video;
    }

    public List<String> audioCandidates(BiliVideo video) throws IOException {
        String url = API + "/x/player/playurl?bvid=" + video.bv + "&cid=" + video.cid
                + "&fnval=4048&fourk=1&platform=pc";
        JsonObject root = getJson(url);
        checkCode(root, "playurl");
        JsonObject data = root.getAsJsonObject("data");
        if (data == null) throw new IOException("Bilibili playurl returned no data");
        JsonObject dash = data.getAsJsonObject("dash");
        if (dash == null) throw new IOException("Bilibili playurl returned no dash audio");
        JsonArray audios = dash.getAsJsonArray("audio");
        if (audios == null || audios.size() == 0) throw new IOException("Bilibili playurl returned no audio tracks");

        List<JsonObject> tracks = new ArrayList<>();
        for (JsonElement e : audios) {
            if (e.isJsonObject()) tracks.add(e.getAsJsonObject());
        }
        tracks.sort(Comparator
                .comparingInt((JsonObject o) -> codecScore(str(o, "codecs")))
                .thenComparingLong(o -> (long) dbl(o, "bandwidth"))
                .reversed());

        List<String> result = new ArrayList<>();
        for (JsonObject track : tracks) {
            addUrl(result, str(track, "baseUrl"));
            addUrl(result, str(track, "base_url"));
            JsonArray backups = track.getAsJsonArray("backupUrl");
            if (backups == null) backups = track.getAsJsonArray("backup_url");
            if (backups != null) {
                for (JsonElement b : backups) {
                    if (b.isJsonPrimitive()) addUrl(result, b.getAsString());
                }
            }
        }
        if (result.isEmpty()) throw new IOException("Bilibili playurl returned no usable audio url");
        return result;
    }

    public byte[] download(String url, int maxMb, Progress progress) throws IOException {
        HttpRequest request = request(url)
                .timeout(Duration.ofMinutes(3))
                .header("Accept", "*/*")
                .GET()
                .build();
        HttpResponse<InputStream> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("download interrupted", e);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String body = readSmall(response.body());
            throw new IOException("download HTTP " + response.statusCode() + ": " + body);
        }
        long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
        long limit = (long) Math.max(8, maxMb) * 1024L * 1024L;
        if (contentLength > limit) {
            throw new IOException("audio too large: " + contentLength + " > " + limit);
        }
        try (InputStream in = response.body(); ByteArrayOutputStream out = new ByteArrayOutputStream(contentLength > 0 ? (int) contentLength : 8192)) {
            byte[] buf = new byte[65536];
            long total = 0;
            int n;
            while ((n = in.read(buf)) >= 0) {
                if (n == 0) continue;
                total += n;
                if (total > limit) throw new IOException("audio exceeds limit " + limit + " bytes");
                out.write(buf, 0, n);
                if (progress != null && contentLength > 0) {
                    progress.onProgress((int) Math.min(100, total * 100 / contentLength));
                }
            }
            return out.toByteArray();
        }
    }

    public List<SubtitleLine> fetchSubtitles(BiliVideo video) {
        try {
            JsonObject root = getJson(API + "/x/player/v2?bvid=" + video.bv + "&cid=" + video.cid);
            if (code(root) != 0) return List.of();
            JsonObject data = root.getAsJsonObject("data");
            if (data == null) return List.of();
            JsonObject subtitle = data.getAsJsonObject("subtitle");
            if (subtitle == null) return List.of();
            JsonArray list = subtitle.getAsJsonArray("subtitles");
            if (list == null) return List.of();
            for (JsonElement e : list) {
                if (!e.isJsonObject()) continue;
                JsonObject item = e.getAsJsonObject();
                String subUrl = https(str(item, "subtitle_url"));
                if (subUrl.isEmpty()) continue;
                List<SubtitleLine> lines = parseSubtitle(getJson(subUrl));
                if (!lines.isEmpty()) return lines;
            }
        } catch (Exception e) {
            System.err.println("[allmusic-bili] subtitle fetch failed for " + video.bv + ": " + e);
        }
        return List.of();
    }

    private List<SubtitleLine> parseSubtitle(JsonObject root) {
        JsonArray body = root.getAsJsonArray("body");
        if (body == null) return List.of();
        List<SubtitleLine> lines = new ArrayList<>();
        for (JsonElement e : body) {
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            long from = Math.round(dbl(o, "from") * 1000.0);
            long to = Math.round(dbl(o, "to") * 1000.0);
            String text = str(o, "content").trim();
            if (!text.isEmpty()) lines.add(new SubtitleLine(from, to, text));
        }
        return lines;
    }

    private JsonObject getJson(String url) throws IOException {
        HttpRequest request = request(url).timeout(Duration.ofSeconds(30)).GET().build();
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("request interrupted", e);
        }
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("HTTP " + response.statusCode() + " for " + url);
        }
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private HttpRequest.Builder request(String url) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", config.userAgent)
                .header("Referer", "https://www.bilibili.com/")
                .header("Origin", "https://www.bilibili.com");
        if (config.bilibiliCookie != null && !config.bilibiliCookie.isBlank()) {
            b.header("Cookie", config.bilibiliCookie);
        }
        return b;
    }

    private static int codecScore(String codecs) {
        if (codecs == null) return 0;
        if (codecs.contains("mp4a.40.2")) return 3;
        if (codecs.contains("mp4a")) return 2;
        return 1;
    }

    private static void addUrl(List<String> list, String url) {
        if (url == null || url.isBlank()) return;
        String u = url.startsWith("//") ? "https:" + url : url;
        if (!list.contains(u)) list.add(u);
    }

    private static String readSmall(InputStream in) {
        try (InputStream input = in) {
            byte[] data = input.readNBytes(4096);
            return new String(data, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static void checkCode(JsonObject root, String operation) throws IOException {
        int code = code(root);
        if (code != 0) {
            throw new IOException("Bilibili " + operation + " error " + code + ": " + str(root, "message"));
        }
    }

    private static int code(JsonObject root) {
        return root.has("code") && !root.get("code").isJsonNull() ? root.get("code").getAsInt() : -1;
    }

    private static String str(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return "";
        return o.get(key).getAsString();
    }

    private static double dbl(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return 0;
        return o.get(key).getAsDouble();
    }

    private static String https(String url) {
        if (url == null) return "";
        if (url.startsWith("//")) return "https:" + url;
        if (url.startsWith("http://")) return "https://" + url.substring(7);
        return url;
    }

    public interface Progress {
        void onProgress(int percent);
    }
}
