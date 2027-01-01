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

    public static final ModConfigSpec.IntValue MODULE_USAGE;
    public static final ModConfigSpec.IntValue JAMMER_USAGE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> AM_RANGE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> AE2_RANGE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> MODULE_RANGE;
    public static final ModConfigSpec.BooleanValue ABANDONED_TOWERS;
    public static final ModConfigSpec.IntValue ABANDONED_SPACING;
    public static final ModConfigSpec.EnumValue<UploadAccess> UPLOAD_ACCESS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> UPLOAD_WHITELIST;
    public static final ModConfigSpec.IntValue UPLOAD_MEGABYTES;
    public static final ModConfigSpec.IntValue UPLOAD_MINUTES;
    public static final ModConfigSpec.IntValue UPLOAD_MEGABYTES_PER_PLAYER;
    public static final ModConfigSpec.IntValue UPLOAD_MEGABYTES_TOTAL;
    public static final ModConfigSpec.IntValue RECORDING_SECONDS;
    public static final ModConfigSpec.IntValue RECORDING_STORAGE_MEGABYTES;
    public static final ModConfigSpec.IntValue WIND_OUTPUT;
    public static final ModConfigSpec.IntValue BATTERY_CAPACITY;
    public static final ModConfigSpec.IntValue LIGHTNING_ENERGY;
    public static final ModConfigSpec.BooleanValue EMERGENCY_BROADCASTS;
    public static final ModConfigSpec.BooleanValue JAMMER_ENABLED;
    public static final ModConfigSpec.IntValue JAMMER_RADIUS;
    public static final ModConfigSpec.IntValue HANDHELD_RADAR_RADIUS;
    public static final ModConfigSpec.IntValue SCREEN_RADAR_RADIUS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("power");
        TOWER_BUFFER = b.comment("Energy a tower base can store, in FE.")
                .defineInRange("towerBuffer", 50_000, 1_000, 100_000_000);
        TOWER_USAGE = b.comment("Energy a running tower uses, in FE per tick.")
                .defineInRange("towerUsage", 20, 0, 1_000_000);
        GENERATOR_OUTPUT = b.comment("Energy the coal generator makes, in FE per tick.")
                .defineInRange("generatorOutput", 40, 1, 1_000_000);
        MODULE_USAGE = b.comment("Extra energy a tower uses for each module, in FE per tick.")
                .defineInRange("moduleUsage", 10, 0, 1_000_000);
        JAMMER_USAGE = b.comment("Energy a jammer uses, in FE per tick.").defineInRange("jammerUsage", 20, 0, 1_000_000);
        WIND_OUTPUT = b.comment("Energy a wind turbine makes 100 blocks above sea level in clear weather, in FE per tick.")
                .defineInRange("windTurbineOutput", 30, 0, 1_000_000);
        BATTERY_CAPACITY = b.comment("Extra energy a tower with a backup battery can store, in FE.")
                .defineInRange("batteryCapacity", 200_000, 0, 1_000_000_000);
        LIGHTNING_ENERGY = b.comment("Energy a tower lightning rod catches from one strike, in FE.")
                .defineInRange("lightningEnergy", 25_000, 0, 1_000_000_000);
        b.pop().push("towers");
        FM_RANGE = range(b, "FM antenna range as \"mast height:radius in blocks\", linear in between.", "fmRange",
                "1:150", "25:500", "50:1000", "100:2000", "175:3500", "240:5000");
        AM_RANGE = range(b, "AM antenna range.", "amRange", "1:400", "25:1200", "50:2500", "100:5000", "175:9000", "240:12000");
        AE2_RANGE = range(b, "Applied Energistics module range.", "ae2Range", "1:32", "50:500", "100:1500", "175:4000", "240:8000");
        MODULE_RANGE = range(b, "Range of every other module.", "moduleRange", "1:150", "25:500", "50:1000", "100:2000", "175:3500", "240:5000");
        ABANDONED_TOWERS = b.comment("Old towers with a looping message and loot in the overworld.").define("abandonedTowers", true);
        ABANDONED_SPACING = b.comment("One abandoned tower per square of this many chunks. Changing it moves towers that nobody has found yet.")
                .defineInRange("abandonedTowerSpacing", 48, 16, 1024);
        LOADED_TOWERS_PER_PLAYER = b.comment(
                        "How many on-air towers per player keep their own chunk loaded, so they work with nobody nearby.",
                        "A generator must be in the same chunk as the base to keep running. 0 turns this off.")
                .defineInRange("loadedTowersPerPlayer", 4, 0, 1_000);
        EMERGENCY_BROADCASTS = b.comment("Whether an alert sensor wired to a tower can take over every radio in its range.")
                .define("emergencyBroadcasts", true);
        b.pop().push("music");
        MAX_TRACK_MEGABYTES = b.comment("Larger music files are skipped by the server and refused by the client.")
                .defineInRange("maxTrackMegabytes", 64, 1, 512);
        DOWNLOAD_KILOBYTES_PER_SECOND = b.comment("Upload speed the server uses for each player who downloads a track.")
                .defineInRange("downloadKilobytesPerSecond", 1024, 16, 16_384);
        CLIENT_CACHE_MEGABYTES = b.comment("Client only: disk space for downloaded tracks. The oldest are deleted first.")
                .defineInRange("clientCacheMegabytes", 1024, 16, 65_536);
        b.push("uploads");
        UPLOAD_ACCESS = b.comment("Who may use /radio upload: OFF, OPS, WHITELIST or EVERYONE. The server can never ask a player for a file.")
                .defineEnum("uploadAccess", UploadAccess.OFF);
        UPLOAD_WHITELIST = b.comment("Player names for WHITELIST.")
                .defineListAllowEmpty("uploadWhitelist", List.of(), () -> "", name -> name instanceof String);
        UPLOAD_MEGABYTES = b.comment("Largest upload.").defineInRange("uploadMegabytes", 16, 1, 512);
        UPLOAD_MINUTES = b.comment("Longest upload.").defineInRange("uploadMinutes", 10, 1, 600);
        UPLOAD_MEGABYTES_PER_PLAYER = b.comment("All uploads of one player together.").defineInRange("uploadMegabytesPerPlayer", 64, 1, 1_000_000);
        UPLOAD_MEGABYTES_TOTAL = b.comment("All uploads of the server together.").defineInRange("uploadMegabytesTotal", 1024, 1, 1_000_000);
        b.pop().pop().push("recordings");
        RECORDING_SECONDS = b.comment("Longest tape or voicemail.").defineInRange("recordingSeconds", 30, 1, 600);
        RECORDING_STORAGE_MEGABYTES = b.comment("All tapes and voicemails of the server together.")
                .defineInRange("recordingStorageMegabytes", 256, 1, 1_000_000);
        b.pop().push("jammer");
        JAMMER_ENABLED = b.comment("Whether jammers do anything.").define("jammerEnabled", true);
        JAMMER_RADIUS = b.comment("How far a jammer reaches, in blocks.").defineInRange("jammerRadius", 64, 1, 1024);
        b.pop().push("radar");
        HANDHELD_RADAR_RADIUS = b.comment("Radius of the handheld radar, in blocks.").defineInRange("handheldRadarRadius", 64, 16, 256);
        SCREEN_RADAR_RADIUS = b.comment("Largest radius of a radar screen, in blocks. The range of the module also limits it.")
                .defineInRange("screenRadarRadius", 192, 16, 512);
        b.pop().push("voice");
        MIC_RADIUS = b.comment("How close, in blocks, a player must be for a live microphone to hear them.")
                .defineInRange("microphoneRadius", 6, 1, 32);
        WALKIE_RANGE = b.comment("Walkie-talkie range in blocks.")
                .defineInRange("walkieRange", 500, 1, 100_000);
        b.pop();
        SPEC = b.build();
    }

    public enum UploadAccess { OFF, OPS, WHITELIST, EVERYONE }

    private Config() {}

    private static ModConfigSpec.ConfigValue<List<? extends String>> range(
            ModConfigSpec.Builder b, String comment, String name, String... defaults) {
        return b.comment(comment).defineListAllowEmpty(name, List.of(defaults), () -> "1:150", RangeTable::isValid);
    }

    /** Only read when a tower changes, so parsing it again is fine. */
    public static int radius(ModConfigSpec.ConfigValue<List<? extends String>> table, int height) {
        return new RangeTable(table.get()).radius(height);
    }
}
