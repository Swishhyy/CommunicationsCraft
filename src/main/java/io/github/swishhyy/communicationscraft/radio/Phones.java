package io.github.swishhyy.communicationscraft.radio;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.item.Carried;
import io.github.swishhyy.communicationscraft.network.PhoneAction;
import io.github.swishhyy.communicationscraft.network.PhoneState;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

/** Phone numbers, calls and voicemail. */
public final class Phones extends SavedData {
    private static final Factory<Phones> FACTORY = new Factory<>(Phones::new, Phones::load);
    private static final int MAX_MESSAGES = 10;
    private static final long RING_MS = 20_000;
    private static final int RING_SOUND_TICKS = 40;

    /** Loaded by nothing but the current server. Ends with it. */
    private static final List<Call> CALLS = new ArrayList<>();

    public enum State { IDLE, CALLING, RINGING, TALKING, VOICEMAIL }

    public record Message(String from, Track track) {
        static final Codec<Message> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("from").forGetter(Message::from),
                Track.CODEC.fieldOf("track").forGetter(Message::track)).apply(i, Message::new));
    }

    private static final class Call {
        final UUID caller;
        final String callerNumber;
        final String number;
        final long startedAt = RadioServer.clock().now();
        /** The player whose phone rings or who answered it. */
        UUID callee;
        boolean answered;
        VoiceRecording voicemail;
        long voicemailAt;

        Call(UUID caller, String callerNumber, String number) {
            this.caller = caller;
            this.callerNumber = callerNumber;
            this.number = number;
        }

        boolean involves(UUID player) {
            return player.equals(caller) || player.equals(callee);
        }
    }

    private final Map<String, List<Message>> numbers = new HashMap<>();

    public static Phones get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "communicationscraft_phones");
    }

    /** The number of a phone. A new phone gets one the first time it is used. */
    public String numberOf(ItemStack phone, RandomSource random) {
        String number = phone.get(ModContent.NUMBER.get());
        if (number != null) {
            // Phones copied in creative mode or from another world are still known here.
            if (numbers.putIfAbsent(number, List.of()) == null) setDirty();
            return number;
        }
        // Five digits until most of them are taken, then more.
        int digits = 100_000;
        while (numbers.size() > digits / 2) digits *= 10;
        do {
            number = String.valueOf(digits / 10 + random.nextInt(digits - digits / 10));
        } while (numbers.containsKey(number));
        phone.set(ModContent.NUMBER.get(), number);
        numbers.put(number, List.of());
        setDirty();
        return number;
    }

    private static Optional<String> number(ServerPlayer player) {
        return Carried.stacks(player, ModContent.PHONE).findFirst()
                .map(phone -> get(player.server).numberOf(phone, player.getRandom()));
    }

    private static Optional<ServerPlayer> holder(MinecraftServer server, String number) {
        return server.getPlayerList().getPlayers().stream().filter(p -> Carried.stacks(p, ModContent.PHONE)
                .anyMatch(phone -> number.equals(phone.get(ModContent.NUMBER.get())))).findFirst();
    }

    private static boolean isCovered(ServerPlayer player) {
        return TowerNetwork.get(player.serverLevel()).covering(TowerModule.PHONE, player.blockPosition()).isPresent();
    }

    private static Optional<Call> call(UUID player) {
        return CALLS.stream().filter(call -> call.involves(player)).findFirst();
    }

    public static State state(UUID player) {
        return call(player).map(call -> call.voicemail != null ? State.VOICEMAIL : call.answered ? State.TALKING
                : player.equals(call.caller) ? State.CALLING : State.RINGING).orElse(State.IDLE);
    }

    public static void act(ServerPlayer player, PhoneAction action) {
        Optional<String> own = number(player);
        if (own.isEmpty()) return;
        switch (action.action()) {
            case OPEN -> {}
            case CALL -> dial(player, own.get(), action.argument());
            case ANSWER -> call(player.getUUID()).filter(call -> player.getUUID().equals(call.callee)).ifPresent(call -> {
                call.answered = true;
                tell(player.server, call.caller);
            });
            case HANG_UP -> call(player.getUUID()).ifPresent(call -> end(player.server, call));
            case DELETE -> get(player.server).delete(player.server, own.get(), action.argument());
        }
        tell(player.server, player.getUUID());
    }

    private static void dial(ServerPlayer player, String own, String number) {
        Phones phones = get(player.server);
        String problem = !RadioServer.hasVoice() ? "communicationscraft.needs_voicechat"
                : !isCovered(player) ? "communicationscraft.phone.no_signal"
                : number.equals(own) || !phones.numbers.containsKey(number) ? "communicationscraft.phone.unknown" : null;
        if (problem != null) {
            player.displayClientMessage(Component.translatable(problem), true);
            return;
        }
        if (call(player.getUUID()).isPresent()) return;
        Call call = new Call(player.getUUID(), own, number);
        CALLS.add(call);
        Optional<ServerPlayer> callee = holder(player.server, number)
                .filter(p -> p != player && isCovered(p) && call(p.getUUID()).isEmpty());
        if (callee.isEmpty()) {
            startVoicemail(player.server, call);
            return;
        }
        call.callee = callee.get().getUUID();
        tell(player.server, call.callee);
    }

    private static void startVoicemail(MinecraftServer server, Call call) {
        UUID callee = call.callee;
        call.callee = null;
        call.voicemail = new VoiceRecording(Config.RECORDING_SECONDS.get());
        call.voicemailAt = RadioServer.clock().now();
        if (callee != null) tell(server, callee);
        tell(server, call.caller);
        ServerPlayer caller = server.getPlayerList().getPlayer(call.caller);
        if (caller != null) caller.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1, 1);
    }

    private static void end(MinecraftServer server, Call call) {
        if (!CALLS.remove(call)) return;
        if (call.voicemail != null) get(server).store(server, call);
        tell(server, call.caller);
        if (call.callee != null) tell(server, call.callee);
    }

    private void store(MinecraftServer server, Call call) {
        List<Message> inbox = new ArrayList<>(numbers.getOrDefault(call.number, List.of()));
        if (inbox.size() >= MAX_MESSAGES) return;
        call.voicemail.wav().flatMap(wav -> TrackStore.get(server).addRecording(wav,
                Component.translatable("communicationscraft.phone.voicemail_from", call.callerNumber).getString(),
                call.caller, call.callerNumber)).ifPresent(track -> {
            inbox.add(new Message(call.callerNumber, track));
            numbers.put(call.number, List.copyOf(inbox));
            setDirty();
            holder(server, call.number).ifPresent(player -> {
                player.displayClientMessage(Component.translatable("communicationscraft.phone.new_voicemail", call.callerNumber), true);
                tell(server, player.getUUID());
            });
        });
    }

    private void delete(MinecraftServer server, String number, String hash) {
        List<Message> inbox = new ArrayList<>(numbers.getOrDefault(number, List.of()));
        if (!inbox.removeIf(message -> message.track.hash().equals(hash))) return;
        numbers.put(number, List.copyOf(inbox));
        setDirty();
        TrackStore.get(server).delete(hash);
    }

    static void tick(MinecraftServer server) {
        for (Call call : List.copyOf(CALLS)) {
            ServerPlayer caller = server.getPlayerList().getPlayer(call.caller);
            ServerPlayer callee = call.callee == null ? null : server.getPlayerList().getPlayer(call.callee);
            long elapsed = RadioServer.clock().now() - call.startedAt;
            if (caller == null || !holds(caller, call.callerNumber) || !isCovered(caller)) {
                end(server, call);
            } else if (call.voicemail != null) {
                if (RadioServer.clock().now() - call.voicemailAt >= call.voicemail.maxMs()) end(server, call);
            } else if (callee == null || !holds(callee, call.number) || !isCovered(callee)) {
                if (call.answered) end(server, call);
                else startVoicemail(server, call);
            } else if (!call.answered && elapsed >= RING_MS) {
                startVoicemail(server, call);
            } else if (!call.answered && server.getTickCount() % RING_SOUND_TICKS == 0) {
                callee.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1, 1.4F);
                caller.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.4F, 0.7F);
                callee.displayClientMessage(Component.translatable("communicationscraft.phone.incoming", call.callerNumber), true);
            }
        }
    }

    private static boolean holds(ServerPlayer player, String number) {
        return Carried.stacks(player, ModContent.PHONE).anyMatch(phone -> number.equals(phone.get(ModContent.NUMBER.get())));
    }

    static void addRoutes(BiConsumer<UUID, UUID> talk, BiConsumer<UUID, VoiceRecording> record) {
        for (Call call : CALLS) {
            if (call.voicemail != null) record.accept(call.caller, call.voicemail);
            if (!call.answered) continue;
            talk.accept(call.caller, call.callee);
            talk.accept(call.callee, call.caller);
        }
    }

    static void clear() {
        CALLS.clear();
    }

    /** Sends a player what their phone shows. */
    private static void tell(MinecraftServer server, UUID id) {
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player == null || !player.connection.hasChannel(PhoneState.TYPE)) return;
        String own = number(player).orElse("");
        String other = call(id).map(call -> id.equals(call.caller) ? call.number : call.callerNumber).orElse("");
        PacketDistributor.sendToPlayer(player, new PhoneState(own, state(id), other, isCovered(player), get(server).inbox(own)));
    }

    public List<Message> inbox(String number) {
        return numbers.getOrDefault(number, List.of());
    }

    private static final Codec<Map<String, List<Message>>> CODEC = Codec.unboundedMap(Codec.STRING, Message.CODEC.listOf());

    private static Phones load(CompoundTag tag, HolderLookup.Provider registries) {
        Phones phones = new Phones();
        CODEC.parse(NbtOps.INSTANCE, tag.get("numbers"))
                .resultOrPartial(error -> CommunicationsCraft.LOGGER.error("Damaged phone book: {}", error))
                .ifPresent(phones.numbers::putAll);
        return phones;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("numbers", CODEC.encodeStart(NbtOps.INSTANCE, numbers).getOrThrow());
        return tag;
    }
}
