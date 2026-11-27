package com.allmusicbili;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal fragmented-MP4 (DASH) audio demuxer.
 *
 * Bilibili DASH audio is an fMP4 file: ftyp + moov (with one AAC track and
 * esds/AudioSpecificConfig) followed by moof/mdat fragments. AllMusic's own
 * M4ADecoder only understands a plain MP4 sample table, so this class reads
 * the trun sample table directly.
 */
public final class Fmp4Demuxer {
    public static final class Sample {
        public final long offset;
        public final int size;
        public final long duration;

        Sample(long offset, int size, long duration) {
            this.offset = offset;
            this.size = size;
            this.duration = duration;
        }
    }

    public static final class Result {
        public final byte[] source;
        public final byte[] audioSpecificConfig;
        public final int sampleRate;
        public final int channels;
        public final int timescale;
        public final List<Sample> samples;

        Result(byte[] source, byte[] asc, int sampleRate, int channels, int timescale, List<Sample> samples) {
            this.source = source;
            this.audioSpecificConfig = asc;
            this.sampleRate = sampleRate;
            this.channels = channels;
            this.timescale = timescale;
            this.samples = samples;
        }

        public long totalDurationMs() {
            long total = 0;
            for (Sample s : samples) total += s.duration;
            int scale = timescale > 0 ? timescale : sampleRate;
            return scale > 0 ? total * 1000L / scale : 0L;
        }
    }

    private static final class Box {
        final String type;
        final int start;
        final int payload;
        final int end;

        Box(String type, int start, int payload, int end) {
            this.type = type;
            this.start = start;
            this.payload = payload;
            this.end = end;
        }
    }

    private static final class TrackDefaults {
        long duration;
        long size;
        long flags;
    }

    private Fmp4Demuxer() {
    }

    public static Result parse(byte[] data) throws IOException {
        List<Box> top = boxes(data, 0, data.length);
        Box moov = find(top, "moov");
        if (moov == null) throw new IOException("fMP4 has no moov box");

        Map<Integer, TrackDefaults> trex = readTrex(moov, data);
        AudioInfo audio = readAudioInfo(moov, data);
        if (audio == null) throw new IOException("fMP4 has no AAC audio track");
        if (audio.asc == null || audio.asc.length == 0) throw new IOException("fMP4 has no AudioSpecificConfig");

        List<Sample> samples = new ArrayList<>();
        for (Box box : top) {
            if (!box.type.equals("moof")) continue;
            readMoof(box, data, trex, audio.trackId, samples);
        }
        if (samples.isEmpty()) throw new IOException("fMP4 has no audio samples");
        return new Result(data, audio.asc, audio.sampleRate, audio.channels, audio.timescale, samples);
    }

    private static final class AudioInfo {
        int trackId;
        int sampleRate;
        int channels;
        int timescale;
        byte[] asc;
    }

    private static AudioInfo readAudioInfo(Box moov, byte[] data) {
        List<Box> moovChildren = boxes(data, moov.payload, moov.end);
        List<Box> traks = findAll(moovChildren, "trak");
        for (Box trak : traks) {
            List<Box> trakChildren = boxes(data, trak.payload, trak.end);
            Box mdia = find(trakChildren, "mdia");
            if (mdia == null) continue;
            List<Box> mdiaChildren = boxes(data, mdia.payload, mdia.end);
            Box hdlr = find(mdiaChildren, "hdlr");
            if (hdlr == null) continue;
            String handler = ascii(data, hdlr.payload + 8, 4);
            if (!handler.equals("soun")) continue;

            Box mdhd = find(mdiaChildren, "mdhd");
            int timescale = 0;
            if (mdhd != null) {
                int ver = data[mdhd.payload] & 0xff;
                timescale = (int) u32(data, mdhd.payload + (ver == 1 ? 20 : 12));
            }

            Box minf = find(mdiaChildren, "minf");
            if (minf == null) continue;
            List<Box> minfChildren = boxes(data, minf.payload, minf.end);
            Box stbl = find(minfChildren, "stbl");
            if (stbl == null) continue;
            List<Box> stblChildren = boxes(data, stbl.payload, stbl.end);
            Box stsd = find(stblChildren, "stsd");
            if (stsd == null) continue;

            // stsd is a FullBox: version/flags (4) + entry_count (4), then entries.
            int entryStart = stsd.payload + 8;
            List<Box> entries = boxes(data, entryStart, stsd.end);
            for (Box entry : entries) {
                if (!entry.type.equals("mp4a")) continue;

                AudioInfo info = new AudioInfo();
                info.trackId = readTrackId(trakChildren, data);
                info.channels = u16(data, entry.payload + 16);
                info.sampleRate = (int) (u32(data, entry.payload + 24) >>> 16);
                info.timescale = timescale;
                if (info.channels <= 0) info.channels = 2;
                if (info.sampleRate <= 0) info.sampleRate = 44100;

                List<Box> entryChildren = boxes(data, entry.payload + 28, entry.end);
                Box esds = find(entryChildren, "esds");
                if (esds != null) {
                    info.asc = readAsc(data, esds.payload + 4, esds.end);
                }
                if (info.asc == null) {
                    // Some encoders put esds after a version-1 audio sample entry.
                    Box esds2 = find(boxes(data, entry.payload + 44, entry.end), "esds");
                    if (esds2 != null) info.asc = readAsc(data, esds2.payload + 4, esds2.end);
                }
                return info;
            }
        }
        return null;
    }

