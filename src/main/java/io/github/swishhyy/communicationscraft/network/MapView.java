package io.github.swishhyy.communicationscraft.network;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/**
 * A picture for a map screen.
 *
 * @param screen the radar screen, or empty for the player's own GPS or radar
 * @param scale blocks per pixel
 * @param colors packed map colors, SIZE by SIZE, or empty for a screen with text only
 */
public record MapView(Optional<BlockPos> screen, int centerX, int centerZ, int scale, byte[] colors,
                      List<Blip> blips, List<Component> lines) implements CustomPacketPayload {
    public static final Type<MapView> TYPE = new Type<>(CommunicationsCraft.id("map_view"));
    public static final int SIZE = 128;
    public static final StreamCodec<RegistryFriendlyByteBuf, MapView> CODEC = StreamCodec.ofMember(MapView::write, MapView::read);

    public enum Kind { SELF, PLAYER, MONSTER, ANIMAL, TOWER, TRACKED }

    /** @param radius coverage ring, 0 for none */
    public record Blip(Kind kind, int x, int z, int radius, String label) {
        public static final StreamCodec<FriendlyByteBuf, Blip> CODEC = StreamCodec.composite(
                NeoForgeStreamCodecs.enumCodec(Kind.class), Blip::kind, ByteBufCodecs.VAR_INT, Blip::x,
                ByteBufCodecs.VAR_INT, Blip::z, ByteBufCodecs.VAR_INT, Blip::radius,
                ByteBufCodecs.stringUtf8(64), Blip::label, Blip::new);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeOptional(screen, BlockPos.STREAM_CODEC);
        buf.writeVarInt(centerX).writeVarInt(centerZ).writeVarInt(scale);
        buf.writeByteArray(colors);
        buf.writeCollection(blips, Blip.CODEC);
        buf.writeVarInt(lines.size());
        lines.forEach(line -> ComponentSerialization.STREAM_CODEC.encode(buf, line));
    }

    private static MapView read(RegistryFriendlyByteBuf buf) {
        return new MapView(buf.readOptional(BlockPos.STREAM_CODEC), buf.readVarInt(), buf.readVarInt(),
                Math.max(1, buf.readVarInt()), readColors(buf), buf.readList(Blip.CODEC), readLines(buf));
    }

    private static byte[] readColors(RegistryFriendlyByteBuf buf) {
        byte[] colors = buf.readByteArray(SIZE * SIZE);
        if (colors.length != 0 && colors.length != SIZE * SIZE) throw new IllegalArgumentException("Bad map size " + colors.length);
        return colors;
    }

    private static List<Component> readLines(RegistryFriendlyByteBuf buf) {
        int count = Math.min(buf.readVarInt(), 32);
        List<Component> lines = new ArrayList<>();
        for (int i = 0; i < count; i++) lines.add(ComponentSerialization.STREAM_CODEC.decode(buf));
        return lines;
    }

    @Override
    public Type<MapView> type() {
        return TYPE;
    }
}
