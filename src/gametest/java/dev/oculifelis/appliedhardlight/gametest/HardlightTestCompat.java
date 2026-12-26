package dev.oculifelis.appliedhardlight.gametest;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Version-specific helpers for the GameTests. */
final class HardlightTestCompat {
    private HardlightTestCompat() {}

    @SuppressWarnings("unchecked")
    static IPatternDetails oakPlanksPattern(ServerLevel level) {
        RecipeHolder<?> holder = level.recipeAccess()
                .byKey(ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace("oak_planks"))).orElse(null);
        if (holder == null || !(holder.value() instanceof CraftingRecipe)) return null;
        ItemStack[] in = new ItemStack[9];
        java.util.Arrays.fill(in, ItemStack.EMPTY);
        in[0] = new ItemStack(Items.OAK_LOG);
        ItemStack encoded = PatternDetailsHelper.encodeCraftingPattern((RecipeHolder<CraftingRecipe>) holder, in,
                new ItemStack(Items.OAK_PLANKS, 4), false, false);
        return PatternDetailsHelper.decodePattern(encoded, level);
    }

    static IPatternDetails planksPattern(ServerLevel level, String recipe, net.minecraft.world.item.Item log, net.minecraft.world.item.Item planks) {
        RecipeHolder<?> holder = level.recipeAccess()
                .byKey(ResourceKey.create(Registries.RECIPE, Identifier.withDefaultNamespace(recipe))).orElse(null);
        if (holder == null || !(holder.value() instanceof CraftingRecipe)) return null;
        ItemStack[] in = new ItemStack[9];
        java.util.Arrays.fill(in, ItemStack.EMPTY);
        in[0] = new ItemStack(log);
        ItemStack encoded = PatternDetailsHelper.encodeCraftingPattern((RecipeHolder<CraftingRecipe>) holder, in,
                new ItemStack(planks, 4), false, false);
        return PatternDetailsHelper.decodePattern(encoded, level);
    }

    /** Water bucket and sponge to a wet sponge, from this test mod's own recipe. */
    @SuppressWarnings("unchecked")
    static IPatternDetails wetSpongePattern(ServerLevel level, boolean fluid) {
        RecipeHolder<?> holder = level.recipeAccess().byKey(ResourceKey.create(Registries.RECIPE,
                Identifier.fromNamespaceAndPath("appliedhardlight_test", "wet_sponge"))).orElseThrow();
        ItemStack[] in = new ItemStack[9];
        java.util.Arrays.fill(in, ItemStack.EMPTY);
        in[0] = new ItemStack(Items.WATER_BUCKET);
        in[1] = new ItemStack(Items.SPONGE);
        ItemStack encoded = PatternDetailsHelper.encodeCraftingPattern((RecipeHolder<CraftingRecipe>) holder, in,
                new ItemStack(Items.WET_SPONGE), false, fluid);
        return PatternDetailsHelper.decodePattern(encoded, level);
    }

    /** A pattern no machine here can run, so a job on it stays on its CPU until it is canceled or fed by hand. */
    static ItemStack processingPattern(net.minecraft.world.item.Item in, net.minecraft.world.item.Item out) {
        return PatternDetailsHelper.encodeProcessingPattern(
                java.util.List.of(new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(in), 1)),
                java.util.List.of(new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(out), 1)));
    }
}
