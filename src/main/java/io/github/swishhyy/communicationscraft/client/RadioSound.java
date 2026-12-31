package io.github.swishhyy.communicationscraft.client;

import java.util.concurrent.CompletableFuture;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import net.minecraft.Util;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;

/** A receiver's sound. It uses the jukebox volume slider and gets its audio from our own stream, not a resource pack. */
final class RadioSound extends AbstractTickableSoundInstance {
    private final Supplier<AudioStream> opener;
    private final DoubleSupplier receiverVolume;

    RadioSound(BlockPos pos, Supplier<AudioStream> opener, DoubleSupplier receiverVolume) {
        super(SoundEvent.createVariableRangeEvent(CommunicationsCraft.id("radio")), SoundSource.RECORDS,
                SoundInstance.createUnseededRandom());
        this.opener = opener;
        this.receiverVolume = receiverVolume;
        x = pos.getX() + 0.5;
        y = pos.getY() + 0.5;
        z = pos.getZ() + 0.5;
        volume = (float) receiverVolume.getAsDouble();
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        sound = new Sound(location, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false,
                RadioReceiverBlockEntity.HEARING_RANGE);
        return new WeighedSoundEvents(location, null);
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
        return CompletableFuture.supplyAsync(opener, Util.ioPool());
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public void tick() {
        volume = (float) receiverVolume.getAsDouble();
    }

    void end() {
        stop();
    }
}
