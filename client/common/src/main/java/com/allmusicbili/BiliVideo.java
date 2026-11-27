package com.allmusicbili;

import com.google.gson.JsonObject;

public final class BiliVideo {
    public String bv = "";
    public String title = "";
    public String artist = "";
    public String coverUrl = "";
    public String cid = "";
    public String audioUrl = "";
    public long durationMs;

    public BiliVideo() {
    }

    public BiliVideo(String bv) {
        this.bv = bv;
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("bv", bv);
        o.addProperty("title", title);
        o.addProperty("artist", artist);
        o.addProperty("coverUrl", coverUrl);
        o.addProperty("cid", cid);
        o.addProperty("durationMs", durationMs);
        return o;
    }

    public static BiliVideo fromJson(JsonObject o) {
        BiliVideo v = new BiliVideo();
        if (o == null) return v;
        v.bv = str(o, "bv");
        v.title = str(o, "title");
        v.artist = str(o, "artist");
        v.coverUrl = str(o, "coverUrl");
        v.cid = str(o, "cid");
        v.audioUrl = str(o, "audioUrl");
        v.durationMs = o.has("durationMs") && !o.get("durationMs").isJsonNull() ? o.get("durationMs").getAsLong() : 0L;
        return v;
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }
}
