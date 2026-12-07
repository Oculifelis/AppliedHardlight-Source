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

    public static final DeferredBlock<HardlightEmitterBlock> HARDLIGHT_EMITTER =
            BLOCKS.register("hardlight_emitter", () -> new HardlightEmitterBlock(machineProps()));

    public static final DeferredBlock<FluixMirrorBlock> FLUIX_MIRROR =
            BLOCKS.register("fluix_mirror", () -> new FluixMirrorBlock(machineProps()));

    public static final DeferredBlock<HoloCoreBlock> HOLO_CORE =
            BLOCKS.register("holo_core", () -> new HoloCoreBlock(machineProps()));

    public static final DeferredBlock<HoloPedestalBlock> HOLO_PEDESTAL =
            BLOCKS.register("holo_pedestal", () -> new HoloPedestalBlock(machineProps()));

    public static final DeferredBlock<BridgeProjectorBlock> BRIDGE_PROJECTOR =
            BLOCKS.register("bridge_projector", () -> new BridgeProjectorBlock(machineProps()));

    public static final DeferredBlock<HardlightTileBlock> HARDLIGHT_TILE =
            BLOCKS.register("hardlight_tile", () -> new HardlightTileBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(-1.0f, 24.0f)
                    .sound(SoundType.GLASS)
                    .lightLevel(s -> 7)
                    .noOcclusion()
                    .noLootTable()));

    public static final DeferredBlock<GridHolotableBlock> GRID_HOLOTABLE =
            BLOCKS.register("grid_holotable", () -> new GridHolotableBlock(machineProps()));

    public static final DeferredBlock<FluxConduitLensBlock> FLUX_CONDUIT_LENS =
            BLOCKS.register("flux_conduit_lens", () -> new FluxConduitLensBlock(machineProps().strength(2.5f, 8.0f)));

    private AHBlocks() {}
}
