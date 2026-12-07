package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AHCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AppliedHardlightMod.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN =
            CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.appliedhardlight"))
                    .icon(() -> AHItems.HOLO_CORE.get().getDefaultInstance())
                    .displayItems((params, output) -> {
                        output.accept(AHItems.HARDLIGHT_EMITTER.get());
                        output.accept(AHItems.FLUIX_MIRROR.get());
                        output.accept(AHItems.HOLO_CORE.get());
                        output.accept(AHItems.HOLO_PEDESTAL.get());
                        output.accept(AHItems.BRIDGE_PROJECTOR.get());
                        output.accept(AHItems.GRID_HOLOTABLE.get());
                        output.accept(AHItems.FLUX_CONDUIT_LENS.get());
                        output.accept(AHItems.OPTIC_LINKER.get());
                        output.accept(AHItems.PRISM_DYE_CARD.get());
                    })
                    .build());

    private AHCreativeTabs() {}
}
