package io.github.swishhyy.communicationscraft.radio;

/**
 * Timing of the tower lights. The server only stores a phase and its start tick;
 * the client works out which lamps are lit from that.
 */
public final class BootSequence {
    public enum Phase { OFF, BOOTING, ON }

    public static final int SCREEN_TICKS = 20;
    public static final int ANTENNA_TICKS = 20;
    public static final int BEACON_TICKS = 20;
    /** Keeps short towers at 8 seconds in total. */
    private static final int MIN_MAST_TICKS = 100;
    private static final int TICKS_PER_MAST = 2;
    private static final int SHUTDOWN_TICKS = 40;

    private BootSequence() {}

    private static int mastTicks(int height) {
        return Math.max(MIN_MAST_TICKS, height * TICKS_PER_MAST);
    }

    public static int duration(int height) {
        return SCREEN_TICKS + mastTicks(height) + ANTENNA_TICKS + BEACON_TICKS;
    }

    /** Number of lit mast lamps, counted from the bottom. */
    public static int litMasts(Phase phase, long elapsed, int height) {
        return switch (phase) {
            case ON -> height;
            case BOOTING -> (int) Math.clamp((elapsed - SCREEN_TICKS) * height / mastTicks(height), 0, height);
            case OFF -> (int) Math.clamp(height - elapsed * height / SHUTDOWN_TICKS, 0, height);
        };
    }

    public static boolean screenLit(Phase phase) {
        return phase != Phase.OFF;
    }

    public static boolean antennaLit(Phase phase, long elapsed, int height) {
        return phase == Phase.ON || phase == Phase.BOOTING && elapsed >= SCREEN_TICKS + mastTicks(height);
    }

    public static boolean beaconLit(Phase phase, long elapsed, int height) {
        return phase == Phase.ON || phase == Phase.BOOTING && elapsed >= SCREEN_TICKS + mastTicks(height) + ANTENNA_TICKS;
    }
}
