package dev.oculifelis.appliedhardlight.registry;

import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class AHTags {
    public static final TagKey<Block> BEAM_PASSABLE = TagKey.create(
            Registries.BLOCK, AppliedHardlightMod.id("beam_passable"));
    public static final TagKey<Block> BRIDGE_REPLACEABLE = TagKey.create(
            Registries.BLOCK, AppliedHardlightMod.id("bridge_replaceable"));
    public static final TagKey<Item> HOLO_PEDESTAL_BLACKLIST = TagKey.create(
            Registries.ITEM, AppliedHardlightMod.id("holo_pedestal_blacklist"));

    private AHTags() {}
}
