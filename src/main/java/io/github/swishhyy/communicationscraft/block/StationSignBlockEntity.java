package io.github.swishhyy.communicationscraft.block;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** Shows the name of the tower it is wired to. LIT while that tower is on the air. */
public final class StationSignBlockEntity extends DeviceBlockEntity {
    private String text = "";

    public StationSignBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.STATION_SIGN_ENTITY.get(), pos, state);
    }

    @Override
    void serverTick() {
        if (!every(20)) return;
        Optional<TowerBaseBlockEntity> base = CableNetwork.findBase(level, worldPosition);
        setLit(base.filter(TowerBaseBlockEntity::onAir).isPresent());
        String name = base.map(TowerBaseBlockEntity::displayName).orElse("");
        if (name.equals(text)) return;
        text = name;
        sync();
    }

    public String text() {
        return text;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("text", text);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        text = tag.getString("text");
    }
}
