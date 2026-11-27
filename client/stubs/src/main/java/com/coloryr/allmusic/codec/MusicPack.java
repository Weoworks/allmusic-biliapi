package com.coloryr.allmusic.codec;

public class MusicPack {
    public CommandType type;

    public static class StringMusicPack extends MusicPack {
        public String data;
    }

    public static class IntMusicPack extends MusicPack {
        public int data;
    }

    public static class LyricMusicPack extends MusicPack {
        public String lyric;
        public String tlyric;
        public String klyric;
    }

    public static class TimeMusicPack extends MusicPack {
        public long time;
        public long now;
    }
}
