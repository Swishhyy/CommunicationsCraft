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

    public record Slot(Track track, long positionMs, Track next) {}

    public Playlist(List<Track> tracks) {
        this.tracks = List.copyOf(tracks);
    }

    public List<Track> tracks() {
        return tracks;
    }

    public Optional<Slot> at(long seed, long clockMs) {
        return at(seed, clockMs, List.of(), 0);
    }

    /**
     * @param ads short recordings played between songs, in turn
     * @param every songs between two ads, 0 for no ads
     */
    public Optional<Slot> at(long seed, long clockMs, List<Track> ads, int every) {
        // Every cycle has the same content, so its length is known without adding up all cycles before it.
        List<Track> cycleTracks = order(seed, 0, ads, every);
        long totalMs = cycleTracks.stream().mapToLong(Track::durationMs).sum();
        if (totalMs == 0) return Optional.empty();
        // The seed also shifts the start, so two stations with one file each are not in lockstep.
        long time = clockMs + Math.floorMod(seed * 31, totalMs);
        long cycle = Math.floorDiv(time, totalMs);
        long position = Math.floorMod(time, totalMs);
        List<Track> order = order(seed, cycle, ads, every);
        for (int i = 0; i < order.size(); i++) {
            Track track = order.get(i);
            if (position < track.durationMs()) {
                Track next = i + 1 < order.size() ? order.get(i + 1) : order(seed, cycle + 1, ads, every).getFirst();
                return Optional.of(new Slot(track, position, next));
            }
            position -= track.durationMs();
        }
        throw new AssertionError("Position past the end of the playlist");
    }

    private List<Track> order(long seed, long cycle, List<Track> ads, int every) {
        List<Track> songs = new ArrayList<>(tracks);
        Collections.shuffle(songs, new Random(seed * 1_000_003 + cycle));
        if (every <= 0 || ads.isEmpty()) return songs;
        List<Track> order = new ArrayList<>();
        int played = 0;
        for (int i = 0; i < songs.size(); i++) {
            order.add(songs.get(i));
            if ((i + 1) % every == 0) order.add(ads.get(played++ % ads.size()));
        }
        // A short playlist has fewer breaks than ads. The rest follow at the end, so each one airs.
        while (played < ads.size()) order.add(ads.get(played++));
        return order;
    }
}
