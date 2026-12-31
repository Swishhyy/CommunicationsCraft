package io.github.swishhyy.communicationscraft.compat.voicechat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.LocationalAudioChannel;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import de.maxhenkel.voicechat.api.packets.MicrophonePacket;
import de.maxhenkel.voicechat.api.packets.StaticSoundPacket;

/**
 * Feeds a voice packet to the real plugin and the real Simple Voice Chat server.
 * Only the talker's and listeners' network connections are stand-ins.
 */
@ForgeVoicechatPlugin
public final class VoiceTestPlugin implements VoicechatPlugin {
    record Result(List<UUID> walkieListeners, List<LocationalAudioChannel> channels) {}

    private static volatile VoicechatServerApi api;

    @Override
    public String getPluginId() {
        return "communicationscraft_test";
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, event -> api = event.getVoicechat());
    }

    static boolean isReady() {
        return api != null;
    }

    static Result talk(UUID talker) {
        Result result = new Result(new ArrayList<>(), new ArrayList<>());
        StaticSoundPacket walkiePacket = fake(StaticSoundPacket.class, Map.of());
        StaticSoundPacket.Builder<?>[] builder = new StaticSoundPacket.Builder<?>[1];
        builder[0] = fake(StaticSoundPacket.Builder.class, Map.of("channelId", a -> builder[0], "build", a -> walkiePacket));
        OpusEncoder encoder = api.createEncoder();
        short[] tone = new short[960];
        for (int i = 0; i < tone.length; i++) tone[i] = (short) (8000 * Math.sin(i * 0.06));
        byte[] voice = encoder.encode(tone);
        encoder.close();
        MicrophonePacket packet = fake(MicrophonePacket.class, Map.of(
                "getOpusEncodedData", a -> voice, "isWhispering", a -> false,
                "staticSoundPacketBuilder", a -> builder[0]));
        VoicechatServerApi recording = (VoicechatServerApi) Proxy.newProxyInstance(
                VoiceTestPlugin.class.getClassLoader(), new Class<?>[] {VoicechatServerApi.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getConnectionOf")) return connection((UUID) args[0]);
                    if (method.getName().equals("sendStaticSoundPacketTo")) {
                        if (args[1] != walkiePacket) throw new AssertionError("wrong packet");
                        result.walkieListeners.add(((VoicechatConnection) args[0]).getPlayer().getUuid());
                        return null;
                    }
                    try {
                        Object value = method.invoke(api, args);
                        if (value instanceof LocationalAudioChannel channel) result.channels.add(channel);
                        return value;
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        new RadioVoicechatPlugin().onMicrophone(fake(MicrophonePacketEvent.class, Map.of(
                "getSenderConnection", a -> connection(talker), "isCancelled", a -> false,
                "getPacket", a -> packet, "getVoicechat", a -> recording)));
        return result;
    }

    private static VoicechatConnection connection(UUID id) {
        var player = fake(de.maxhenkel.voicechat.api.ServerPlayer.class, Map.of("getUuid", a -> id));
        return fake(VoicechatConnection.class, Map.of("getPlayer", a -> player));
    }

    private static <T> T fake(Class<T> type, Map<String, Function<Object[], Object>> answers) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> {
            Function<Object[], Object> answer = answers.get(method.getName());
            if (answer == null) throw new UnsupportedOperationException(type.getSimpleName() + "." + method.getName());
            return answer.apply(args);
        }));
    }
}
