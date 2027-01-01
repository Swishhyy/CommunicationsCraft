package io.github.swishhyy.communicationscraft.radio;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.ModContent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.capabilities.Capabilities;

/** Pets, vehicles and chests with a tracker on them. Their owner sees them on a GPS, also where they were last seen. */
public final class Trackers extends SavedData {
    private static final Factory<Trackers> FACTORY = new Factory<>(Trackers::new, Trackers::load);
    private static final int MAX_PER_PLAYER = 32;
    private static final int MAX_NAME = 32;

    public record Tracked(UUID owner, String name, ResourceKey<Level> dimension, BlockPos pos, boolean block) {
        static final Codec<Tracked> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Tracked::owner), Codec.STRING.fieldOf("name").forGetter(Tracked::name),
                Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(Tracked::dimension), BlockPos.CODEC.fieldOf("pos").forGetter(Tracked::pos),
                Codec.BOOL.fieldOf("block").forGetter(Tracked::block)).apply(i, Tracked::new));
    }

    private static final Codec<Map<UUID, Tracked>> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Tracked.CODEC);

    /** By entity id, or an id made from the position of a block. */
    private final Map<UUID, Tracked> tracked = new HashMap<>();

    public static Trackers get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "communicationscraft_trackers");
    }

    public void use(ServerPlayer player, Entity target, ItemStack stack) {
        toggle(player, target.getUUID(), new Tracked(player.getUUID(), name(target.getDisplayName()),
                target.level().dimension(), target.blockPosition(), false), stack);
    }

    /** @return false if the block holds nothing worth tracking */
    public boolean use(ServerPlayer player, BlockPos pos, ItemStack stack) {
        ServerLevel level = player.serverLevel();
        if (level.getBlockEntity(pos) == null || level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) == null) return false;
        toggle(player, id(level, pos), new Tracked(player.getUUID(), name(level.getBlockState(pos).getBlock().getName()),
                level.dimension(), pos.immutable(), true), stack);
        return true;
    }

    private static String name(Component name) {
        String text = name.getString();
        return text.length() > MAX_NAME ? text.substring(0, MAX_NAME) : text;
    }

    private static UUID id(Level level, BlockPos pos) {
        return UUID.nameUUIDFromBytes((level.dimension().location() + "/" + pos.asLong()).getBytes(StandardCharsets.UTF_8));
    }

    private void toggle(ServerPlayer player, UUID id, Tracked target, ItemStack stack) {
        Tracked known = tracked.get(id);
        String result;
        if (known != null && !known.owner.equals(player.getUUID())) {
            result = "taken";
        } else if (known != null) {
            tracked.remove(id);
            player.getInventory().placeItemBackInInventory(ModContent.TRACKER.toStack());
            result = "removed";
        } else if (of(player.getUUID()).count() >= MAX_PER_PLAYER) {
            result = "full";
        } else {
            tracked.put(id, target);
            stack.consume(1, player);
            result = "added";
        }
        setDirty();
        player.displayClientMessage(Component.translatable("communicationscraft.tracker." + result, target.name), true);
    }

    public Stream<Tracked> of(UUID owner) {
        return tracked.values().stream().filter(t -> t.owner.equals(owner));
    }

    /** Follows what is loaded. Everything else stays where it was last seen. */
    public void tick(MinecraftServer server) {
        for (Map.Entry<UUID, Tracked> entry : List.copyOf(tracked.entrySet())) {
            Tracked t = entry.getValue();
            if (t.block) {
                ServerLevel level = server.getLevel(t.dimension);
                if (level != null && level.isLoaded(t.pos) && level.getBlockEntity(t.pos) == null) {
                    Block.popResource(level, t.pos, ModContent.TRACKER.toStack());
                    lost(server, entry.getKey());
                }
                continue;
            }
            for (ServerLevel level : server.getAllLevels()) {
                Entity entity = level.getEntity(entry.getKey());
                if (entity == null) continue;
                Tracked now = new Tracked(t.owner, name(entity.getDisplayName()), level.dimension(), entity.blockPosition(), false);
                if (!now.equals(tracked.put(entry.getKey(), now))) setDirty();
            }
        }
    }

    void destroyed(ServerLevel level, Entity entity) {
        if (!tracked.containsKey(entity.getUUID())) return;
        Containers.dropItemStack(level, entity.getX(), entity.getY(), entity.getZ(), ModContent.TRACKER.toStack());
        lost(level.getServer(), entity.getUUID());
    }

    private void lost(MinecraftServer server, UUID id) {
        Tracked t = tracked.remove(id);
        setDirty();
        ServerPlayer owner = server.getPlayerList().getPlayer(t.owner);
        if (owner == null) return;
        owner.sendSystemMessage(Component.translatable("communicationscraft.tracker.lost", t.name, t.pos.getX(), t.pos.getY(), t.pos.getZ())
                .withStyle(ChatFormatting.GOLD));
    }

    private static Trackers load(CompoundTag tag, HolderLookup.Provider registries) {
        Trackers trackers = new Trackers();
        CODEC.parse(NbtOps.INSTANCE, tag.get("tracked"))
                .resultOrPartial(error -> CommunicationsCraft.LOGGER.error("Damaged tracker list: {}", error))
                .ifPresent(trackers.tracked::putAll);
        return trackers;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("tracked", CODEC.encodeStart(NbtOps.INSTANCE, tracked).getOrThrow());
        return tag;
    }
}
