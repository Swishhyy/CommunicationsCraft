package io.github.swishhyy.communicationscraft.radio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HexFormat;

/** Writes 16 bit mono WAV files. */
public final class Wav {
    private Wav() {}

    /** The track entry for a file that came from {@link #encode}. */
    public static Track describe(byte[] wav, String title) {
        try {
            return new Track(HexFormat.of().formatHex(MusicLibrary.sha256().digest(wav)), title,
                    AudioFormatType.WAV, wav.length, AudioProbe.durationMs(AudioFormatType.WAV, wav));
        } catch (IOException e) {
            throw new IllegalArgumentException(e);
        }
    }

    public static byte[] encode(short[] samples, int length, int rate) {
        int size = length * 2;
        ByteBuffer out = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(0x46464952).putInt(36 + size).putInt(0x45564157); // RIFF, WAVE
        out.putInt(0x20746D66).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
        out.putInt(0x61746164).putInt(size);
        for (int i = 0; i < length; i++) out.putShort(samples[i]);
        return out.array();
    }
}
