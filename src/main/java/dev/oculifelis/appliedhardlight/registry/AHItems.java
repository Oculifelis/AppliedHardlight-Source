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

    public static final DeferredItem<BlockItem> HARDLIGHT_EMITTER = ITEMS.registerItem("hardlight_emitter",
            props -> new TooltipBlockItem(AHBlocks.HARDLIGHT_EMITTER.get(), props, "tooltip.appliedhardlight.hardlight_emitter"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> FLUIX_MIRROR = ITEMS.registerItem("fluix_mirror",
            props -> new TooltipBlockItem(AHBlocks.FLUIX_MIRROR.get(), props, "tooltip.appliedhardlight.fluix_mirror"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> HOLO_CORE = ITEMS.registerItem("holo_core",
            props -> new TooltipBlockItem(AHBlocks.HOLO_CORE.get(), props, "tooltip.appliedhardlight.holo_core"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> HOLO_PEDESTAL = ITEMS.registerItem("holo_pedestal",
            props -> new TooltipBlockItem(AHBlocks.HOLO_PEDESTAL.get(), props, "tooltip.appliedhardlight.holo_pedestal"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> BRIDGE_PROJECTOR = ITEMS.registerItem("bridge_projector",
            props -> new TooltipBlockItem(AHBlocks.BRIDGE_PROJECTOR.get(), props, "tooltip.appliedhardlight.bridge_projector"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> GRID_HOLOTABLE = ITEMS.registerItem("grid_holotable",
            props -> new TooltipBlockItem(AHBlocks.GRID_HOLOTABLE.get(), props, "tooltip.appliedhardlight.grid_holotable"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> FLUX_CONDUIT_LENS = ITEMS.registerItem("flux_conduit_lens",
            props -> new TooltipBlockItem(AHBlocks.FLUX_CONDUIT_LENS.get(), props, "tooltip.appliedhardlight.flux_conduit_lens"),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    public static final DeferredItem<OpticLinkerItem> OPTIC_LINKER =
            ITEMS.registerItem("optic_linker", OpticLinkerItem::new, () -> new Item.Properties().stacksTo(1));

    public static final DeferredItem<PrismDyeCardItem> PRISM_DYE_CARD =
            ITEMS.registerItem("prism_dye_card", PrismDyeCardItem::new, () -> new Item.Properties().stacksTo(16));

    private AHItems() {}
}