    private static int readTrackId(List<Box> trakChildren, byte[] data) {
        Box tkhd = find(trakChildren, "tkhd");
        if (tkhd == null) return 0;
        int version = data[tkhd.payload] & 0xff;
        return (int) u32(data, tkhd.payload + (version == 1 ? 20 : 12));
    }

    private static byte[] readAsc(byte[] data, int start, int end) {
        int pos = start;
        while (pos < end) {
            int tag = data[pos++] & 0xff;
            int[] lenResult = readDescriptorLength(data, pos, end);
            if (lenResult == null) return null;
            int len = lenResult[0];
            pos = lenResult[1];
            int payload = pos;
            int payloadEnd = Math.min(end, payload + len);
            if (tag == 0x05) {
                byte[] out = new byte[payloadEnd - payload];
                System.arraycopy(data, payload, out, 0, out.length);
                return out;
            }
            if (tag == 0x03) {
                int p = payload;
                if (p + 3 <= payloadEnd) {
                    int flags = data[p + 2] & 0xff;
                    p += 3;
                    if ((flags & 0x80) != 0) p += 2;
                    if ((flags & 0x40) != 0) {
                        if (p < payloadEnd) {
                            int urlLen = data[p++] & 0xff;
                            p += urlLen;
                        }
                    }
                    if ((flags & 0x20) != 0) p += 2;
                    byte[] nested = readAsc(data, p, payloadEnd);
                    if (nested != null) return nested;
                }
            } else if (tag == 0x04) {
                int p = payload + 13;
                if (p <= payloadEnd) {
                    byte[] nested = readAsc(data, p, payloadEnd);
                    if (nested != null) return nested;
                }
            }
            pos = payloadEnd;
        }
        return null;
    }

    private static int[] readDescriptorLength(byte[] data, int pos, int end) {
        int len = 0;
        for (int i = 0; i < 4 && pos < end; i++) {
            int b = data[pos++] & 0xff;
            len = (len << 7) | (b & 0x7f);
            if ((b & 0x80) == 0) return new int[]{len, pos};
        }
        return null;
    }

    private static Map<Integer, TrackDefaults> readTrex(Box moov, byte[] data) {
        Map<Integer, TrackDefaults> result = new HashMap<>();
        Box mvex = find(boxes(data, moov.payload, moov.end), "mvex");
        if (mvex == null) return result;
        for (Box trex : findAll(boxes(data, mvex.payload, mvex.end), "trex")) {
            int trackId = (int) u32(data, trex.payload + 4);
            TrackDefaults d = new TrackDefaults();
            d.duration = u32(data, trex.payload + 12);
            d.size = u32(data, trex.payload + 16);
            d.flags = u32(data, trex.payload + 20);
            result.put(trackId, d);
        }
        return result;
    }

