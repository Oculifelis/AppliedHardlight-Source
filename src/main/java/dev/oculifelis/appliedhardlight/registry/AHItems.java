package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.item.OpticLinkerItem;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import dev.oculifelis.appliedhardlight.item.TooltipBlockItem;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AHItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AppliedHardlightMod.MOD_ID);

    /** Registers the item only while its feature group is on; otherwise an unbound holder (isBound() is false). */
    private static <I extends Item> DeferredItem<I> item(AHFeatures group, String name, Supplier<I> factory) {
        return group.on() ? ITEMS.register(name, factory) : DeferredItem.createItem(AppliedHardlightMod.id(name));
    }

    public static final DeferredItem<BlockItem> HARDLIGHT_EMITTER = item(AHFeatures.OPTICAL_NETWORK, "hardlight_emitter",
            () -> new TooltipBlockItem(AHBlocks.HARDLIGHT_EMITTER.get(), new Item.Properties(), "tooltip.appliedhardlight.hardlight_emitter"));
    public static final DeferredItem<BlockItem> FLUIX_MIRROR = item(AHFeatures.OPTICAL_NETWORK, "fluix_mirror",
            () -> new TooltipBlockItem(AHBlocks.FLUIX_MIRROR.get(), new Item.Properties(), "tooltip.appliedhardlight.fluix_mirror"));
    public static final DeferredItem<BlockItem> HOLO_CORE = item(AHFeatures.HOLO_CRAFTING, "holo_core",
            () -> new TooltipBlockItem(AHBlocks.HOLO_CORE.get(), new Item.Properties(), "tooltip.appliedhardlight.holo_core"));
    public static final DeferredItem<BlockItem> HOLO_PEDESTAL = item(AHFeatures.HOLO_CRAFTING, "holo_pedestal",
            () -> new TooltipBlockItem(AHBlocks.HOLO_PEDESTAL.get(), new Item.Properties(), "tooltip.appliedhardlight.holo_pedestal"));
    public static final DeferredItem<BlockItem> BRIDGE_PROJECTOR = item(AHFeatures.HARDLIGHT_BRIDGES, "bridge_projector",
            () -> new TooltipBlockItem(AHBlocks.BRIDGE_PROJECTOR.get(), new Item.Properties(), "tooltip.appliedhardlight.bridge_projector"));
    public static final DeferredItem<BlockItem> GRID_HOLOTABLE = item(AHFeatures.GRID_HOLOTABLE, "grid_holotable",
            () -> new TooltipBlockItem(AHBlocks.GRID_HOLOTABLE.get(), new Item.Properties(), "tooltip.appliedhardlight.grid_holotable"));
    public static final DeferredItem<BlockItem> FLUX_CONDUIT_LENS = item(AHFeatures.OPTICAL_NETWORK, "flux_conduit_lens",
            () -> new TooltipBlockItem(AHBlocks.FLUX_CONDUIT_LENS.get(), new Item.Properties(), "tooltip.appliedhardlight.flux_conduit_lens"));

    public static final DeferredItem<BlockItem> HARDLIGHT_BARRIER = item(AHFeatures.HARDLIGHT_BARRIERS, "hardlight_barrier",
            () -> new TooltipBlockItem(AHBlocks.HARDLIGHT_BARRIER.get(), new Item.Properties(), "tooltip.appliedhardlight.hardlight_barrier"));
    public static final DeferredItem<BlockItem> HOLO_SIGN = item(AHFeatures.HOLO_SIGNS, "holo_sign",
            () -> new TooltipBlockItem(AHBlocks.HOLO_SIGN.get(), new Item.Properties(), "tooltip.appliedhardlight.holo_sign"));
    public static final DeferredItem<BlockItem> HOLO_GRID_PROJECTOR = item(AHFeatures.HOLO_SIGNS, "holo_grid_projector",
            () -> new TooltipBlockItem(AHBlocks.HOLO_GRID_PROJECTOR.get(), new Item.Properties(), "tooltip.appliedhardlight.holo_grid_projector"));

    public static final DeferredItem<OpticLinkerItem> OPTIC_LINKER =
            ITEMS.register("optic_linker", () -> new OpticLinkerItem(new Item.Properties().stacksTo(1)));

    public static final DeferredItem<PrismDyeCardItem> PRISM_DYE_CARD =
            item(AHFeatures.PRISM_DYE_CARD, "prism_dye_card", () -> new PrismDyeCardItem(new Item.Properties().stacksTo(16)));

    private AHItems() {}
}
