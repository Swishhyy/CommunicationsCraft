package io.github.swishhyy.communicationscraft.radio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * What a station plays is a pure function of its seed and the clock, so stations
 * need no ticking and every receiver on a station agrees.
 */
public final class Playlist {
    public static final Playlist EMPTY = new Playlist(List.of());

    private final List<Track> tracks;
    private final long totalMs;

    public record Slot(Track track, long positionMs, Track next) {}

    public Playlist(List<Track> tracks) {
        this.tracks = List.copyOf(tracks);
        this.totalMs = tracks.stream().mapToLong(Track::durationMs).sum();
    }

    public List<Track> tracks() {
        return tracks;
    }

    public Optional<Slot> at(long seed, long clockMs) {
        if (tracks.isEmpty()) return Optional.empty();
        // The seed also shifts the start, so two stations with one file each are not in lockstep.
        long time = clockMs + Math.floorMod(seed * 31, totalMs);
        long cycle = Math.floorDiv(time, totalMs);
        long position = Math.floorMod(time, totalMs);
        List<Track> order = order(seed, cycle);
        for (int i = 0; i < order.size(); i++) {
            Track track = order.get(i);
            if (position < track.durationMs()) {
                Track next = i + 1 < order.size() ? order.get(i + 1) : order(seed, cycle + 1).getFirst();
                return Optional.of(new Slot(track, position, next));
            }
            position -= track.durationMs();
        }
        throw new AssertionError("Position past the end of the playlist");
    }

    private List<Track> order(long seed, long cycle) {
        List<Track> order = new ArrayList<>(tracks);
        Collections.shuffle(order, new Random(seed * 1_000_003 + cycle));
        return order;
    }
}
