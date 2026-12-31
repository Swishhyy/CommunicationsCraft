package io.github.swishhyy.communicationscraft.radio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.radio.BootSequence.Phase;
import static org.junit.jupiter.api.Assertions.*;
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
        assertEquals(Frequency.MAX, Frequency.clamp(5000));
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

    @Test
    void amFrequencies() {
        int am = Frequency.inBand(985, true);
        assertEquals("1000 kHz", Frequency.format(am));
        assertTrue(Frequency.isAm(am));
        assertEquals("530 kHz", Frequency.format(Frequency.min(true)));
        assertEquals("1700 kHz", Frequency.format(Frequency.max(true)));
        assertEquals(985, Frequency.inBand(985, false));
        assertEquals(Frequency.DEFAULT, Frequency.inBand(am, false));
        assertEquals(985, Frequency.parse(98.5));
        assertEquals(am, Frequency.parse(1000));
        assertEquals(Frequency.max(true), Frequency.clamp(99999));
    }

    @Test
    void adsPlayBetweenSongsAndEachOneAirs() {
        Playlist playlist = new Playlist(List.of(track(1, 1000), track(2, 1000), track(3, 1000)));
        List<Track> ads = List.of(track(7, 100), track(8, 100), track(9, 100));
        List<Track> played = new ArrayList<>();
        // Two songs, an ad, a song, then the ads that had no break of their own.
        for (long time = 0; time < 3300; time += 10) {
            Track now = playlist.at(0, time, ads, 2).orElseThrow().track();
            if (played.isEmpty() || !played.getLast().equals(now)) played.add(now);
        }
        assertEquals(6, played.size());
        assertEquals(ads.get(0), played.get(2));
        assertEquals(ads.subList(1, 3), played.subList(4, 6));
        assertTrue(playlist.at(0, 50, ads, 0).filter(slot -> ads.contains(slot.track())).isEmpty());
        assertTrue(Playlist.EMPTY.at(0, 50, ads, 2).isPresent());
    }

    @Test
    void voicesAreMixedIntoAPlayableFile() throws IOException {
        VoiceRecording recording = new VoiceRecording(2);
        assertTrue(recording.wav().isEmpty());
        UUID first = UUID.randomUUID();
        short[] frame = new short[960];
        Arrays.fill(frame, (short) 20_000);
        for (int i = 0; i < 50; i++) recording.add(first, frame, i * 20L + i % 3);
        // A second voice on top clips instead of wrapping around.
        recording.add(UUID.randomUUID(), frame, 0);
        byte[] wav = recording.wav().orElseThrow();
        assertEquals(1000, AudioProbe.durationMs(AudioFormatType.WAV, wav));
        ByteBuffer samples = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(32767, samples.getShort(44));
        assertEquals(20_000, samples.getShort(44 + 2 * 1000));
        // Nothing is written past the end.
        recording.add(first, frame, 60_000);
        assertEquals(2000, AudioProbe.durationMs(AudioFormatType.WAV, recording.wav().orElseThrow()));
    }

    @Test
    void morseIsAudio() throws IOException {
        long sos = AudioProbe.durationMs(AudioFormatType.WAV, Morse.wav("SOS"));
        assertTrue(sos > 4000 && sos < 8000, "length " + sos);
        assertTrue(AudioProbe.durationMs(AudioFormatType.WAV, Morse.wav("SOS X -1200 Z 34")) > sos);
    }
}
