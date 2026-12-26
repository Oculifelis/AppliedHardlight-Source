package dev.oculifelis.appliedhardlight.test;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;

/** Version-specific helpers for the GameTests. */
final class HardlightTestCompat {
    private HardlightTestCompat() {}

    /** A survival player; GameTestHelper's own mock player is always in creative mode. */
    static Player mockPlayer(GameTestHelper helper) {
        return new Player(helper.getLevel(), BlockPos.ZERO, 0.0F, new GameProfile(UUID.randomUUID(), "test-mock-player")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
            @Override public boolean isLocalPlayer() { return true; }
        };
    }

    static IPatternDetails oakPlanksPattern(ServerLevel level) {
        var holder = level.getRecipeManager().byKey(new ResourceLocation("oak_planks")).orElse(null);
        if (!(holder instanceof CraftingRecipe crafting)) return null;
        ItemStack[] in = new ItemStack[9];
        java.util.Arrays.fill(in, ItemStack.EMPTY);
        in[0] = new ItemStack(Items.OAK_LOG);
        ItemStack encoded = PatternDetailsHelper.encodeCraftingPattern(crafting, in,
                new ItemStack(Items.OAK_PLANKS, 4), false, false);
        return PatternDetailsHelper.decodePattern(encoded, level);
    }

    static IPatternDetails planksPattern(ServerLevel level, String recipe, net.minecraft.world.item.Item log, net.minecraft.world.item.Item planks) {
        var holder = level.getRecipeManager().byKey(new ResourceLocation(recipe)).orElse(null);
        if (!(holder instanceof CraftingRecipe crafting)) return null;
        ItemStack[] in = new ItemStack[9];
        java.util.Arrays.fill(in, ItemStack.EMPTY);
        in[0] = new ItemStack(log);
        ItemStack encoded = PatternDetailsHelper.encodeCraftingPattern(crafting, in,
                new ItemStack(planks, 4), false, false);
        return PatternDetailsHelper.decodePattern(encoded, level);
    }

    /** Water bucket and sponge to a wet sponge, from this test mod's own recipe. */
    static IPatternDetails wetSpongePattern(ServerLevel level, boolean fluid) {
        var recipe = (CraftingRecipe) level.getRecipeManager().byKey(new ResourceLocation("appliedhardlight_test", "wet_sponge")).orElseThrow();
        ItemStack[] in = new ItemStack[9];
        java.util.Arrays.fill(in, ItemStack.EMPTY);
        in[0] = new ItemStack(Items.WATER_BUCKET);
        in[1] = new ItemStack(Items.SPONGE);
        ItemStack encoded = PatternDetailsHelper.encodeCraftingPattern(recipe, in,
                new ItemStack(Items.WET_SPONGE), false, fluid);
        return PatternDetailsHelper.decodePattern(encoded, level);
    }

    /** A pattern no machine here can run, so a job on it stays on its CPU until it is canceled or fed by hand. */
    static ItemStack processingPattern(net.minecraft.world.item.Item in, net.minecraft.world.item.Item out) {
        return PatternDetailsHelper.encodeProcessingPattern(
                new appeng.api.stacks.GenericStack[] {new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(in), 1)},
                new appeng.api.stacks.GenericStack[] {new appeng.api.stacks.GenericStack(appeng.api.stacks.AEItemKey.of(out), 1)});
    }
}
