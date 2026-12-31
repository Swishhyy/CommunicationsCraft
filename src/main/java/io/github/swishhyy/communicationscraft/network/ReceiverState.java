package io.github.swishhyy.communicationscraft.network;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.radio.AudioFormatType;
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
 * @param live a microphone is on air, so there is no music
 * @param slot current track, position and next track
 */
public record ReceiverState(BlockPos pos, String station, float signal, boolean live, Optional<Playlist.Slot> slot)
        implements CustomPacketPayload {
    public static final Type<ReceiverState> TYPE = new Type<>(CommunicationsCraft.id("receiver_state"));
    public static final StreamCodec<FriendlyByteBuf, ReceiverState> CODEC =
            StreamCodec.ofMember(ReceiverState::write, ReceiverState::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeUtf(station, 64);
        buf.writeFloat(signal);
        buf.writeBoolean(live);
        buf.writeBoolean(slot.isPresent());
        slot.ifPresent(s -> {
            writeTrack(buf, s.track());
            buf.writeVarLong(s.positionMs());
            writeTrack(buf, s.next());
        });
    }

    private static ReceiverState read(FriendlyByteBuf buf) {
        return new ReceiverState(buf.readBlockPos(), buf.readUtf(64), buf.readFloat(), buf.readBoolean(),
                buf.readBoolean()
                        ? Optional.of(new Playlist.Slot(readTrack(buf), buf.readVarLong(), readTrack(buf)))
                        : Optional.empty());
    }

    private static void writeTrack(FriendlyByteBuf buf, Track track) {
        buf.writeUtf(track.hash(), 64);
        buf.writeUtf(track.title(), Track.MAX_TITLE);
        buf.writeEnum(track.format());
        buf.writeVarLong(track.size());
        buf.writeVarLong(track.durationMs());
    }

    private static Track readTrack(FriendlyByteBuf buf) {
        return new Track(buf.readUtf(64), buf.readUtf(Track.MAX_TITLE), buf.readEnum(AudioFormatType.class),
                buf.readVarLong(), buf.readVarLong());
    }

    @Override
    public Type<ReceiverState> type() {
        return TYPE;
    }
}
