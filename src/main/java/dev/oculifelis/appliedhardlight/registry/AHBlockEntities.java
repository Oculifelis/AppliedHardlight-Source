package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AHBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, AppliedHardlightMod.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HardlightEmitterBlockEntity>> HARDLIGHT_EMITTER =
            BLOCK_ENTITIES.register("hardlight_emitter", () -> new BlockEntityType<>(HardlightEmitterBlockEntity::new, AHBlocks.HARDLIGHT_EMITTER.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluixMirrorBlockEntity>> FLUIX_MIRROR =
            BLOCK_ENTITIES.register("fluix_mirror", () -> new BlockEntityType<>(FluixMirrorBlockEntity::new, AHBlocks.FLUIX_MIRROR.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HoloCoreBlockEntity>> HOLO_CORE =
            BLOCK_ENTITIES.register("holo_core", () -> new BlockEntityType<>(HoloCoreBlockEntity::new, AHBlocks.HOLO_CORE.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HoloPedestalBlockEntity>> HOLO_PEDESTAL =
            BLOCK_ENTITIES.register("holo_pedestal", () -> new BlockEntityType<>(HoloPedestalBlockEntity::new, AHBlocks.HOLO_PEDESTAL.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BridgeProjectorBlockEntity>> BRIDGE_PROJECTOR =
            BLOCK_ENTITIES.register("bridge_projector", () -> new BlockEntityType<>(BridgeProjectorBlockEntity::new, AHBlocks.BRIDGE_PROJECTOR.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GridHolotableBlockEntity>> GRID_HOLOTABLE =
            BLOCK_ENTITIES.register("grid_holotable", () -> new BlockEntityType<>(GridHolotableBlockEntity::new, AHBlocks.GRID_HOLOTABLE.get()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluxConduitLensBlockEntity>> FLUX_CONDUIT_LENS =
            BLOCK_ENTITIES.register("flux_conduit_lens", () -> new BlockEntityType<>(FluxConduitLensBlockEntity::new, AHBlocks.FLUX_CONDUIT_LENS.get()));

    private AHBlockEntities() {}
}
