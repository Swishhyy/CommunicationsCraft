package io.github.swishhyy.communicationscraft.radio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Reads a track's length from its headers. Runs on dedicated servers, which have no audio decoders. */
public final class AudioProbe {
    private static final int[] MPEG1_KBPS = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
    private static final int[] MPEG2_KBPS = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};
    private static final int[] MPEG1_RATES = {44100, 48000, 32000};

    private AudioProbe() {}

    /** @throws IOException if the data is not a playable file of that type */
    public static long durationMs(AudioFormatType type, byte[] data) throws IOException {
        long ms;
        try {
            ms = switch (type) {
                case MP3 -> mp3(data);
                case OGG -> ogg(data);
                case WAV -> wav(data);
            };
        } catch (IndexOutOfBoundsException e) {
            throw new IOException("Truncated " + type + " file", e);
        }
        if (ms <= 0) throw new IOException("No audio found, is this really " + type + "?");
        return ms;
    }

    private static long mp3(byte[] d) {
        int pos = 0;
        if (d.length > 10 && d[0] == 'I' && d[1] == 'D' && d[2] == '3') {
            pos = 10 + ((d[6] & 0x7F) << 21 | (d[7] & 0x7F) << 14 | (d[8] & 0x7F) << 7 | d[9] & 0x7F);
        }
        double seconds = 0;
        while (pos + 4 <= d.length) {
            int length = 0;
            int b1 = d[pos + 1] & 0xFF;
            int version = b1 >> 3 & 3; // 3 = MPEG 1, 2 = MPEG 2, 0 = MPEG 2.5
            // Sync word and layer III
            if ((d[pos] & 0xFF) == 0xFF && (b1 & 0xE0) == 0xE0 && version != 1 && (b1 >> 1 & 3) == 1) {
                int b2 = d[pos + 2] & 0xFF;
                int bitrate = b2 >> 4;
                int rateIndex = b2 >> 2 & 3;
                if (bitrate > 0 && bitrate < 15 && rateIndex < 3) {
                    boolean mpeg1 = version == 3;
                    int rate = MPEG1_RATES[rateIndex] / (mpeg1 ? 1 : version == 2 ? 2 : 4);
                    int kbps = (mpeg1 ? MPEG1_KBPS : MPEG2_KBPS)[bitrate];
                    length = (mpeg1 ? 144 : 72) * kbps * 1000 / rate + (b2 >> 1 & 1);
                    seconds += (mpeg1 ? 1152.0 : 576.0) / rate;
                }
            }
            pos += length > 0 ? length : 1;
        }
        return (long) (seconds * 1000);
    }

    private static long ogg(byte[] d) throws IOException {
        ByteBuffer buf = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        if (buf.getInt(0) != 0x5367674F) throw new IOException("Not an OGG file");
        int ident = 27 + (d[26] & 0xFF);
        // 0x01 + "vorbis"; Opus and others also use the OGG container
        if (d[ident] != 1 || d[ident + 1] != 'v' || d[ident + 2] != 'o' || d[ident + 6] != 's') {
            throw new IOException("Only Vorbis audio is supported in OGG files");
        }
        int rate = buf.getInt(ident + 12);
        if (rate <= 0) throw new IOException("Bad sample rate");
        for (int i = d.length - 27; i >= 0; i--) {
            if (buf.getInt(i) == 0x5367674F && buf.getLong(i + 6) > 0) return buf.getLong(i + 6) * 1000 / rate;
        }
        return 0;
    }

    private static long wav(byte[] d) throws IOException {
        ByteBuffer buf = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        if (buf.getInt(0) != 0x46464952 || buf.getInt(8) != 0x45564157) throw new IOException("Not a WAV file");
        int byteRate = 0;
        long pos = 12;
        while (pos + 8 <= d.length) {
            int id = buf.getInt((int) pos);
            long size = buf.getInt((int) pos + 4) & 0xFFFFFFFFL;
            if (id == 0x20746D66) byteRate = buf.getInt((int) pos + 16);
            if (id == 0x61746164) {
                if (byteRate <= 0) throw new IOException("Bad WAV header");
                return Math.min(size, d.length - pos - 8) * 1000 / byteRate;
            }
            pos += 8 + size + (size & 1);
        }
        return 0;
    }
}
