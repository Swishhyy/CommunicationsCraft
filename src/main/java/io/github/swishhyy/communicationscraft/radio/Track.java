package io.github.swishhyy.communicationscraft.radio;

/** @param hash lower case SHA-256 of the file, also its name in the client cache */
public record Track(String hash, String title, AudioFormatType format, long size, long durationMs) {
    public static final int MAX_TITLE = 128;

    public Track {
        // The hash becomes a file name on the client, so never let a server send a path.
        if (!hash.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("Bad track hash");
        if (size <= 0 || durationMs <= 0) throw new IllegalArgumentException("Empty track");
        if (title.length() > MAX_TITLE) title = title.substring(0, MAX_TITLE);
    }
}
