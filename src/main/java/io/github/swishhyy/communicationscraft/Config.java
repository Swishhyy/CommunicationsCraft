package io.github.swishhyy.communicationscraft;

import java.util.List;
import io.github.swishhyy.communicationscraft.radio.RangeTable;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class Config {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue TOWER_BUFFER;
    public static final ModConfigSpec.IntValue TOWER_USAGE;
    public static final ModConfigSpec.IntValue GENERATOR_OUTPUT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> FM_RANGE;
    public static final ModConfigSpec.IntValue LOADED_TOWERS_PER_PLAYER;
    public static final ModConfigSpec.IntValue MAX_TRACK_MEGABYTES;
    public static final ModConfigSpec.IntValue DOWNLOAD_KILOBYTES_PER_SECOND;
    public static final ModConfigSpec.IntValue CLIENT_CACHE_MEGABYTES;
    public static final ModConfigSpec.IntValue MIC_RADIUS;
    public static final ModConfigSpec.IntValue WALKIE_RANGE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("power");
        TOWER_BUFFER = b.comment("Energy a tower base can store, in FE.")
                .defineInRange("towerBuffer", 50_000, 1_000, 100_000_000);
        TOWER_USAGE = b.comment("Energy a running tower uses, in FE per tick.")
                .defineInRange("towerUsage", 20, 0, 1_000_000);
        GENERATOR_OUTPUT = b.comment("Energy the coal generator makes, in FE per tick.")
                .defineInRange("generatorOutput", 40, 1, 1_000_000);
        b.pop().push("towers");
        FM_RANGE = b.comment("FM antenna range as \"mast height:radius in blocks\", linear in between.")
                .defineListAllowEmpty("fmRange",
                        List.of("1:150", "25:500", "50:1000", "100:2000", "175:3500", "240:5000"),
                        () -> "1:150", RangeTable::isValid);
        LOADED_TOWERS_PER_PLAYER = b.comment(
                        "How many on-air towers per player keep their own chunk loaded, so they work with nobody nearby.",
                        "A generator must be in the same chunk as the base to keep running. 0 turns this off.")
                .defineInRange("loadedTowersPerPlayer", 4, 0, 1_000);
        b.pop().push("music");
        MAX_TRACK_MEGABYTES = b.comment("Larger music files are skipped by the server and refused by the client.")
                .defineInRange("maxTrackMegabytes", 64, 1, 512);
        DOWNLOAD_KILOBYTES_PER_SECOND = b.comment("Upload speed the server uses for each player who downloads a track.")
                .defineInRange("downloadKilobytesPerSecond", 1024, 16, 16_384);
        CLIENT_CACHE_MEGABYTES = b.comment("Client only: disk space for downloaded tracks. The oldest are deleted first.")
                .defineInRange("clientCacheMegabytes", 1024, 16, 65_536);
        b.pop().push("voice");
        MIC_RADIUS = b.comment("How close, in blocks, a player must be for a live microphone to hear them.")
                .defineInRange("microphoneRadius", 6, 1, 32);
        WALKIE_RANGE = b.comment("Walkie-talkie range in blocks.")
                .defineInRange("walkieRange", 500, 1, 100_000);
        b.pop();
        SPEC = b.build();
    }

    private static List<? extends String> rangeSource;
    private static RangeTable rangeTable;

    private Config() {}

    public static RangeTable fmRange() {
        List<? extends String> source = FM_RANGE.get();
        if (source != rangeSource) {
            rangeTable = new RangeTable(source);
            rangeSource = source;
        }
        return rangeTable;
    }
}
