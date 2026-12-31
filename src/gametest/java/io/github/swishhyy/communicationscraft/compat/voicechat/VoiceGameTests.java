package io.github.swishhyy.communicationscraft.compat.voicechat;

import java.util.List;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.RadioGameTests;
import io.github.swishhyy.communicationscraft.block.MicrophoneBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.item.Carried;
import io.github.swishhyy.communicationscraft.network.PhoneAction;
import io.github.swishhyy.communicationscraft.radio.Phones;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import io.github.swishhyy.communicationscraft.radio.VoiceRoutes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Passes without doing anything when Simple Voice Chat is not installed. */
@GameTestHolder(CommunicationsCraft.ID)
@PrefixGameTestTemplate(false)
public final class VoiceGameTests {
    private VoiceGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void voiceReachesWalkiesAndReceivers(GameTestHelper helper) {
        if (!RadioServer.hasVoice()) {
            helper.succeed();
            return;
        }
        BlockPos basePos = new BlockPos(4, 2, 4);
        helper.setBlock(basePos, ModContent.TOWER_BASE.get());
        helper.setBlock(basePos.above(), ModContent.MAST.get());
        helper.setBlock(basePos.above(2), ModContent.FM_ANTENNA.get());
        TowerBaseBlockEntity base = helper.getBlockEntity(basePos);
        base.configure("Voice", 896, 0);
        base.energy().receiveEnergy(Integer.MAX_VALUE, false);
        helper.setBlock(basePos.west(), ModContent.MICROPHONE.get());
        helper.setBlock(basePos.east(3), ModContent.RADIO_RECEIVER.get());
        RadioReceiverBlockEntity receiver = helper.getBlockEntity(basePos.east(3));
        receiver.configure(896, 50, true);

        ServerPlayer talker = player(helper, basePos.west(2), true);
        ServerPlayer friend = player(helper, basePos.east(2), false);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(base.onAir(), "tower on air");
                    helper.assertTrue(receiver.reception().isPresent(), "receiver tuned in");
                    helper.assertTrue(VoiceTestPlugin.isReady(), "voice chat server started");
                })
                .thenExecute(() -> helper.useBlock(basePos.west(), talker))
                .thenExecute(() -> {
                    MicrophoneBlockEntity mic = helper.getBlockEntity(basePos.west());
                    helper.assertTrue(mic.station().isPresent(), "using the microphone puts it live");
                    VoiceRoutes.refresh(helper.getLevel().getServer());
                    VoiceTestPlugin.Result heard = VoiceTestPlugin.talk(talker.getUUID());
                    helper.assertValueEqual(heard.walkieListeners(), List.of(friend.getUUID()), "walkie-talkie listeners");
                    helper.assertValueEqual(heard.channels().size(), 1, "receivers that play the voice");
                    var channel = heard.channels().getFirst();
                    helper.assertTrue(channel.getLocation().getX() == receiver.getBlockPos().getX() + 0.5, "sound comes from the receiver");
                    helper.assertValueEqual(channel.getDistance(), 16F, "half volume carries half as far");
                    helper.getLevel().getServer().getPlayerList().remove(talker);
                    helper.getLevel().getServer().getPlayerList().remove(friend);
                })
                .thenSucceed();
    }

    /** Records a voice on a tape, then calls a phone that is answered and one that is not. */
    @GameTest(template = "empty", timeoutTicks = 1200)
    public static void tapesAndPhonesCarryVoices(GameTestHelper helper) {
        if (!RadioServer.hasVoice()) {
            helper.succeed();
            return;
        }
        MinecraftServer server = helper.getLevel().getServer();
        TowerBaseBlockEntity base = RadioGameTests.tower(helper, 3, 898);
        helper.setBlock(new BlockPos(5, 3, 4), ModContent.MODULES.get(TowerModule.PHONE).get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        BlockPos recorderPos = new BlockPos(1, 2, 1);
        helper.setBlock(recorderPos, ModContent.TAPE_RECORDER.get());
        ServerPlayer alice = RadioGameTests.player(helper, new BlockPos(1, 2, 2));
        ServerPlayer bob = RadioGameTests.player(helper, new BlockPos(8, 14, 8));
        Phones phones = Phones.get(server);
        ItemStack alicePhone = ModContent.PHONE.toStack();
        ItemStack bobPhone = ModContent.PHONE.toStack();
        phones.numberOf(alicePhone, alice.getRandom());
        String bobNumber = phones.numberOf(bobPhone, bob.getRandom());
        alice.getInventory().setItem(20, alicePhone);
        bob.getInventory().setItem(20, bobPhone);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(base.onAir() && VoiceTestPlugin.isReady(), "tower and voice chat are up"))
                .thenExecute(() -> {
                    ItemStack tape = ModContent.TAPE.toStack();
                    alice.setItemInHand(InteractionHand.MAIN_HAND, tape);
                    helper.useBlock(recorderPos, alice);
                    alice.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    helper.useBlock(recorderPos, alice);
                    VoiceRoutes.refresh(server);
                    VoiceTestPlugin.talk(alice.getUUID());
                    helper.useBlock(recorderPos, alice);
                    alice.setShiftKeyDown(true);
                    helper.useBlock(recorderPos, alice);
                    alice.setShiftKeyDown(false);
                    ItemStack recorded = Carried.stacks(alice, ModContent.TAPE).findFirst().orElseThrow();
                    helper.assertTrue(recorded.has(ModContent.TRACK.get()), "the tape holds the voice");

                    Phones.act(alice, new PhoneAction(PhoneAction.Action.CALL, bobNumber));
                    helper.assertValueEqual(Phones.state(alice.getUUID()), Phones.State.CALLING, "caller");
                    helper.assertValueEqual(Phones.state(bob.getUUID()), Phones.State.RINGING, "callee");
                    Phones.act(bob, new PhoneAction(PhoneAction.Action.ANSWER, ""));
                    VoiceRoutes.refresh(server);
                    helper.assertValueEqual(VoiceTestPlugin.talk(alice.getUUID()).walkieListeners(), List.of(bob.getUUID()), "bob hears alice");
                    helper.assertValueEqual(VoiceTestPlugin.talk(bob.getUUID()).walkieListeners(), List.of(alice.getUUID()), "alice hears bob");
                    Phones.act(alice, new PhoneAction(PhoneAction.Action.HANG_UP, ""));
                    helper.assertValueEqual(Phones.state(bob.getUUID()), Phones.State.IDLE, "call ended for both");

                    bob.getInventory().setItem(20, ItemStack.EMPTY);
                    Phones.act(alice, new PhoneAction(PhoneAction.Action.CALL, bobNumber));
                    helper.assertValueEqual(Phones.state(alice.getUUID()), Phones.State.VOICEMAIL, "voicemail without an answer");
                    VoiceRoutes.refresh(server);
                    VoiceTestPlugin.talk(alice.getUUID());
                    Phones.act(alice, new PhoneAction(PhoneAction.Action.HANG_UP, ""));
                    helper.assertValueEqual(phones.inbox(bobNumber).size(), 1, "voicemails");
                    bob.getInventory().setItem(20, bobPhone);
                    Phones.act(bob, new PhoneAction(PhoneAction.Action.DELETE, phones.inbox(bobNumber).getFirst().track().hash()));
                    helper.assertValueEqual(phones.inbox(bobNumber).size(), 0, "voicemails after deleting");
                    RadioGameTests.remove(alice);
                    RadioGameTests.remove(bob);
                })
                .thenSucceed();
    }

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper helper, BlockPos pos, boolean talking) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(helper.absolutePos(pos).getCenter());
        ItemStack walkie = ModContent.WALKIE_TALKIE.toStack();
        // A channel of its own, because other tests use walkie-talkies nearby.
        walkie.set(ModContent.CHANNEL.get(), 13);
        walkie.set(ModContent.TRANSMITTING.get(), talking);
        player.setItemInHand(InteractionHand.OFF_HAND, walkie);
        return player;
    }
}
