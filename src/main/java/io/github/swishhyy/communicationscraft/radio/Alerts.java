package io.github.swishhyy.communicationscraft.radio;

import java.util.Map;
import java.util.WeakHashMap;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.item.Carried;
import io.github.swishhyy.communicationscraft.item.CodeItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.ServerLevelData;

/** Messages to pagers. */
public final class Alerts {
    private static final int WARNING_TICKS = 1200;
    private static final Map<ServerLevel, Boolean> THUNDER = new WeakHashMap<>();

    private Alerts() {}

    /** Pages everyone with a pager on a code who is covered by the same tower as the sensor. @return how many */
    public static int page(ServerLevel level, BlockPos sensor, String code, String message) {
        if (code.isEmpty()) return 0;
        TowerNetwork network = TowerNetwork.get(level);
        Component text = message.isEmpty() ? Component.translatable("communicationscraft.pager.alert", code)
                : Component.translatable("communicationscraft.pager.message", code, message);
        int paged = 0;
        for (ServerPlayer player : level.players()) {
            if (Carried.stacks(player, ModContent.PAGER).anyMatch(pager -> CodeItem.code(pager).equals(code))
                    && network.connects(TowerModule.ALERT, sensor, player.blockPosition())) {
                beep(player, text);
                paged++;
            }
        }
        return paged;
    }

    static void tickWeather(ServerLevel level) {
        if (!level.dimensionType().hasSkyLight() || !(level.getLevelData() instanceof ServerLevelData weather)) return;
        boolean thunder = level.isThundering();
        boolean wasThunder = Boolean.TRUE.equals(THUNDER.put(level, thunder));
        String warning = thunder && !wasThunder ? "thunder"
                : !weather.isRaining() && weather.getClearWeatherTime() == 0 && weather.getRainTime() == WARNING_TICKS
                && level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE) ? "rain" : null;
        if (warning == null) return;
        TowerNetwork network = TowerNetwork.get(level);
        for (ServerPlayer player : level.players()) {
            if (Carried.stacks(player, ModContent.PAGER).findAny().isPresent()
                    && network.covering(TowerModule.ALERT, player.blockPosition()).isPresent()) {
                beep(player, Component.translatable("communicationscraft.pager." + warning));
            }
        }
    }

    private static void beep(ServerPlayer player, Component text) {
        player.sendSystemMessage(text.copy().withStyle(ChatFormatting.GOLD));
        player.playNotifySound(SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 1, 1.8F);
    }
}
