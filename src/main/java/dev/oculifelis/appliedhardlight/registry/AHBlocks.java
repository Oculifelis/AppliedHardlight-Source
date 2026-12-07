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

    public static final DeferredBlock<HardlightEmitterBlock> HARDLIGHT_EMITTER =
            BLOCKS.registerBlock("hardlight_emitter", HardlightEmitterBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<FluixMirrorBlock> FLUIX_MIRROR =
            BLOCKS.registerBlock("fluix_mirror", FluixMirrorBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<HoloCoreBlock> HOLO_CORE =
            BLOCKS.registerBlock("holo_core", HoloCoreBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<HoloPedestalBlock> HOLO_PEDESTAL =
            BLOCKS.registerBlock("holo_pedestal", HoloPedestalBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<BridgeProjectorBlock> BRIDGE_PROJECTOR =
            BLOCKS.registerBlock("bridge_projector", BridgeProjectorBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<HardlightTileBlock> HARDLIGHT_TILE =
            BLOCKS.registerBlock("hardlight_tile", HardlightTileBlock::new, () -> BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(-1.0f, 24.0f)
                    .sound(SoundType.GLASS)
                    .lightLevel(s -> 7)
                    .noOcclusion()
                    .noLootTable());

    public static final DeferredBlock<GridHolotableBlock> GRID_HOLOTABLE =
            BLOCKS.registerBlock("grid_holotable", GridHolotableBlock::new, AHBlocks::machineProps);

    public static final DeferredBlock<FluxConduitLensBlock> FLUX_CONDUIT_LENS =
            BLOCKS.registerBlock("flux_conduit_lens", FluxConduitLensBlock::new, () -> machineProps().strength(2.5f, 8.0f));

    private AHBlocks() {}
}
