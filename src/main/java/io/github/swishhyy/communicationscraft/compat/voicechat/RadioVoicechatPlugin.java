package io.github.swishhyy.communicationscraft.compat.voicechat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.radio.VoiceRecording;
import io.github.swishhyy.communicationscraft.radio.VoiceRoutes;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;

/** Loaded by Simple Voice Chat, so nothing else in the mod may refer to this class. */
@ForgeVoicechatPlugin
public final class RadioVoicechatPlugin implements VoicechatPlugin {
    private record ChannelKey(UUID talker, VoiceRoutes.Speaker speaker) {}

    private static final int MAX_CHANNELS = 1024;
    private static final int MAX_DECODERS = 64;
    private final Map<UUID, OpusDecoder> decoders = new ConcurrentHashMap<>();
    private final Map<ChannelKey, LocationalAudioChannel> channels = new ConcurrentHashMap<>();

    @Override
    public String getPluginId() {
        return CommunicationsCraft.ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
        registration.registerEvent(VoicechatServerStoppedEvent.class, event -> {
            channels.clear();
            closeDecoders();
        });
        CommunicationsCraft.LOGGER.info("Simple Voice Chat found, walkie-talkies and microphones are enabled");
    }

    /** Runs on the voice chat thread. */
    void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        if (sender == null || event.isCancelled()) return;
        UUID talker = sender.getPlayer().getUuid();
        VoiceRoutes.Route route = VoiceRoutes.get(talker);
        if (route == null) return;
        VoicechatServerApi api = event.getVoicechat();

        if (!route.walkies().isEmpty()) {
            // Its own channel id, or a listener standing next to the talker would get two streams mixed into one.
            StaticSoundPacket packet =
                    event.getPacket().staticSoundPacketBuilder().channelId(id("walkie", talker, "")).build();
            for (UUID listener : route.walkies()) {
                VoicechatConnection connection = api.getConnectionOf(listener);
                if (connection != null) api.sendStaticSoundPacketTo(connection, packet);
            }
        }

        if (!route.recordings().isEmpty()) record(api, talker, event.getPacket().getOpusEncodedData(), route.recordings());

        if (channels.size() > MAX_CHANNELS) channels.clear();
        for (VoiceRoutes.Speaker speaker : route.receivers()) {
            LocationalAudioChannel channel =
                    channels.computeIfAbsent(new ChannelKey(talker, speaker), key -> open(api, key));
            if (channel != null) channel.send(event.getPacket());
        }
    }

    private void record(VoicechatServerApi api, UUID talker, byte[] opus, List<VoiceRecording> recordings) {
        if (decoders.size() > MAX_DECODERS) closeDecoders();
        OpusDecoder decoder = decoders.computeIfAbsent(talker, id -> api.createDecoder());
        if (opus.length == 0) {
            // The end of a sentence. The next one must not be decoded as if it went on.
            decoder.resetState();
            return;
        }
        short[] voice = decoder.decode(opus);
        for (VoiceRecording recording : recordings) recording.add(talker, voice);
    }

    private void closeDecoders() {
        decoders.values().forEach(OpusDecoder::close);
        decoders.clear();
    }

    private static LocationalAudioChannel open(VoicechatServerApi api, ChannelKey key) {
        VoiceRoutes.Speaker speaker = key.speaker;
        LocationalAudioChannel channel = api.createLocationalAudioChannel(
                id("receiver", key.talker, speaker.level().dimension().location() + "/" + speaker.pos().asLong()),
                api.fromServerLevel(speaker.level()),
                api.createPosition(speaker.pos().getX() + 0.5, speaker.pos().getY() + 0.5, speaker.pos().getZ() + 0.5));
        if (channel == null) return null;
        // Voice chat has no volume per channel, so a quieter receiver carries less far.
        channel.setDistance(Math.max(1, speaker.range()));
        // A DJ next to a receiver would otherwise hear their own voice.
        channel.setFilter(player -> !player.getUuid().equals(key.talker));
        return channel;
    }

    private static UUID id(String kind, UUID talker, String extra) {
        return UUID.nameUUIDFromBytes((kind + talker + extra).getBytes(StandardCharsets.UTF_8));
    }
}