    private static void readMoof(Box moof, byte[] data, Map<Integer, TrackDefaults> trex, int audioTrackId, List<Sample> out) {
        List<Box> moofChildren = boxes(data, moof.payload, moof.end);
        List<Box> trafs = findAll(moofChildren, "traf");
        for (Box traf : trafs) {
            List<Box> trafChildren = boxes(data, traf.payload, traf.end);
            Box tfhd = find(trafChildren, "tfhd");
            if (tfhd == null) continue;
            int flags = u24(data, tfhd.payload + 1);
            int trackId = (int) u32(data, tfhd.payload + 4);
            // Audio-only DASH usually has a single track. If track ids were
            // stripped, accepting every traf is better than dropping audio.
            if (audioTrackId != 0 && trackId != 0 && trackId != audioTrackId) continue;

            TrackDefaults defaults = trex.get(trackId);
            long defaultDuration = defaults == null ? 0 : defaults.duration;
            long defaultSize = defaults == null ? 0 : defaults.size;
            long defaultFlags = defaults == null ? 0 : defaults.flags;

            boolean baseOffsetPresent = (flags & 0x000001) != 0;
            boolean defaultBaseIsMoof = (flags & 0x020000) != 0;
            long baseDataOffset = 0;
            int p = tfhd.payload + 8;
            if (baseOffsetPresent) {
                baseDataOffset = u64(data, p);
                p += 8;
            }
            if ((flags & 0x000002) != 0) p += 4;
            if ((flags & 0x000008) != 0) {
                defaultDuration = u32(data, p);
                p += 4;
            }
            if ((flags & 0x000010) != 0) {
                defaultSize = u32(data, p);
                p += 4;
            }
            if ((flags & 0x000020) != 0) {
                defaultFlags = u32(data, p);
            }
            long base = baseOffsetPresent ? baseDataOffset : moof.start;
            if (!baseOffsetPresent && !defaultBaseIsMoof) {
                // ISO BMFF leaves this implicit; moof start is what DASH
                // producers (including Bilibili) use in practice.
                base = moof.start;
            }

            boolean firstTrun = true;
            for (Box trun : findAll(trafChildren, "trun")) {
                int version = data[trun.payload] & 0xff;
                int trunFlags = u24(data, trun.payload + 1);
                long sampleCount = u32(data, trun.payload + 4);
                int tp = trun.payload + 8;
                boolean dataOffsetPresent = (trunFlags & 0x000001) != 0;
                long dataOffset = 0;
                if (dataOffsetPresent) {
                    dataOffset = s32(data, tp);
                    tp += 4;
                }
                if ((trunFlags & 0x000004) != 0) tp += 4;

                long sampleOffset;
                if (dataOffsetPresent) {
                    sampleOffset = base + dataOffset;
                } else if (firstTrun) {
                    sampleOffset = base + (moof.end - moof.start) + 8;
                } else {
                    sampleOffset = out.isEmpty() ? base : out.get(out.size() - 1).offset + out.get(out.size() - 1).size;
                }

                for (int i = 0; i < sampleCount; i++) {
                    long duration = defaultDuration;
                    long size = defaultSize;
                    if ((trunFlags & 0x000100) != 0) {
                        duration = u32(data, tp);
                        tp += 4;
                    }
                    if ((trunFlags & 0x000200) != 0) {
                        size = u32(data, tp);
                        tp += 4;
                    }
                    if ((trunFlags & 0x000400) != 0) tp += 4;
                    if (version == 1 && (trunFlags & 0x000800) != 0) tp += 4;
                    if (size <= 0) continue;
                    if (sampleOffset < 0 || sampleOffset + size > data.length) break;
                    out.add(new Sample(sampleOffset, (int) size, Math.max(0, duration)));
                    sampleOffset += size;
                }
                firstTrun = false;
            }
        }
    }

    private static List<Box> boxes(byte[] data, int start, int end) {
        List<Box> result = new ArrayList<>();
        int pos = Math.max(0, start);
        int limit = Math.min(data.length, end);
        while (pos + 8 <= limit) {
            long size = u32(data, pos);
            String type = ascii(data, pos + 4, 4);
            int header = 8;
            if (size == 1) {
                if (pos + 16 > limit) break;
                size = u64(data, pos + 8);
                header = 16;
            } else if (size == 0) {
                size = limit - pos;
            }
            if (size < header || pos + size > limit) {
                break;
            }
            result.add(new Box(type, pos, pos + header, pos + (int) size));
            pos += (int) size;
        }
        return result;
    }

    private static Box find(List<Box> boxes, String type) {
        for (Box b : boxes) if (b.type.equals(type)) return b;
        return null;
    }

    private static List<Box> findAll(List<Box> boxes, String type) {
        List<Box> out = new ArrayList<>();
        for (Box b : boxes) if (b.type.equals(type)) out.add(b);
        return out;
    }

    private static String ascii(byte[] data, int pos, int len) {
        if (pos < 0 || pos + len > data.length) return "";
        return new String(data, pos, len, StandardCharsets.US_ASCII);
    }

    private static int u16(byte[] d, int p) {
        if (p + 2 > d.length) return 0;
        return ((d[p] & 0xff) << 8) | (d[p + 1] & 0xff);
    }

    private static int u24(byte[] d, int p) {
        if (p + 3 > d.length) return 0;
        return ((d[p] & 0xff) << 16) | ((d[p + 1] & 0xff) << 8) | (d[p + 2] & 0xff);
    }

    private static long u32(byte[] d, int p) {
        if (p + 4 > d.length) return 0;
        return ((long) (d[p] & 0xff) << 24)
                | ((long) (d[p + 1] & 0xff) << 16)
                | ((long) (d[p + 2] & 0xff) << 8)
                | (d[p + 3] & 0xff);
    }

    private static int s32(byte[] d, int p) {
        return (int) u32(d, p);
    }

    private static long u64(byte[] d, int p) {
        return (u32(d, p) << 32) | u32(d, p + 4);
    }
}
