package io.github.swishhyy.communicationscraft.client;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;
import java.util.function.LongSupplier;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.AudioStream;

/** Feeds a track to the game's sound engine, starting at the position the station has reached. */
final class RadioStream implements AudioStream {
    private final PcmSource source;
    private final LongSupplier targetMs;
    private final float noise;
    private final Random random = new Random();
    private long samplesPassed;
    private short[] block = new short[0];
    private int blockPos;
    private boolean started;

    /**
     * Decodes up to the current position, which can take a moment, so call this off the main thread.
     *
     * @param targetMs position to play right now; read again until decoding has caught up with it
     * @param noise share of static mixed in, 0 to 1
     */
    RadioStream(PcmSource source, LongSupplier targetMs, float noise) throws IOException {
        this.source = source;
        this.targetMs = targetMs;
        this.noise = noise;
        catchUp();
    }

    private void catchUp() throws IOException {
        while (block != null) {
            long behind = targetMs.getAsLong() * source.sampleRate() / 1000 - samplesPassed;
            if (behind <= 0) return;
            int step = (int) Math.min(behind, block.length - blockPos);
            blockPos += step;
            samplesPassed += step;
            if (blockPos == block.length) nextBlock();
        }
    }

    private void nextBlock() throws IOException {
        block = source.next();
        blockPos = 0;
    }

    @Override
    public AudioFormat getFormat() {
        return new AudioFormat(source.sampleRate(), 16, 1, true, false);
    }

    /** @return null at the end of the track */
    @Override
    public ByteBuffer read(int size) throws IOException {
        if (!started) {
            started = true;
            catchUp();
        }
        ByteBuffer out = ByteBuffer.allocateDirect(size & ~1).order(ByteOrder.LITTLE_ENDIAN);
        while (out.hasRemaining() && block != null) {
            if (blockPos == block.length) {
                nextBlock();
                continue;
            }
            float sample = block[blockPos++];
            if (noise > 0) sample = sample * (1 - noise) + (float) random.nextGaussian() * 3000 * noise;
            out.putShort((short) Math.clamp((int) sample, -32768, 32767));
            samplesPassed++;
        }
        out.flip();
        return out.hasRemaining() ? out : null;
    }

    @Override
    public void close() throws IOException {
        source.close();
    }
}
