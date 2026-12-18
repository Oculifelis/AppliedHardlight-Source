package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.item.OpticLinkerItem;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import dev.oculifelis.appliedhardlight.item.TooltipBlockItem;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class AHItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(AppliedHardlightMod.MOD_ID);

    /** Registers the item only while its feature group is on; otherwise an unbound holder (isBound() is false). */
    private static <I extends Item> DeferredItem<I> item(AHFeatures group, String name,
            Function<Item.Properties, ? extends I> factory, Supplier<Item.Properties> props) {
        return group.on() ? ITEMS.registerItem(name, factory, props) : DeferredItem.createItem(AppliedHardlightMod.id(name));
    }

    public static final DeferredItem<BlockItem> HARDLIGHT_EMITTER = item(AHFeatures.OPTICAL_NETWORK, "hardlight_emitter",
            props -> new TooltipBlockItem(AHBlocks.HARDLIGHT_EMITTER.get(), props, "tooltip.appliedhardlight.hardlight_emitter"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> FLUIX_MIRROR = item(AHFeatures.OPTICAL_NETWORK, "fluix_mirror",
            props -> new TooltipBlockItem(AHBlocks.FLUIX_MIRROR.get(), props, "tooltip.appliedhardlight.fluix_mirror"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> HOLO_CORE = item(AHFeatures.HOLO_CRAFTING, "holo_core",
            props -> new TooltipBlockItem(AHBlocks.HOLO_CORE.get(), props, "tooltip.appliedhardlight.holo_core"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> HOLO_PEDESTAL = item(AHFeatures.HOLO_CRAFTING, "holo_pedestal",
            props -> new TooltipBlockItem(AHBlocks.HOLO_PEDESTAL.get(), props, "tooltip.appliedhardlight.holo_pedestal"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> BRIDGE_PROJECTOR = item(AHFeatures.HARDLIGHT_BRIDGES, "bridge_projector",
            props -> new TooltipBlockItem(AHBlocks.BRIDGE_PROJECTOR.get(), props, "tooltip.appliedhardlight.bridge_projector"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> GRID_HOLOTABLE = item(AHFeatures.GRID_HOLOTABLE, "grid_holotable",
            props -> new TooltipBlockItem(AHBlocks.GRID_HOLOTABLE.get(), props, "tooltip.appliedhardlight.grid_holotable"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> FLUX_CONDUIT_LENS = item(AHFeatures.OPTICAL_NETWORK, "flux_conduit_lens",
            props -> new TooltipBlockItem(AHBlocks.FLUX_CONDUIT_LENS.get(), props, "tooltip.appliedhardlight.flux_conduit_lens"),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    public static final DeferredItem<BlockItem> HARDLIGHT_BARRIER = item(AHFeatures.HARDLIGHT_BARRIERS, "hardlight_barrier",
            props -> new TooltipBlockItem(AHBlocks.HARDLIGHT_BARRIER.get(), props, "tooltip.appliedhardlight.hardlight_barrier"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> HOLO_SIGN = item(AHFeatures.HOLO_SIGNS, "holo_sign",
            props -> new TooltipBlockItem(AHBlocks.HOLO_SIGN.get(), props, "tooltip.appliedhardlight.holo_sign"),
            () -> new Item.Properties().useBlockDescriptionPrefix());
    public static final DeferredItem<BlockItem> HOLO_GRID_PROJECTOR = item(AHFeatures.HOLO_SIGNS, "holo_grid_projector",
            props -> new TooltipBlockItem(AHBlocks.HOLO_GRID_PROJECTOR.get(), props, "tooltip.appliedhardlight.holo_grid_projector"),
            () -> new Item.Properties().useBlockDescriptionPrefix());

    public static final DeferredItem<OpticLinkerItem> OPTIC_LINKER =
            ITEMS.registerItem("optic_linker", OpticLinkerItem::new, () -> new Item.Properties().stacksTo(1));

    public static final DeferredItem<PrismDyeCardItem> PRISM_DYE_CARD =
            item(AHFeatures.PRISM_DYE_CARD, "prism_dye_card", PrismDyeCardItem::new, () -> new Item.Properties().stacksTo(16));

    private AHItems() {}
}
