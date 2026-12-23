package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.FluixMirrorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.GridHolotableBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloGridProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;

public final class AHBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, AppliedHardlightMod.MOD_ID);

    /** Registers the type only while its feature group is on; otherwise an unbound holder (isPresent() is false). */
    private static <T extends BlockEntityType<?>> RegistryObject<T> type(AHFeatures group, String name, Supplier<T> factory) {
        return group.on() ? BLOCK_ENTITIES.register(name, factory)
                : RegistryObject.create(AppliedHardlightMod.id(name), Registries.BLOCK_ENTITY_TYPE, AppliedHardlightMod.MOD_ID);
    }

    public static final RegistryObject<BlockEntityType<HardlightEmitterBlockEntity>> HARDLIGHT_EMITTER =
            type(AHFeatures.OPTICAL_NETWORK, "hardlight_emitter", () ->
                    BlockEntityType.Builder.of(HardlightEmitterBlockEntity::new, AHBlocks.HARDLIGHT_EMITTER.get()).build(null));

    public static final RegistryObject<BlockEntityType<FluixMirrorBlockEntity>> FLUIX_MIRROR =
            type(AHFeatures.OPTICAL_NETWORK, "fluix_mirror", () ->
                    BlockEntityType.Builder.of(FluixMirrorBlockEntity::new, AHBlocks.FLUIX_MIRROR.get()).build(null));

    public static final RegistryObject<BlockEntityType<HoloCoreBlockEntity>> HOLO_CORE =
            type(AHFeatures.HOLO_CRAFTING, "holo_core", () ->
                    BlockEntityType.Builder.of(HoloCoreBlockEntity::new, AHBlocks.HOLO_CORE.get()).build(null));

    public static final RegistryObject<BlockEntityType<HoloPedestalBlockEntity>> HOLO_PEDESTAL =
            type(AHFeatures.HOLO_CRAFTING, "holo_pedestal", () ->
                    BlockEntityType.Builder.of(HoloPedestalBlockEntity::new, AHBlocks.HOLO_PEDESTAL.get()).build(null));

    public static final RegistryObject<BlockEntityType<BridgeProjectorBlockEntity>> BRIDGE_PROJECTOR =
            type(AHFeatures.HARDLIGHT_BRIDGES, "bridge_projector", () ->
                    BlockEntityType.Builder.of(BridgeProjectorBlockEntity::new, AHBlocks.BRIDGE_PROJECTOR.get()).build(null));

    public static final RegistryObject<BlockEntityType<GridHolotableBlockEntity>> GRID_HOLOTABLE =
            type(AHFeatures.GRID_HOLOTABLE, "grid_holotable", () ->
                    BlockEntityType.Builder.of(GridHolotableBlockEntity::new, AHBlocks.GRID_HOLOTABLE.get()).build(null));

    public static final RegistryObject<BlockEntityType<FluxConduitLensBlockEntity>> FLUX_CONDUIT_LENS =
            type(AHFeatures.OPTICAL_NETWORK, "flux_conduit_lens", () ->
                    BlockEntityType.Builder.of(FluxConduitLensBlockEntity::new, AHBlocks.FLUX_CONDUIT_LENS.get()).build(null));

    public static final RegistryObject<BlockEntityType<HoloSignBlockEntity>> HOLO_SIGN =
            type(AHFeatures.HOLO_SIGNS, "holo_sign", () ->
                    BlockEntityType.Builder.of(HoloSignBlockEntity::new, AHBlocks.HOLO_SIGN.get()).build(null));

    public static final RegistryObject<BlockEntityType<HoloGridProjectorBlockEntity>> HOLO_GRID_PROJECTOR =
            type(AHFeatures.HOLO_SIGNS, "holo_grid_projector", () ->
                    BlockEntityType.Builder.of(HoloGridProjectorBlockEntity::new, AHBlocks.HOLO_GRID_PROJECTOR.get()).build(null));

    private AHBlockEntities() {}
}
