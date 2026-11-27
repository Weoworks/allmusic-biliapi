package com.allmusicbili;

public final class SubtitleLine {
    public final long fromMs;
    public final long toMs;
    public final String text;

    public SubtitleLine(long fromMs, long toMs, String text) {
        this.fromMs = fromMs;
        this.toMs = toMs;
        this.text = text == null ? "" : text;
    }
}
