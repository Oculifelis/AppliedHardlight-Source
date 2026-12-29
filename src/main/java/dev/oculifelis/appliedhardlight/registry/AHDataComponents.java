package dev.oculifelis.appliedhardlight.registry;

import com.mojang.serialization.Codec;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AHDataComponents {
    // Both saved stacks and AE2 item keys decode their components through this codec.
    private static final Codec<ResourceLocation> THEME_CODEC =
            ResourceLocation.CODEC.xmap(AHDataReload::savedThemeId, Function.identity());

    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, AppliedHardlightMod.MOD_ID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> THEME_ID =
            DATA_COMPONENTS.registerComponentType("theme_id", builder -> builder
                    .persistent(THEME_CODEC)
                    .networkSynchronized(ResourceLocation.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BlockPos>> BOUND_POS =
            DATA_COMPONENTS.registerComponentType("bound_pos", builder -> builder
                    .persistent(BlockPos.CODEC)
                    .networkSynchronized(BlockPos.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GlobalPos>> BOUND_ORIGIN =
            DATA_COMPONENTS.registerComponentType("bound_origin", builder -> builder
                    .persistent(GlobalPos.CODEC)
                    .networkSynchronized(GlobalPos.STREAM_CODEC));

    /** The Prism theme a Memory Card carries from one Applied Hardlight block to another. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> EXPORTED_THEME =
            DATA_COMPONENTS.registerComponentType("exported_theme", builder -> builder
                    .persistent(THEME_CODEC)
                    .networkSynchronized(ResourceLocation.STREAM_CODEC));

    private AHDataComponents() {}
}
