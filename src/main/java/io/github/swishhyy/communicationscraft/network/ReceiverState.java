package io.github.swishhyy.communicationscraft.network;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.radio.Playlist;
import io.github.swishhyy.communicationscraft.radio.Track;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Sent about once a second to players near a receiver that is on.
 *
 * @param station empty when nothing is received
 * @param am the station is on the AM band, which is always noisy
 * @param live a microphone is on air, so there is no music
 * @param slot current track, position and next track
 */
public record ReceiverState(BlockPos pos, String station, float signal, boolean am, boolean live, Optional<Playlist.Slot> slot)
        implements CustomPacketPayload {
    /** Stands for the radio of the vehicle the player rides, which has no block. */
    public static final BlockPos VEHICLE = new BlockPos(0, -2048, 0);
    public static final Type<ReceiverState> TYPE = new Type<>(CommunicationsCraft.id("receiver_state"));
    public static final StreamCodec<FriendlyByteBuf, ReceiverState> CODEC =
            StreamCodec.ofMember(ReceiverState::write, ReceiverState::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(station, 64);
        buf.writeFloat(signal);
        buf.writeBoolean(am);
        buf.writeBoolean(live);
        buf.writeBoolean(slot.isPresent());
        slot.ifPresent(s -> {
            Track.STREAM_CODEC.encode(buf, s.track());
            buf.writeVarLong(s.positionMs());
            Track.STREAM_CODEC.encode(buf, s.next());
        });
    }

    private static ReceiverState read(FriendlyByteBuf buf) {
        return new ReceiverState(buf.readBlockPos(), buf.readUtf(64), buf.readFloat(), buf.readBoolean(), buf.readBoolean(),
                buf.readBoolean()
                        ? Optional.of(new Playlist.Slot(Track.STREAM_CODEC.decode(buf), buf.readVarLong(), Track.STREAM_CODEC.decode(buf)))
                        : Optional.empty());
    }

    @Override
    public Type<ReceiverState> type() {
        return TYPE;
    }
}
