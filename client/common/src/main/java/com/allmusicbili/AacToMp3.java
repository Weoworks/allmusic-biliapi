package com.allmusicbili;

import com.allmusicbili.aac.Decoder;
import com.allmusicbili.aac.SampleBuffer;
import de.sciss.jump3r.lowlevel.LameEncoder;

import javax.sound.sampled.AudioFormat;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Decodes the raw AAC samples of a Bilibili DASH audio track and encodes them
 * to MP3 with jump3r (a pure-Java LAME port), so players never need ffmpeg.
 */
public final class AacToMp3 {
    public interface Progress {
        void onProgress(int percent);
    }

    private AacToMp3() {
    }

    public static byte[] convert(byte[] fmp4, int bitrate, Progress progress) throws IOException {
        Fmp4Demuxer.Result demuxed = Fmp4Demuxer.parse(fmp4);
        return convert(demuxed, bitrate, progress);
    }

    public static byte[] convert(Fmp4Demuxer.Result demuxed, int bitrate, Progress progress) throws IOException {
        int sampleRate = demuxed.sampleRate > 0 ? demuxed.sampleRate : 44100;
        int channels = demuxed.channels > 0 ? demuxed.channels : 2;
        Decoder decoder;
        try {
            decoder = new Decoder(demuxed.audioSpecificConfig);
        } catch (Exception e) {
            throw new IOException("cannot create AAC decoder: " + e, e);
        }

        AudioFormat source = new AudioFormat(sampleRate, 16, channels, true, false);
        LameEncoder encoder;
        try {
            encoder = new LameEncoder(source, Math.max(64, Math.min(320, bitrate)), LameEncoder.CHANNEL_MODE_AUTO, LameEncoder.QUALITY_HIGH, false);
        } catch (Exception e) {
            throw new IOException("cannot create MP3 encoder: " + e, e);
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(8192, demuxed.samples.size() * 512));
        SampleBuffer buffer = new SampleBuffer();
        byte[] mp3Buffer = new byte[Math.max(16384, encoder.getMP3BufferSize())];
        long totalDuration = Math.max(1, demuxed.totalDurationMs());
        long doneDuration = 0;
        try {
            for (int i = 0; i < demuxed.samples.size(); i++) {
                Fmp4Demuxer.Sample sample = demuxed.samples.get(i);
                if (sample.offset < 0 || sample.offset + sample.size > demuxed.source.length) {
                    doneDuration += sample.duration;
                    continue;
                }
                byte[] frame = new byte[sample.size];
                System.arraycopy(demuxed.source, (int) sample.offset, frame, 0, frame.length);
                try {
                    decoder.decodeFrame(frame, buffer);
                } catch (Exception e) {
                    // A damaged frame should not kill a whole song.
                    doneDuration += sample.duration;
                    continue;
                }
                byte[] pcm = buffer.getData();
                if (pcm.length == 0) {
                    doneDuration += sample.duration;
                    continue;
                }
                if (buffer.isBigEndian()) {
                    for (int p = 0; p + 1 < pcm.length; p += 2) {
                        byte tmp = pcm[p];
                        pcm[p] = pcm[p + 1];
                        pcm[p + 1] = tmp;
                    }
                }
                int written = encoder.encodeBuffer(pcm, 0, pcm.length, mp3Buffer);
                if (written > 0) out.write(mp3Buffer, 0, written);
                doneDuration += sample.duration;
                if (progress != null && (i & 31) == 0) {
                    progress.onProgress((int) Math.min(99, doneDuration * 100 / totalDuration));
                }
            }
            int tail = encoder.encodeFinish(mp3Buffer);
            if (tail > 0) out.write(mp3Buffer, 0, tail);
            if (progress != null) progress.onProgress(100);
        } finally {
            encoder.close();
        }
        byte[] mp3 = out.toByteArray();
        if (mp3.length < 128) throw new IOException("MP3 output is empty");
        return mp3;
    }
}
