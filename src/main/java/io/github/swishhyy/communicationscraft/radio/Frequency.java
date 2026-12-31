package io.github.swishhyy.communicationscraft.radio;

/** FM frequencies are stored as tenths of a MHz, so 98.5 MHz is 985. */
public final class Frequency {
    public static final int MIN = 875;
    public static final int MAX = 1080;
    public static final int DEFAULT = 1000;

    private Frequency() {}

    public static int clamp(int tenths) {
        return Math.max(MIN, Math.min(MAX, tenths));
    }

    public static String format(int tenths) {
        return tenths / 10 + "." + tenths % 10 + " MHz";
    }
}
