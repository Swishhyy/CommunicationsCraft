package io.github.swishhyy.communicationscraft.radio;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The looping message of abandoned towers. */
public final class Morse {
    private static final int RATE = 8000;
    private static final int UNIT = RATE * 80 / 1000;
    private static final int PITCH = 620;
    private static final int PAUSE_SECONDS = 4;
    private static final Map<Character, String> CODES = Map.ofEntries(
            Map.entry('S', "..."), Map.entry('O', "---"), Map.entry('X', "-..-"), Map.entry('Z', "--.."),
            Map.entry('-', "-....-"), Map.entry('0', "-----"), Map.entry('1', ".----"), Map.entry('2', "..---"),
            Map.entry('3', "...--"), Map.entry('4', "....-"), Map.entry('5', "....."), Map.entry('6', "-...."),
            Map.entry('7', "--..."), Map.entry('8', "---.."), Map.entry('9', "----."));

    private Morse() {}

    /** Characters without a code become a pause between words. */
    public static byte[] wav(String text) {
        List<Boolean> units = new ArrayList<>();
        for (char letter : text.toCharArray()) {
            for (char sign : CODES.getOrDefault(letter, "").toCharArray()) {
                for (int i = 0; i < (sign == '-' ? 3 : 1); i++) units.add(true);
                units.add(false);
            }
            units.add(false);
            units.add(false);
        }
        int length = units.size() * UNIT + PAUSE_SECONDS * RATE;
        short[] samples = new short[length];
        for (int i = 0; i < units.size() * UNIT; i++) {
            if (units.get(i / UNIT)) samples[i] = (short) (9000 * Math.sin(2 * Math.PI * PITCH * i / RATE));
        }
        return Wav.encode(samples, length, RATE);
    }
}
