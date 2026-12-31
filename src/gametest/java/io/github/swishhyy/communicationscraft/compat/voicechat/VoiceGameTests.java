package io.github.swishhyy.communicationscraft.compat.voicechat;

import java.util.List;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.MicrophoneBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.radio.VoiceRoutes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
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
        base.configure("Voice", 896);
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
