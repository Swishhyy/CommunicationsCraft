package io.github.swishhyy.communicationscraft.radio;

/**
 * One number for both bands. FM is stored as tenths of a MHz, so 98.5 MHz is 985.
 * AM is stored as tens of kHz plus an offset, so 1010 kHz is 10101.
 */
public final class Frequency {
    public static final int MIN = 875;
    public static final int MAX = 1080;
    public static final int DEFAULT = 1000;
    private static final int AM = 10_000;
    private static final int AM_MIN = AM + 53;
    private static final int AM_MAX = AM + 170;
    private static final int AM_DEFAULT = AM + 100;

    private Frequency() {}

    public static boolean isAm(int frequency) {
        return frequency >= AM;
    }

    public static int min(boolean am) {
        return am ? AM_MIN : MIN;
    }

    public static int max(boolean am) {
        return am ? AM_MAX : MAX;
    }

    public static int clamp(int frequency) {
        boolean am = isAm(frequency);
        return Math.max(min(am), Math.min(max(am), frequency));
    }

    /** The frequency itself if it is in the band, otherwise the middle of the band. */
    public static int inBand(int frequency, boolean am) {
        if (isAm(frequency) != am) return am ? AM_DEFAULT : DEFAULT;
        return clamp(frequency);
    }

    /** The opposite of format: MHz for FM, kHz for AM. The result can be outside of both bands. */
    public static int parse(double shown) {
        return (int) (shown >= 200 ? AM + Math.round(shown / 10) : Math.round(shown * 10));
    }

    public static String format(int frequency) {
        return isAm(frequency) ? (frequency - AM) * 10 + " kHz" : frequency / 10 + "." + frequency % 10 + " MHz";
    }
}
