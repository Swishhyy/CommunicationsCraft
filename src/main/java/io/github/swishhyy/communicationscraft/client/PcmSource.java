package io.github.swishhyy.communicationscraft.client;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import io.github.swishhyy.communicationscraft.radio.AudioFormatType;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.DecoderException;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import net.minecraft.client.sounds.JOrbisAudioStream;

/** Decoded audio as mono blocks. Mono, because the game only positions mono sounds in the world. */
interface PcmSource extends Closeable {
    int sampleRate();

    /** @return the next samples, or null at the end */
    short[] next() throws IOException;

    static PcmSource open(AudioFormatType format, Path file) throws IOException {
        InputStream in = new BufferedInputStream(Files.newInputStream(file));
        try {
            return switch (format) {
                case MP3 -> new Mp3(in);
                case OGG -> new Ogg(in);
                case WAV -> new Wav(in);
            };
        } catch (IOException | RuntimeException e) {
            in.close();
            throw e instanceof IOException io ? io : new IOException("Not real audio", e);
        }
    }

    private static short[] downmix(short[] samples, int length, int channels) {
        short[] mono = new short[length / channels];
        for (int i = 0; i < mono.length; i++) {
            int sum = 0;
            for (int c = 0; c < channels; c++) sum += samples[i * channels + c];
            mono[i] = (short) (sum / channels);
        }
        return mono;
    }

    final class Mp3 implements PcmSource {
        private final Bitstream bits;
        private final Decoder decoder = new Decoder();
        private final int sampleRate;
        private short[] first;

        private Mp3(InputStream in) throws IOException {
            bits = new Bitstream(in);
            Header header = readHeader();
            if (header == null) throw new IOException("No MP3 frames");
            sampleRate = header.frequency();
            first = decode(header);
        }

        private Header readHeader() throws IOException {
            try {
                return bits.readFrame();
            } catch (BitstreamException e) {
                throw new IOException(e);
            }
        }

        private short[] decode(Header header) {
            try {
                SampleBuffer buffer = (SampleBuffer) decoder.decodeFrame(header, bits);
                return downmix(buffer.getBuffer(), buffer.getBufferLength(), buffer.getChannelCount());
            } catch (DecoderException | ArrayIndexOutOfBoundsException e) {
                // One damaged frame becomes a short silence, so the rest stays in sync.
                return new short[header.version() == Header.MPEG1 ? 1152 : 576];
            } finally {
                bits.closeFrame();
            }
        }

        @Override
        public int sampleRate() {
            return sampleRate;
        }

        @Override
        public short[] next() throws IOException {
            if (first != null) {
                short[] block = first;
                first = null;
                return block;
            }
            Header header = readHeader();
            return header == null ? null : decode(header);
        }

        @Override
        public void close() throws IOException {
            try {
                bits.close();
            } catch (BitstreamException e) {
                throw new IOException(e);
            }
        }
    }

    final class Ogg implements PcmSource {
        private final JOrbisAudioStream stream;
        private final FloatArrayList samples = new FloatArrayList();

        private Ogg(InputStream in) throws IOException {
            stream = new JOrbisAudioStream(in);
        }

        @Override
        public int sampleRate() {
            return (int) stream.getFormat().getSampleRate();
        }

        @Override
        public short[] next() throws IOException {
            samples.clear();
            while (samples.isEmpty()) {
                if (!stream.readChunk(samples::add)) break;
            }
            if (samples.isEmpty()) return null;
            short[] pcm = new short[samples.size()];
            for (int i = 0; i < pcm.length; i++) pcm[i] = (short) Math.clamp(Math.round(samples.getFloat(i) * 32767), -32768, 32767);
            return downmix(pcm, pcm.length, stream.getFormat().getChannels());
        }

        @Override
        public void close() throws IOException {
            stream.close();
        }
    }

    final class Wav implements PcmSource {
        private static final int BLOCK_FRAMES = 1024;
        private final AudioInputStream stream;

        private Wav(InputStream in) throws IOException {
            try {
                AudioInputStream source = AudioSystem.getAudioInputStream(in);
                AudioFormat f = source.getFormat();
                stream = AudioSystem.getAudioInputStream(
                        new AudioFormat(f.getSampleRate(), 16, f.getChannels(), true, false), source);
            } catch (UnsupportedAudioFileException e) {
                throw new IOException(e);
            }
        }

        @Override
        public int sampleRate() {
            return (int) stream.getFormat().getSampleRate();
        }

        @Override
        public short[] next() throws IOException {
            int channels = stream.getFormat().getChannels();
            byte[] bytes = stream.readNBytes(BLOCK_FRAMES * channels * 2);
            if (bytes.length < channels * 2) return null;
            short[] pcm = new short[bytes.length / 2];
            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
            return downmix(pcm, pcm.length, channels);
        }

        @Override
        public void close() throws IOException {
            stream.close();
        }
    }

    /** Endless static for an empty frequency. */
    final class Static implements PcmSource {
        private final Random random = new Random();

        @Override
        public int sampleRate() {
            return 22050;
        }

        @Override
        public short[] next() {
            short[] block = new short[1024];
            for (int i = 0; i < block.length; i++) block[i] = (short) (random.nextGaussian() * 1500);
            return block;
        }

        @Override
        public void close() {}
    }
}
