package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import java.util.List;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AHCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, AppliedHardlightMod.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN =
            CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.appliedhardlight"))
                    .icon(() -> (AHItems.HOLO_CORE.isBound() ? AHItems.HOLO_CORE.get() : AHItems.OPTIC_LINKER.get()).getDefaultInstance())
                    .displayItems((params, output) -> {
                        // switched-off feature groups leave their items unregistered, so only bound ones are listed
                        for (DeferredItem<? extends Item> item : List.of(AHItems.HARDLIGHT_EMITTER, AHItems.FLUIX_MIRROR,
                                AHItems.HOLO_CORE, AHItems.HOLO_PEDESTAL, AHItems.BRIDGE_PROJECTOR, AHItems.GRID_HOLOTABLE,
                                AHItems.FLUX_CONDUIT_LENS, AHItems.HARDLIGHT_BARRIER, AHItems.HOLO_SIGN, AHItems.HOLO_GRID_PROJECTOR,
                                AHItems.OPTIC_LINKER, AHItems.PRISM_DYE_CARD)) {
                            if (item.isBound()) output.accept(item.get());
                        }
                    })
                    .build());

    private AHCreativeTabs() {}
}
