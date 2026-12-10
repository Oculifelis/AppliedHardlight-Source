package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public final class AHTags {
    public static final TagKey<Block> BEAM_PASSABLE = TagKey.create(
            Registries.BLOCK, AppliedHardlightMod.id("beam_passable"));
    public static final TagKey<Block> BRIDGE_REPLACEABLE = TagKey.create(
            Registries.BLOCK, AppliedHardlightMod.id("bridge_replaceable"));
    public static final TagKey<Item> HOLO_PEDESTAL_BLACKLIST = TagKey.create(
            Registries.ITEM, AppliedHardlightMod.id("holo_pedestal_blacklist"));

    /** The shared wrench tag (AE2's quartz wrenches are in it, as are most tech mods' wrenches). */
    public static final TagKey<Item> WRENCH = TagKey.create(
            Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/wrench"));
    public static final TagKey<Item> AE2_QUARTZ_WRENCH = TagKey.create(
            Registries.ITEM, ResourceLocation.fromNamespaceAndPath("ae2", "quartz_wrench"));

    public static boolean isWrench(ItemStack stack) {
        return !stack.isEmpty() && (stack.is(WRENCH) || stack.is(AE2_QUARTZ_WRENCH));
    }

    private AHTags() {}
}
