package io.github.swishhyy.communicationscraft.radio;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Mixes the voices of one or more players into one short recording. Written by the voice thread. */
public final class VoiceRecording {
    private static final int VOICE_RATE = 48_000;
    static final int RATE = 24_000;
    /** A talker who was silent for longer than this starts again at the current time. */
    private static final int GAP = RATE / 5;

    private final short[] samples;
    private final Map<UUID, Integer> cursors = new HashMap<>();
    private final long startedNanos = System.nanoTime();
    private int end;

    public VoiceRecording(int seconds) {
        samples = new short[seconds * RATE];
    }

    public long maxMs() {
        return samples.length * 1000L / RATE;
    }

    public void add(UUID talker, short[] voice) {
        add(talker, voice, (System.nanoTime() - startedNanos) / 1_000_000);
    }

    /** @param voice samples as voice chat has them, 48 kHz mono */
    synchronized void add(UUID talker, short[] voice, long elapsedMs) {
        int now = (int) Math.min(elapsedMs * RATE / 1000, samples.length);
        int at = cursors.getOrDefault(talker, now);
        if (Math.abs(now - at) > GAP) at = now;
        int step = VOICE_RATE / RATE;
        for (int i = 0; i + step <= voice.length && at < samples.length; i += step, at++) {
            samples[at] = (short) Math.clamp(samples[at] + (voice[i] + voice[i + 1]) / 2, -32768, 32767);
        }
        cursors.put(talker, at);
        end = Math.max(end, at);
    }

    /** The recording as a file, or empty if nobody said anything. */
    public synchronized Optional<byte[]> wav() {
        return end == 0 ? Optional.empty() : Optional.of(Wav.encode(samples, end, RATE));
    }
}
