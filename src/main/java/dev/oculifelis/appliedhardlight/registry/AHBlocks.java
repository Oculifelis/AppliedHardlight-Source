package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock;
import dev.oculifelis.appliedhardlight.block.FluixMirrorBlock;
import dev.oculifelis.appliedhardlight.block.FluxConduitLensBlock;
import dev.oculifelis.appliedhardlight.block.GridHolotableBlock;
import dev.oculifelis.appliedhardlight.block.HardlightEmitterBlock;
import dev.oculifelis.appliedhardlight.block.HardlightTileBlock;
import dev.oculifelis.appliedhardlight.block.HoloCoreBlock;
import dev.oculifelis.appliedhardlight.block.HoloPedestalBlock;
import dev.oculifelis.appliedhardlight.block.HardlightBarrierBlock;
import dev.oculifelis.appliedhardlight.block.HardlightFieldBlock;
import dev.oculifelis.appliedhardlight.block.HardlightRampBlock;
import dev.oculifelis.appliedhardlight.block.HoloGridProjectorBlock;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AHBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(AppliedHardlightMod.MOD_ID);

    private static BlockBehaviour.Properties machineProps() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLACK)
                .strength(4.0f, 12.0f)
                .sound(SoundType.METAL)
                .requiresCorrectToolForDrops()
                .noOcclusion();
    }

    /** Registers the block only while its feature group is on; otherwise an unbound holder (isBound() is false). */
    private static <B extends Block> DeferredBlock<B> block(AHFeatures group, String name,
            Function<BlockBehaviour.Properties, ? extends B> factory, Supplier<BlockBehaviour.Properties> props) {
        return group.on() ? BLOCKS.registerBlock(name, factory, props) : DeferredBlock.createBlock(AppliedHardlightMod.id(name));
    }

    public static final DeferredBlock<HardlightEmitterBlock> HARDLIGHT_EMITTER =
            block(AHFeatures.OPTICAL_NETWORK, "hardlight_emitter", HardlightEmitterBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<FluixMirrorBlock> FLUIX_MIRROR =
            block(AHFeatures.OPTICAL_NETWORK, "fluix_mirror", FluixMirrorBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<HoloCoreBlock> HOLO_CORE =
            block(AHFeatures.HOLO_CRAFTING, "holo_core", HoloCoreBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<HoloPedestalBlock> HOLO_PEDESTAL =
            block(AHFeatures.HOLO_CRAFTING, "holo_pedestal", HoloPedestalBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<BridgeProjectorBlock> BRIDGE_PROJECTOR =
            block(AHFeatures.HARDLIGHT_BRIDGES, "bridge_projector", BridgeProjectorBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<HardlightTileBlock> HARDLIGHT_TILE =
            block(AHFeatures.HARDLIGHT_BRIDGES, "hardlight_tile", HardlightTileBlock::new, () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(-1.0f, 24.0f)
                    .sound(SoundType.GLASS)
                    .lightLevel(s -> 7)
                    .noOcclusion()
                    .isSuffocating((s, l, p) -> false)
                    .isViewBlocking((s, l, p) -> false)
                    .noLootTable());

    public static final DeferredBlock<GridHolotableBlock> GRID_HOLOTABLE =
            block(AHFeatures.GRID_HOLOTABLE, "grid_holotable", GridHolotableBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<FluxConduitLensBlock> FLUX_CONDUIT_LENS =
            block(AHFeatures.OPTICAL_NETWORK, "flux_conduit_lens", FluxConduitLensBlock::new, () -> machineProps().strength(2.5f, 8.0f));

    /** Shared properties of projected hardlight cells: unbreakable, glowing, no drops, never suffocating. */
    private static BlockBehaviour.Properties cellProps() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_CYAN)
                .strength(-1.0f, 24.0f)
                .sound(SoundType.GLASS)
                .lightLevel(s -> 7)
                .noOcclusion()
                .isSuffocating((s, l, p) -> false)
                .isViewBlocking((s, l, p) -> false)
                .isValidSpawn((s, l, p, t) -> false)
                .noLootTable();
    }

    public static final DeferredBlock<HardlightRampBlock> HARDLIGHT_RAMP =
            block(AHFeatures.HARDLIGHT_BRIDGES, "hardlight_ramp", HardlightRampBlock::new, AHBlocks::cellProps);

    public static final DeferredBlock<HardlightBarrierBlock> HARDLIGHT_BARRIER =
            block(AHFeatures.HARDLIGHT_BARRIERS, "hardlight_barrier", HardlightBarrierBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<HardlightFieldBlock> HARDLIGHT_FIELD =
            block(AHFeatures.HARDLIGHT_BARRIERS, "hardlight_field", HardlightFieldBlock::new, AHBlocks::cellProps);

    public static final DeferredBlock<HoloSignBlock> HOLO_SIGN =
            block(AHFeatures.HOLO_SIGNS, "holo_sign", HoloSignBlock::new, () -> machineProps().strength(1.5f, 6.0f));

    public static final DeferredBlock<HoloGridProjectorBlock> HOLO_GRID_PROJECTOR =
            block(AHFeatures.HOLO_SIGNS, "holo_grid_projector", HoloGridProjectorBlock::new, AHBlocks::machineProps);

    private AHBlocks() {}
}
