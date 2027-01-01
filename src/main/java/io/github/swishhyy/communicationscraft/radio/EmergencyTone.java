package io.github.swishhyy.communicationscraft.radio;

import java.util.Optional;

/** What an emergency broadcast plays while nobody speaks into a microphone of the tower. */
final class EmergencyTone {
    private static final int RATE = 8000;
    private static final int SECONDS = 6;
    private static final int TONE_SECONDS = 3;
    private static final byte[] FILE = create();
    static final Track TRACK = Wav.describe(FILE, "Emergency broadcast");

    private EmergencyTone() {}

    private static byte[] create() {
        short[] samples = new short[SECONDS * RATE];
        for (int i = 0; i < TONE_SECONDS * RATE; i++) {
            double time = 2 * Math.PI * i / RATE;
            samples[i] = (short) (5000 * (Math.sin(853 * time) + Math.sin(960 * time)));
        }
        return Wav.encode(samples, samples.length, RATE);
    }

    static Optional<byte[]> file(String hash) {
        return TRACK.hash().equals(hash) ? Optional.of(FILE) : Optional.empty();
    }
}
