package io.github.swishhyy.communicationscraft.radio;

/**
 * Milliseconds of real time during which the game was running. Music follows this
 * instead of game ticks, so server lag never changes the playback speed.
 */
public final class RadioClock {
    private final long maxStep;
    private volatile long now;
    private long lastReal = -1;

    /** @param maxStep longest gap counted as running; a single player pause shows up as one long gap */
    public RadioClock(long start, long maxStep) {
        this.now = start;
        this.maxStep = maxStep;
    }

    public void advance(long realMillis, boolean paused) {
        if (lastReal >= 0 && !paused) now += Math.clamp(realMillis - lastReal, 0, maxStep);
        lastReal = realMillis;
    }

    public long now() {
        return now;
    }
}
