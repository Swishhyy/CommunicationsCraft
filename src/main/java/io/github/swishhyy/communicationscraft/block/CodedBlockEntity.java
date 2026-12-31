package io.github.swishhyy.communicationscraft.block;

import io.github.swishhyy.communicationscraft.client.ClientHooks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A machine that works with everything that has the same code. */
public abstract class CodedBlockEntity extends DeviceBlockEntity {
    public static final int MAX_CODE = 16;
    public static final int MAX_MESSAGE = 64;

    private String code = "";
    private String message = "";

    CodedBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    void use(Player player) {
        if (level.isClientSide) ClientHooks.openCodeScreen(worldPosition);
    }

    public final void configure(String code, String message) {
        this.code = code.strip();
        this.message = message.strip();
        sync();
    }

    public final String code() {
        return code;
    }

    public final String message() {
        return message;
    }

    /** Whether the machine also has a message to edit. */
    public boolean hasMessage() {
        return false;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("code", code);
        tag.putString("message", message);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        code = tag.getString("code");
        message = tag.getString("message");
    }
}
