package io.github.swishhyy.communicationscraft;

import com.mojang.serialization.Codec;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import io.github.swishhyy.communicationscraft.block.*;
import io.github.swishhyy.communicationscraft.item.WalkieTalkieItem;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModContent {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CommunicationsCraft.ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CommunicationsCraft.ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CommunicationsCraft.ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, CommunicationsCraft.ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CommunicationsCraft.ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, CommunicationsCraft.ID);

    public static final DeferredBlock<TowerBaseBlock> TOWER_BASE = block("tower_base", TowerBaseBlock::new, metal().noOcclusion());
    public static final DeferredBlock<TowerPartBlock> MAST =
            block("mast", p -> new TowerPartBlock(p, TowerPartBlock.MAST_SHAPE), metal().noOcclusion());
    public static final DeferredBlock<TowerPartBlock> FM_ANTENNA =
            block("fm_antenna", p -> new TowerPartBlock(p, TowerPartBlock.ANTENNA_SHAPE), metal().noOcclusion());
    public static final DeferredBlock<CableBlock> CABLE =
            block("cable", CableBlock::new, BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.WOOL).noOcclusion());
    public static final DeferredBlock<CoalGeneratorBlock> COAL_GENERATOR = block("coal_generator", CoalGeneratorBlock::new,
            metal().noOcclusion().lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 13 : 0));
    public static final DeferredBlock<RadioReceiverBlock> RADIO_RECEIVER =
            block("radio_receiver", RadioReceiverBlock::new, BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion());
    public static final DeferredBlock<MicrophoneBlock> MICROPHONE = block("microphone", MicrophoneBlock::new,
            metal().noOcclusion().lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 5 : 0));
    public static final Map<DyeColor, DeferredBlock<Block>> FRAMING = new EnumMap<>(DyeColor.class);

    static {
        for (DyeColor color : DyeColor.values()) {
            FRAMING.put(color, block(color.getName() + "_metal_framing", Block::new, metal().mapColor(color).noOcclusion()));
        }
    }

    public static final DeferredItem<WalkieTalkieItem> WALKIE_TALKIE =
            ITEMS.registerItem("walkie_talkie", WalkieTalkieItem::new, new Item.Properties().stacksTo(1));

    public static final Supplier<BlockEntityType<TowerBaseBlockEntity>> TOWER_BASE_ENTITY =
            blockEntity("tower_base", TowerBaseBlockEntity::new, TOWER_BASE);
    public static final Supplier<BlockEntityType<CoalGeneratorBlockEntity>> COAL_GENERATOR_ENTITY =
            blockEntity("coal_generator", CoalGeneratorBlockEntity::new, COAL_GENERATOR);
    public static final Supplier<BlockEntityType<RadioReceiverBlockEntity>> RADIO_RECEIVER_ENTITY =
            blockEntity("radio_receiver", RadioReceiverBlockEntity::new, RADIO_RECEIVER);
    public static final Supplier<BlockEntityType<MicrophoneBlockEntity>> MICROPHONE_ENTITY =
            blockEntity("microphone", MicrophoneBlockEntity::new, MICROPHONE);

    public static final DeferredHolder<MenuType<?>, MenuType<CoalGeneratorMenu>> COAL_GENERATOR_MENU =
            MENUS.register("coal_generator", () -> new MenuType<>(CoalGeneratorMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final Supplier<DataComponentType<Integer>> CHANNEL = COMPONENTS.registerComponentType("channel",
            b -> b.persistent(Codec.intRange(1, WalkieTalkieItem.CHANNELS)).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final Supplier<DataComponentType<Boolean>> TRANSMITTING = COMPONENTS.registerComponentType("transmitting",
            b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.communicationscraft"))
                .icon(() -> FM_ANTENNA.asItem().getDefaultInstance())
                .displayItems((params, output) -> ITEMS.getEntries().forEach(item -> output.accept(item.get())))
                .build());
    }

    private ModContent() {}

    static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        TABS.register(modBus);
        COMPONENTS.register(modBus);
        modBus.addListener(ModContent::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, TOWER_BASE_ENTITY.get(), (be, side) -> be.energy());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, COAL_GENERATOR_ENTITY.get(), (be, side) -> be.energy());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, COAL_GENERATOR_ENTITY.get(), (be, side) -> be.fuel());
        event.registerBlock(Capabilities.EnergyStorage.BLOCK,
                (level, pos, state, be, side) -> new CableNetwork.Input(level, pos, side), CABLE.get());
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F)
                .sound(SoundType.METAL).requiresCorrectToolForDrops();
    }

    private static <T extends Block> DeferredBlock<T> block(
            String name, Function<BlockBehaviour.Properties, T> factory, BlockBehaviour.Properties properties) {
        DeferredBlock<T> block = BLOCKS.registerBlock(name, factory, properties);
        ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    @SafeVarargs
    private static <T extends BlockEntity> Supplier<BlockEntityType<T>> blockEntity(
            String name, BlockEntityType.BlockEntitySupplier<T> factory, DeferredBlock<? extends Block>... blocks) {
        return BLOCK_ENTITIES.register(name, () -> BlockEntityType.Builder
                .of(factory, Arrays.stream(blocks).map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    }
}
