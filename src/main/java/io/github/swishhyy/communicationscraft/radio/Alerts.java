package io.github.swishhyy.communicationscraft.radio;

import java.util.Map;
import java.util.WeakHashMap;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.SirenBlockEntity;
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

/** Messages to pagers, and what sets off sirens. */
public final class Alerts {
    private static final int WARNING_TICKS = 1200;
    private static final int SOS_COOLDOWN = 200;
    private static final Map<ServerLevel, Boolean> THUNDER = new WeakHashMap<>();

    private Alerts() {}

    /** Pages for an alert sensor. @return how many players were paged */
    public static int page(ServerLevel level, BlockPos sensor, String code, String message) {
        return page(level, sensor, code, message.isEmpty() ? Component.translatable("communicationscraft.pager.alert", code)
                : Component.translatable("communicationscraft.pager.message", code, message), null);
    }

    /** Reaches every pager and siren with a code that is covered by the same tower as the sender. */
    private static int page(ServerLevel level, BlockPos from, String code, Component text, ServerPlayer sender) {
        if (code.isEmpty()) return 0;
        TowerNetwork network = TowerNetwork.get(level);
        RadioServer.devices(SirenBlockEntity.class).filter(siren -> siren.getLevel() == level && siren.code().equals(code)
                && network.connects(TowerModule.ALERT, from, siren.getBlockPos())).forEach(SirenBlockEntity::sound);
        int paged = 0;
        for (ServerPlayer player : level.players()) {
            if (player != sender && hasPager(player, code) && network.connects(TowerModule.ALERT, from, player.blockPosition())) {
                beep(player, text);
                paged++;
            }
        }
        return paged;
    }

    private static boolean hasPager(ServerPlayer player, String code) {
        return Carried.stacks(player, ModContent.PAGER).anyMatch(pager -> CodeItem.code(pager).equals(code));
    }

    /** Sends the player's position to everyone with the same code. @return how many got it */
    public static int sos(ServerPlayer player, String code) {
        if (code.isEmpty() || !hasPager(player, code) || player.getCooldowns().isOnCooldown(ModContent.PAGER.get())) return 0;
        player.getCooldowns().addCooldown(ModContent.PAGER.get(), SOS_COOLDOWN);
        BlockPos at = player.blockPosition();
        boolean covered = TowerNetwork.get(player.serverLevel()).covering(TowerModule.ALERT, at).isPresent();
        int paged = page(player.serverLevel(), at, code, Component.translatable("communicationscraft.pager.sos",
                player.getGameProfile().getName(), at.getX(), at.getY(), at.getZ()), player);
        player.displayClientMessage(covered ? Component.translatable("communicationscraft.pager.sos_sent", paged)
                : Component.translatable("communicationscraft.pager.no_signal"), true);
        return paged;
    }

    /** A pager calls for help when its owner dies, and tells them where their things are. */
    static void died(ServerPlayer player) {
        BlockPos at = player.blockPosition();
        if (Carried.stacks(player, ModContent.PAGER).findAny().isEmpty()
                || TowerNetwork.get(player.serverLevel()).covering(TowerModule.ALERT, at).isEmpty()) return;
        beep(player, Component.translatable("communicationscraft.pager.you_died", at.getX(), at.getY(), at.getZ()));
        Component text = Component.translatable("communicationscraft.pager.died",
                player.getGameProfile().getName(), at.getX(), at.getY(), at.getZ());
        Carried.stacks(player, ModContent.PAGER).map(CodeItem::code).distinct()
                .forEach(code -> page(player.serverLevel(), at, code, text, player));
    }

    static void tickWeather(ServerLevel level) {
        if (!level.dimensionType().hasSkyLight() || !(level.getLevelData() instanceof ServerLevelData weather)) return;
        boolean thunder = level.isThundering();
        // Unknown after a restart, which is no reason to warn again.
        boolean wasThunder = !Boolean.FALSE.equals(THUNDER.put(level, thunder));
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
