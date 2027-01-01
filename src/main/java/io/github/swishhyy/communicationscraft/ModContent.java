package io.github.swishhyy.communicationscraft;

import com.mojang.serialization.Codec;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import io.github.swishhyy.communicationscraft.block.*;
import io.github.swishhyy.communicationscraft.client.ClientHooks;
import io.github.swishhyy.communicationscraft.compat.computercraft.ComputerCraftCompat;
import io.github.swishhyy.communicationscraft.item.CodeItem;
import io.github.swishhyy.communicationscraft.item.GadgetItem;
import io.github.swishhyy.communicationscraft.item.ScreenItem;
import io.github.swishhyy.communicationscraft.item.TapeItem;
import io.github.swishhyy.communicationscraft.item.WalkieTalkieItem;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import io.github.swishhyy.communicationscraft.radio.Track;
import io.github.swishhyy.communicationscraft.radio.Trackers;
import io.github.swishhyy.communicationscraft.radio.VehicleRadios;
import io.github.swishhyy.communicationscraft.world.AbandonedTowerFeature;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.tags.TagKey;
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
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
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
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, CommunicationsCraft.ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, CommunicationsCraft.ID);

    public static final DeferredBlock<TowerBaseBlock> TOWER_BASE = block("tower_base", TowerBaseBlock::new, metal().noOcclusion());
    public static final DeferredBlock<TowerPartBlock> MAST =
            block("mast", p -> new TowerPartBlock(p, TowerPartBlock.MAST_SHAPE), metal().noOcclusion());
    public static final DeferredBlock<TowerPartBlock> FM_ANTENNA =
            block("fm_antenna", p -> new TowerPartBlock(p, TowerPartBlock.ANTENNA_SHAPE), metal().noOcclusion());
    public static final DeferredBlock<TowerPartBlock> AM_ANTENNA =
            block("am_antenna", p -> new TowerPartBlock(p, TowerPartBlock.ANTENNA_SHAPE), metal().noOcclusion());
    public static final Map<TowerModule, DeferredBlock<ModuleBlock>> MODULES = new EnumMap<>(TowerModule.class);

    static {
        for (TowerModule module : TowerModule.values()) {
            MODULES.put(module, block(module.id() + "_module", p -> new ModuleBlock(p, module), glowing(15).noOcclusion()));
        }
    }

    public static final DeferredBlock<CableBlock> CABLE =
            block("cable", CableBlock::new, BlockBehaviour.Properties.of().strength(0.5F).sound(SoundType.WOOL).noOcclusion());
    public static final DeferredBlock<CoalGeneratorBlock> COAL_GENERATOR = block("coal_generator", CoalGeneratorBlock::new,
            metal().noOcclusion().lightLevel(s -> s.getValue(BlockStateProperties.LIT) ? 13 : 0));
    public static final DeferredBlock<DeviceBlock> RADIO_RECEIVER = device("radio_receiver", wood(),
            Block.box(1, 0, 4, 15, 10, 12), true, () -> ModContent.RADIO_RECEIVER_ENTITY.get());
    public static final DeferredBlock<DeviceBlock> SPEAKER = device("speaker", wood(),
            Block.box(2, 0, 3, 14, 16, 14), true, () -> ModContent.SPEAKER_ENTITY.get());
    public static final DeferredBlock<DeviceBlock> MICROPHONE = device("microphone", glowing(5),
            Block.box(4, 0, 4, 12, 14, 12), false, () -> ModContent.MICROPHONE_ENTITY.get());
    public static final DeferredBlock<DeviceBlock> TAPE_RECORDER = device("tape_recorder", metal(),
            Block.box(1, 0, 3, 15, 7, 13), false, () -> ModContent.TAPE_RECORDER_ENTITY.get());
    public static final DeferredBlock<DeviceBlock> REMOTE_TRANSMITTER = device("remote_transmitter", glowing(5),
            Block.box(3, 0, 3, 13, 14, 13), false, () -> ModContent.REMOTE_TRANSMITTER_ENTITY.get());
    public static final DeferredBlock<DeviceBlock> REMOTE_RECEIVER = device("remote_receiver", glowing(5),
            Block.box(3, 0, 3, 13, 14, 13), false, () -> ModContent.REMOTE_RECEIVER_ENTITY.get());
    public static final DeferredBlock<DeviceBlock> ALERT_SENSOR = device("alert_sensor", glowing(7),
            Block.box(4, 0, 4, 12, 12, 12), false, () -> ModContent.ALERT_SENSOR_ENTITY.get());
    public static final DeferredBlock<DeviceBlock> JAMMER = device("jammer", glowing(7),
            Block.box(1, 0, 1, 15, 16, 15), false, () -> ModContent.JAMMER_ENTITY.get());
    public static final DeferredBlock<DeviceBlock> RADAR_SCREEN = device("radar_screen", glowing(7),
            Block.box(0, 0, 0, 16, 16, 16), false, () -> ModContent.RADAR_SCREEN_ENTITY.get());
    public static final DeferredBlock<DeviceBlock> SIREN = device("siren", glowing(7),
            Block.box(3, 0, 3, 13, 15, 13), false, () -> ModContent.SIREN_ENTITY.get());
    public static final DeferredBlock<DeviceBlock> STATION_SIGN = device("station_sign", glowing(10),
            Block.box(0, 3, 12, 16, 13, 16), false, () -> ModContent.STATION_SIGN_ENTITY.get());
    public static final DeferredBlock<DecorBlock> CATWALK =
            block("catwalk", p -> new DecorBlock(p, Block.box(0, 14, 0, 16, 16, 16)), metal().noOcclusion());
    public static final DeferredBlock<DecorBlock> WARNING_LIGHT =
            block("warning_light", p -> new DecorBlock(p, Block.box(5, 0, 5, 11, 9, 11)), metal().noOcclusion().noCollission().lightLevel(s -> 9));
    public static final DeferredBlock<GuyWireBlock> GUY_WIRE =
            block("guy_wire", GuyWireBlock::new, metal().noOcclusion().noCollission());
    public static final Map<DyeColor, DeferredBlock<Block>> FRAMING = new EnumMap<>(DyeColor.class);

    static {
        for (DyeColor color : DyeColor.values()) {
            FRAMING.put(color, block(color.getName() + "_metal_framing", Block::new, metal().mapColor(color).noOcclusion()));
        }
    }

    public static final DeferredItem<WalkieTalkieItem> WALKIE_TALKIE =
            ITEMS.registerItem("walkie_talkie", WalkieTalkieItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<TapeItem> TAPE = ITEMS.registerItem("tape", TapeItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<CodeItem> REMOTE = ITEMS.registerItem("remote", CodeItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<CodeItem> PAGER = ITEMS.registerItem("pager", CodeItem::new, new Item.Properties().stacksTo(1));
    /** Keeps walkie-talkies private. */
    public static final DeferredItem<CodeItem> CHANNEL_KEY = ITEMS.registerItem("channel_key", CodeItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<GadgetItem> SIGNAL_FINDER = ITEMS.registerItem("signal_finder",
            p -> new GadgetItem(p, GadgetItem::findSignals), new Item.Properties().stacksTo(1));
    public static final DeferredItem<GadgetItem> TRACKER = ITEMS.registerItem("tracker",
            p -> new GadgetItem(p, (player, pos, stack) -> pos != null && Trackers.get(player.server).use(player, pos, stack)));
    public static final DeferredItem<GadgetItem> VEHICLE_RADIO = ITEMS.registerItem("vehicle_radio",
            p -> new GadgetItem(p, (player, pos, stack) -> pos == null && VehicleRadios.retuneRidden(player)));
    // Keep these as lambdas: a method reference would load client classes on a dedicated server.
    public static final DeferredItem<ScreenItem> GPS = ITEMS.registerItem("gps",
            p -> new ScreenItem(p, () -> ClientHooks.openMap(false)), new Item.Properties().stacksTo(1));
    public static final DeferredItem<ScreenItem> HANDHELD_RADAR = ITEMS.registerItem("handheld_radar",
            p -> new ScreenItem(p, () -> ClientHooks.openMap(true)), new Item.Properties().stacksTo(1));
    public static final DeferredItem<ScreenItem> PHONE = ITEMS.registerItem("phone",
            p -> new ScreenItem(p, () -> ClientHooks.openPhone()), new Item.Properties().stacksTo(1));

    public static final Supplier<BlockEntityType<TowerBaseBlockEntity>> TOWER_BASE_ENTITY =
            blockEntity("tower_base", TowerBaseBlockEntity::new, TOWER_BASE);
    public static final Supplier<BlockEntityType<CoalGeneratorBlockEntity>> COAL_GENERATOR_ENTITY =
            blockEntity("coal_generator", CoalGeneratorBlockEntity::new, COAL_GENERATOR);
    public static final Supplier<BlockEntityType<RadioReceiverBlockEntity>> RADIO_RECEIVER_ENTITY =
            blockEntity("radio_receiver", RadioReceiverBlockEntity::new, RADIO_RECEIVER);
    public static final Supplier<BlockEntityType<MicrophoneBlockEntity>> MICROPHONE_ENTITY =
            blockEntity("microphone", MicrophoneBlockEntity::new, MICROPHONE);
    public static final Supplier<BlockEntityType<SpeakerBlockEntity>> SPEAKER_ENTITY =
            blockEntity("speaker", SpeakerBlockEntity::new, SPEAKER);
    public static final Supplier<BlockEntityType<TapeRecorderBlockEntity>> TAPE_RECORDER_ENTITY =
            blockEntity("tape_recorder", TapeRecorderBlockEntity::new, TAPE_RECORDER);
    public static final Supplier<BlockEntityType<RemoteTransmitterBlockEntity>> REMOTE_TRANSMITTER_ENTITY =
            blockEntity("remote_transmitter", RemoteTransmitterBlockEntity::new, REMOTE_TRANSMITTER);
    public static final Supplier<BlockEntityType<RemoteReceiverBlockEntity>> REMOTE_RECEIVER_ENTITY =
            blockEntity("remote_receiver", RemoteReceiverBlockEntity::new, REMOTE_RECEIVER);
    public static final Supplier<BlockEntityType<AlertSensorBlockEntity>> ALERT_SENSOR_ENTITY =
            blockEntity("alert_sensor", AlertSensorBlockEntity::new, ALERT_SENSOR);
    public static final Supplier<BlockEntityType<JammerBlockEntity>> JAMMER_ENTITY =
            blockEntity("jammer", JammerBlockEntity::new, JAMMER);
    public static final Supplier<BlockEntityType<RadarScreenBlockEntity>> RADAR_SCREEN_ENTITY =
            blockEntity("radar_screen", RadarScreenBlockEntity::new, RADAR_SCREEN);

    public static final Supplier<BlockEntityType<SirenBlockEntity>> SIREN_ENTITY = blockEntity("siren", SirenBlockEntity::new, SIREN);
    public static final Supplier<BlockEntityType<StationSignBlockEntity>> STATION_SIGN_ENTITY =
            blockEntity("station_sign", StationSignBlockEntity::new, STATION_SIGN);

    public static final DeferredHolder<MenuType<?>, MenuType<CoalGeneratorMenu>> COAL_GENERATOR_MENU =
            MENUS.register("coal_generator", () -> new MenuType<>(CoalGeneratorMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final Supplier<DataComponentType<Integer>> CHANNEL = COMPONENTS.registerComponentType("channel",
            b -> b.persistent(Codec.intRange(1, WalkieTalkieItem.CHANNELS)).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final Supplier<DataComponentType<Boolean>> TRANSMITTING = COMPONENTS.registerComponentType("transmitting",
            b -> b.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    /** The recording on a tape. */
    public static final Supplier<DataComponentType<Track>> TRACK = COMPONENTS.registerComponentType("track",
            b -> b.persistent(Track.CODEC).networkSynchronized(Track.STREAM_CODEC));
    /** What a remote or pager works with. */
    public static final Supplier<DataComponentType<String>> CODE = COMPONENTS.registerComponentType("code",
            b -> b.persistent(Codec.string(0, CodedBlockEntity.MAX_CODE))
                    .networkSynchronized(ByteBufCodecs.stringUtf8(CodedBlockEntity.MAX_CODE)));
    /** Phone number. */
    public static final Supplier<DataComponentType<String>> NUMBER = COMPONENTS.registerComponentType("number",
            b -> b.persistent(Codec.string(1, 16)).networkSynchronized(ByteBufCodecs.stringUtf8(16)));

    /** Blocks without energy that cables should still reach for. */
    public static final TagKey<Block> CABLE_CONNECTS = TagKey.create(Registries.BLOCK, CommunicationsCraft.id("cable_connects"));

    static {
        FEATURES.register("abandoned_tower", AbandonedTowerFeature::new);
    }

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
        FEATURES.register(modBus);
        modBus.addListener(ModContent::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, TOWER_BASE_ENTITY.get(), (be, side) -> be.energy());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, COAL_GENERATOR_ENTITY.get(), (be, side) -> be.energy());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, JAMMER_ENTITY.get(), (be, side) -> be.energy());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, COAL_GENERATOR_ENTITY.get(), (be, side) -> be.fuel());
        event.registerBlock(Capabilities.EnergyStorage.BLOCK,
                (level, pos, state, be, side) -> new CableNetwork.Input(level, pos, side), CABLE.get());
        if (ModList.get().isLoaded("computercraft")) ComputerCraftCompat.register(event);
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F)
                .sound(SoundType.METAL).requiresCorrectToolForDrops();
    }

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD);
    }

    private static BlockBehaviour.Properties glowing(int light) {
        return metal().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? light : 0);
    }

    private static DeferredBlock<DeviceBlock> device(String name, BlockBehaviour.Properties properties, VoxelShape north,
                                                     boolean lit, Supplier<? extends BlockEntityType<? extends DeviceBlockEntity>> type) {
        return block(name, p -> new DeviceBlock(p, north, lit, type), properties.noOcclusion());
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
