package io.github.swishhyy.communicationscraft.client;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import io.github.swishhyy.communicationscraft.radio.AudioFormatType;
import io.github.swishhyy.communicationscraft.radio.AudioProbe;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.Track;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RadioAudioTest {
    @TempDir
    Path temp;

    private Path resource(String name) throws IOException {
        Path file = temp.resolve(name);
        try (var in = RadioAudioTest.class.getResourceAsStream("/audio/" + name)) {
            Files.copy(in, file);
        }
        return file;
    }

    private static PcmSource open(Path file) throws IOException {
        return PcmSource.open(AudioFormatType.fromFileName(file.toString()).orElseThrow(), file);
    }

    private static short[] readAll(RadioStream stream) throws IOException {
        List<Short> samples = new ArrayList<>();
        ByteBuffer buffer;
        while ((buffer = stream.read(8192)) != null) {
            buffer.order(ByteOrder.LITTLE_ENDIAN);
            while (buffer.hasRemaining()) samples.add(buffer.getShort());
        }
        short[] result = new short[samples.size()];
        for (int i = 0; i < result.length; i++) result[i] = samples.get(i);
        return result;
    }

    private static double pitch(short[] samples, int from, int to, float rate) {
        int crossings = 0;
        for (int i = from + 1; i < to; i++) if (samples[i - 1] < 0 && samples[i] >= 0) crossings++;
        return crossings * rate / (to - from);
    }

    /** The files play 200 Hz for one second, then 1000 Hz for two. */
    @ParameterizedTest
    @ValueSource(strings = {"tone.mp3", "tone_mpeg2.mp3", "tone_vbr.mp3", "tone.ogg", "tone.wav"})
    void playsFromTheRequestedPosition(String name) throws IOException {
        Path file = resource(name);
        long duration = AudioProbe.durationMs(AudioFormatType.fromFileName(name).orElseThrow(), Files.readAllBytes(file));

        try (RadioStream start = new RadioStream(open(file), () -> 0, 0)) {
            float rate = start.getFormat().getSampleRate();
            short[] all = readAll(start);
            assertEquals(duration, all.length * 1000L / rate, 120, "the server's duration must match what the client plays");
            assertEquals(200, pitch(all, (int) (rate * 0.2F), (int) (rate * 0.8F), rate), 15);
            assertEquals(1000, pitch(all, (int) (rate * 1.4F), (int) (rate * 2.4F), rate), 30);
        }
        try (RadioStream late = new RadioStream(open(file), () -> 1500, 0)) {
            float rate = late.getFormat().getSampleRate();
            short[] rest = readAll(late);
            assertEquals(duration - 1500, rest.length * 1000L / rate, 120);
            assertEquals(1000, pitch(rest, 0, (int) rate, rate), 30);
        }
    }

    @Test
    void twoListenersWhoJoinAtDifferentTimesHearTheSameThing() throws IOException {
        Path file = resource("tone.mp3");
        try (RadioStream first = new RadioStream(open(file), () -> 0, 0);
                RadioStream second = new RadioStream(open(file), () -> 1000, 0)) {
            short[] a = readAll(first);
            short[] b = readAll(second);
            for (int i = 0; i < b.length; i++) assertEquals(a[a.length - b.length + i], b[i]);
            assertEquals(44100, a.length - b.length);
        }
    }

    @Test
    void positionPastTheEndIsSilent() throws IOException {
        try (RadioStream stream = new RadioStream(open(resource("tone.wav")), () -> 60_000, 0)) {
            assertNull(stream.read(4096));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"a.mp3", "a.ogg", "a.wav"})
    void refusesFilesThatAreNotAudio(String name) throws IOException {
        Path file = temp.resolve(name);
        Files.writeString(file, "not audio at all ".repeat(500));
        assertThrows(IOException.class, () -> open(file));
    }

    private static Track track(byte[] data) {
        String hash = HexFormat.of().formatHex(MusicLibrary.sha256().digest(data));
        return new Track(hash, "test", AudioFormatType.WAV, data.length, 1000);
    }

    @Test
    void cacheStoresCompleteDownloadsOnce() throws IOException {
        List<String> requests = new ArrayList<>();
        TrackCache cache = new TrackCache(temp.resolve("cache"), requests::add);
        Track track = track(new byte[] {1, 2, 3, 4});
        cache.fetch(track, 0);
        cache.fetch(track, 1000);
        assertEquals(List.of(track.hash()), requests, "asked only once while downloading");
        cache.receive(track.hash(), new byte[] {1, 2}, 1000, 1100);
        assertTrue(cache.find(track).isEmpty(), "not usable while incomplete");
        cache.receive(track.hash(), new byte[] {3, 4}, 1000, 1200);
        assertArrayEquals(new byte[] {1, 2, 3, 4}, Files.readAllBytes(cache.find(track).orElseThrow()));
    }

    @Test
    void cacheRefusesWrongOrOversizedData() {
        TrackCache cache = new TrackCache(temp.resolve("cache"), hash -> {});
        Track track = track(new byte[] {1, 2, 3, 4});
        cache.fetch(track, 0);
        cache.receive(track.hash(), new byte[] {9, 9, 9, 9}, 1000, 0);
        assertTrue(cache.find(track).isEmpty());
        cache.cancel();
        cache.fetch(track, 0);
        cache.receive(track.hash(), new byte[] {1, 2, 3, 4, 5}, 1000, 0);
        assertTrue(cache.find(track).isEmpty());
    }

    @Test
    void cacheDeletesTheOldestFirst() {
        TrackCache cache = new TrackCache(temp.resolve("cache"), hash -> {});
        List<Track> tracks = new ArrayList<>();
        for (byte i = 0; i < 3; i++) {
            byte[] data = {i, i, i, i};
            Track track = track(data);
            tracks.add(track);
            cache.fetch(track, 0);
            cache.receive(track.hash(), data, 8, 0);
            cache.touch(cache.find(track).orElseThrow(), 1_000_000L * (i + 1));
        }
        assertTrue(cache.find(tracks.get(0)).isEmpty());
        assertTrue(cache.find(tracks.get(1)).isPresent());
        assertTrue(cache.find(tracks.get(2)).isPresent());
    }
}
