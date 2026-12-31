package io.github.swishhyy.communicationscraft.radio;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import io.github.swishhyy.communicationscraft.radio.BootSequence.Phase;
import org.junit.jupiter.api.Test;

class RadioLogicTest {
    private static Track track(int id, long durationMs) {
        return new Track("%064x".formatted(id), "Track " + id, AudioFormatType.MP3, 1000, durationMs);
    }

    @Test
    void higherAntennaReachesFurther() {
        RangeTable table = new RangeTable(List.of("50:500", "100:1500", "240:8000"));
        assertEquals(0, table.radius(0));
        assertEquals(500, table.radius(10));
        assertEquals(1000, table.radius(75));
        assertEquals(1500, table.radius(100));
        assertEquals(8000, table.radius(300));
        for (int h = 1; h < 300; h++) assertTrue(table.radius(h + 1) >= table.radius(h));
    }

    @Test
    void rangeTableRejectsNonsense() {
        assertTrue(RangeTable.isValid("50:500"));
        assertFalse(RangeTable.isValid("50"));
        assertFalse(RangeTable.isValid("a:b"));
        assertFalse(RangeTable.isValid("-5:100"));
        assertFalse(RangeTable.isValid(50));
    }

    @Test
    void frequencies() {
        assertEquals("98.5 MHz", Frequency.format(985));
        assertEquals("100.0 MHz", Frequency.format(1000));
        assertEquals(Frequency.MIN, Frequency.clamp(-1));
        assertEquals(Frequency.MAX, Frequency.clamp(99999));
    }

    @Test
    void lightsClimbTheMastOneByOne() {
        for (int height : new int[] {1, 7, 50, 240}) {
            int previous = 0;
            for (int t = 0; t <= BootSequence.duration(height); t++) {
                int lit = BootSequence.litMasts(Phase.BOOTING, t, height);
                assertTrue(lit == previous || lit == previous + 1, "jumped at tick " + t);
                if (lit < height) assertFalse(BootSequence.antennaLit(Phase.BOOTING, t, height));
                previous = lit;
            }
            assertEquals(height, previous);
            assertTrue(BootSequence.antennaLit(Phase.BOOTING, BootSequence.duration(height), height));
            assertTrue(BootSequence.beaconLit(Phase.BOOTING, BootSequence.duration(height), height));
        }
        assertEquals(160, BootSequence.duration(10), "8 seconds");
        assertTrue(BootSequence.duration(240) > 160, "longer for tall towers");
    }

    @Test
    void lightsDieFromTheTop() {
        assertEquals(20, BootSequence.litMasts(Phase.OFF, 0, 20));
        assertEquals(10, BootSequence.litMasts(Phase.OFF, 20, 20));
        assertEquals(0, BootSequence.litMasts(Phase.OFF, 40, 20));
        assertEquals(0, BootSequence.litMasts(Phase.OFF, Long.MAX_VALUE / 4, 20));
    }

    @Test
    void clockSkipsPausesButNotLag() {
        RadioClock clock = new RadioClock(5000, 1000);
        clock.advance(100, false);
        assertEquals(5000, clock.now());
        clock.advance(600, false);
        assertEquals(5500, clock.now());
        clock.advance(60_600, false);
        assertEquals(6500, clock.now(), "a long gap is a pause");
        clock.advance(60_700, true);
        assertEquals(6500, clock.now());
        clock.advance(60_800, false);
        assertEquals(6600, clock.now());
    }

    @Test
    void playlistPlaysEveryTrackOnceAndNeverGaps() {
        Playlist playlist = new Playlist(List.of(track(1, 1000), track(2, 2500), track(3, 700)));
        Playlist.Slot previous = playlist.at(42, 0).orElseThrow();
        Set<Track> heard = new HashSet<>();
        for (long t = 1; t < 4200 * 5; t++) {
            Playlist.Slot slot = playlist.at(42, t).orElseThrow();
            heard.add(slot.track());
            if (slot.positionMs() == 0) {
                assertEquals(previous.track().durationMs() - 1, previous.positionMs());
                assertEquals(previous.next(), slot.track(), "the announced next track must really follow");
            } else {
                assertEquals(previous.positionMs() + 1, slot.positionMs());
                assertEquals(previous.track(), slot.track());
            }
            previous = slot;
        }
        assertEquals(3, heard.size());
        assertTrue(Playlist.EMPTY.at(42, 0).isEmpty());
    }

    @Test
    void trackHashCannotBeAPath() {
        assertThrows(IllegalArgumentException.class,
                () -> new Track("../../mods/evil.jar", "x", AudioFormatType.MP3, 1, 1));
    }

    @Test
    void probesDurations() throws IOException {
        // Encoders pad MP3 files by a few frames.
        assertDuration("tone.mp3", 3000, 120);
        assertDuration("tone_mpeg2.mp3", 3000, 160);
        assertDuration("tone_vbr.mp3", 3000, 120);
        assertDuration("tone.ogg", 3000, 5);
        assertDuration("tone.wav", 3000, 1);
    }

    private static void assertDuration(String name, long expected, long tolerance) throws IOException {
        try (var in = RadioLogicTest.class.getResourceAsStream("/audio/" + name)) {
            long ms = AudioProbe.durationMs(AudioFormatType.fromFileName(name).orElseThrow(), in.readAllBytes());
            assertEquals(expected, ms, tolerance, name);
        }
    }

    @Test
    void probeRejectsOtherFiles() {
        for (AudioFormatType type : AudioFormatType.values()) {
            assertThrows(IOException.class, () -> AudioProbe.durationMs(type, new byte[0]));
            assertThrows(IOException.class, () -> AudioProbe.durationMs(type, new byte[100]));
            assertThrows(IOException.class, () -> AudioProbe.durationMs(type, "this is just some text, not audio".repeat(9).getBytes()));
        }
    }
}
