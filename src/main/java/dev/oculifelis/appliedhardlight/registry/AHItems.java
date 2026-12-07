package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.item.OpticLinkerItem;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import dev.oculifelis.appliedhardlight.item.TooltipBlockItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AHItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AppliedHardlightMod.MOD_ID);

    public static final DeferredItem<BlockItem> HARDLIGHT_EMITTER = ITEMS.register("hardlight_emitter",
            () -> new TooltipBlockItem(AHBlocks.HARDLIGHT_EMITTER.get(), new Item.Properties(), "tooltip.appliedhardlight.hardlight_emitter"));
    public static final DeferredItem<BlockItem> FLUIX_MIRROR = ITEMS.register("fluix_mirror",
            () -> new TooltipBlockItem(AHBlocks.FLUIX_MIRROR.get(), new Item.Properties(), "tooltip.appliedhardlight.fluix_mirror"));
    public static final DeferredItem<BlockItem> HOLO_CORE = ITEMS.register("holo_core",
            () -> new TooltipBlockItem(AHBlocks.HOLO_CORE.get(), new Item.Properties(), "tooltip.appliedhardlight.holo_core"));
    public static final DeferredItem<BlockItem> HOLO_PEDESTAL = ITEMS.register("holo_pedestal",
            () -> new TooltipBlockItem(AHBlocks.HOLO_PEDESTAL.get(), new Item.Properties(), "tooltip.appliedhardlight.holo_pedestal"));
    public static final DeferredItem<BlockItem> BRIDGE_PROJECTOR = ITEMS.register("bridge_projector",
            () -> new TooltipBlockItem(AHBlocks.BRIDGE_PROJECTOR.get(), new Item.Properties(), "tooltip.appliedhardlight.bridge_projector"));
    public static final DeferredItem<BlockItem> GRID_HOLOTABLE = ITEMS.register("grid_holotable",
            () -> new TooltipBlockItem(AHBlocks.GRID_HOLOTABLE.get(), new Item.Properties(), "tooltip.appliedhardlight.grid_holotable"));
    public static final DeferredItem<BlockItem> FLUX_CONDUIT_LENS = ITEMS.register("flux_conduit_lens",
            () -> new TooltipBlockItem(AHBlocks.FLUX_CONDUIT_LENS.get(), new Item.Properties(), "tooltip.appliedhardlight.flux_conduit_lens"));

    public static final DeferredItem<OpticLinkerItem> OPTIC_LINKER =
            ITEMS.register("optic_linker", () -> new OpticLinkerItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<PrismDyeCardItem> PRISM_DYE_CARD =
            ITEMS.register("prism_dye_card", () -> new PrismDyeCardItem(new Item.Properties().stacksTo(16)));

    private AHItems() {}
}
