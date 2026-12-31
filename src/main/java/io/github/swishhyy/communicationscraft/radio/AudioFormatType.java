package io.github.swishhyy.communicationscraft.radio;

import java.util.Locale;
import java.util.Optional;

public enum AudioFormatType {
    MP3, OGG, WAV;

    public static Optional<AudioFormatType> fromFileName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        for (AudioFormatType type : values()) {
            if (lower.endsWith("." + type.name().toLowerCase(Locale.ROOT))) return Optional.of(type);
        }
        return Optional.empty();
    }
}
