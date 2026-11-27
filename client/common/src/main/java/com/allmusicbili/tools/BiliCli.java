package com.allmusicbili.tools;

import com.allmusicbili.AacToMp3;
import com.allmusicbili.BiliApi;
import com.allmusicbili.BiliVideo;
import com.allmusicbili.ClientConfig;
import com.allmusicbili.Fmp4Demuxer;
import com.allmusicbili.SubtitleLine;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class BiliCli {
    public static void main(String[] args) throws Exception {
        String bv = args.length > 0 ? args[0] : "BV1GJ411x7h7";
        ClientConfig config = new ClientConfig();
        BiliApi api = new BiliApi(config);

        System.out.println("[cli] view " + bv);
        BiliVideo video = api.fetchVideo(bv);
        System.out.println("[cli] title=" + video.title);
        System.out.println("[cli] artist=" + video.artist);
        System.out.println("[cli] cid=" + video.cid + " durationMs=" + video.durationMs);
        System.out.println("[cli] cover=" + video.coverUrl);

        List<String> audio = api.audioCandidates(video);
        System.out.println("[cli] audio candidates=" + audio.size());
        for (String s : audio) {
            System.out.println("  " + s.substring(0, Math.min(110, s.length())));
        }

        byte[] m4s = null;
        for (String candidate : audio) {
            try {
                System.out.println("[cli] download ...");
                m4s = api.download(candidate, config.maxDownloadMb, p -> {
                    if (p % 10 == 0) System.out.println("  " + p + "%");
                });
                break;
            } catch (Exception e) {
                System.out.println("[cli] download failed: " + e);
            }
        }
        if (m4s == null) throw new IllegalStateException("no audio downloaded");
        System.out.println("[cli] m4s bytes=" + m4s.length);

        Fmp4Demuxer.Result demuxed = Fmp4Demuxer.parse(m4s);
        System.out.println("[cli] demux samples=" + demuxed.samples.size()
                + " rate=" + demuxed.sampleRate + " ch=" + demuxed.channels
                + " asc=" + demuxed.audioSpecificConfig.length
                + " durationMs=" + demuxed.totalDurationMs());
        if (demuxed.samples.isEmpty()) throw new IllegalStateException("no AAC samples");

        System.out.println("[cli] encode mp3 ...");
        byte[] mp3 = AacToMp3.convert(demuxed, config.mp3Bitrate, p -> {
            if (p % 20 == 0) System.out.println("  " + p + "%");
        });
        Path out = Path.of("tmp", bv + ".mp3");
        Files.createDirectories(out.getParent());
        Files.write(out, mp3);
        System.out.println("[cli] mp3 bytes=" + mp3.length + " -> " + out.toAbsolutePath());

        List<SubtitleLine> subtitles = api.fetchSubtitles(video);
        System.out.println("[cli] subtitles=" + subtitles.size());
        for (int i = 0; i < Math.min(5, subtitles.size()); i++) {
            SubtitleLine line = subtitles.get(i);
            System.out.println("  " + line.fromMs + "-" + line.toMs + " " + line.text);
        }
    }
}
