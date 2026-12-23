package dev.oculifelis.appliedhardlight.test;

import appeng.api.networking.IGrid;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.mojang.authlib.GameProfile;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.block.MemoryCards;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.minecraft.gametest.framework.GameTest;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Holo Sign clicks against AE2's Conversion Monitor rules. Every click goes through the server's own click handling
 * (ServerPlayerGameMode), so the vanilla sneak rules and the mod's event listeners take part.
 */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class SignTests {

    /** Three signs facing north; x 5 is the left one, beside the chest. */
    private static final BlockPos A = new BlockPos(5, 2, 2), B = new BlockPos(4, 2, 2), C = new BlockPos(3, 2, 2);
    private static final BlockPos CHEST = new BlockPos(6, 2, 2);

    private static void build(GameTestHelper helper, boolean power) {
        if (power) helper.setBlock(new BlockPos(7, 2, 2), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(CHEST, AEBlocks.ME_CHEST.block().defaultBlockState());
        BlockState sign = AHBlocks.HOLO_SIGN.get().defaultBlockState().setValue(HoloSignBlock.FACING, Direction.NORTH);
        for (BlockPos p : new BlockPos[]{A, B, C}) helper.setBlock(p, sign);
        helper.runAfterDelay(5, () -> ((MEChestBlockEntity) helper.getBlockEntity(CHEST)).setCell(AEItems.ITEM_CELL_1K.stack()));
    }

    private static HoloSignBlockEntity sign(GameTestHelper helper, BlockPos p) {
        return ((HoloSignBlockEntity) helper.getBlockEntity(p));
    }

    private static ServerPlayer player(GameTestHelper helper, GameType mode) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "sign_test"));
        player.setGameMode(mode);
        Vec3 stand = helper.absoluteVec(new Vec3(4.5, 1.5, 0.5));
        player.setPos(stand.x, stand.y, stand.z);
        return player;
    }

    /** Right-click on the sign's screen with the given stack in the main hand. */
    private static void use(GameTestHelper helper, ServerPlayer player, BlockPos p, ItemStack held, boolean sneak) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setShiftKeyDown(sneak);
        BlockPos abs = helper.absolutePos(p);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(abs).add(0, 0, 0.375), Direction.NORTH, abs, false);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        player.setShiftKeyDown(false);
    }

    private static void leftClick(GameTestHelper helper, ServerPlayer player, BlockPos p, Direction face, boolean sneak) {
        player.setShiftKeyDown(sneak);
        player.gameMode.handleBlockBreakAction(helper.absolutePos(p), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, face,
                helper.getLevel().getMaxBuildHeight(), 0);
        player.setShiftKeyDown(false);
    }

    private static long stored(GameTestHelper helper, AEKey key) {
        IGrid grid = sign(helper, A).getMainNode().getGrid();
        return grid.getStorageService().getInventory().getAvailableStacks().get(key);
    }

    private static void shows(GameTestHelper helper, BlockPos p, AEKey key, String when) {
        AEKey now = sign(helper, p).getKey();
        helper.assertTrue(java.util.Objects.equals(now, key), when + ": the sign should show " + key + ", got " + now);
    }

    private static void check(GameTestHelper helper, long got, long want, String what) {
        helper.assertTrue(got == want, what + ": want " + want + ", got " + got);
    }

    private static AEItemKey key(Item item) {
        return AEItemKey.of(item);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void unlockedClicks(GameTestHelper helper) {
        build(helper, true);
        helper.runAfterDelay(40, () -> {
            ServerPlayer player = player(helper, GameType.SURVIVAL);
            use(helper, player, A, new ItemStack(Items.IRON_INGOT, 10), false);
            shows(helper, A, key(Items.IRON_INGOT), "First click with iron");
            check(helper, player.getMainHandItem().getCount(), 10, "Setting the item keeps the stack");
            use(helper, player, A, player.getMainHandItem(), false);
            check(helper, player.getMainHandItem().getCount(), 0, "The shown item goes into the network");
            check(helper, stored(helper, key(Items.IRON_INGOT)), 10, "Iron in the network");
            use(helper, player, A, new ItemStack(Items.GOLD_INGOT, 3), false);
            shows(helper, A, key(Items.GOLD_INGOT), "Another item replaces it");
            check(helper, player.getMainHandItem().getCount(), 3, "Changing the item keeps the stack");
            use(helper, player, A, new ItemStack(Items.DIAMOND), true);
            shows(helper, A, key(Items.GOLD_INGOT), "A sneaking click with an item skips the sign");
            use(helper, player, A, AEItems.CERTUS_QUARTZ_WRENCH.stack(), false);
            shows(helper, A, key(AEItems.CERTUS_QUARTZ_WRENCH.asItem()), "An unlocked monitor shows a wrench like any item");
            use(helper, player, A, ItemStack.EMPTY, false);
            shows(helper, A, null, "An empty hand clears it");
            use(helper, player, A, ItemStack.EMPTY, false);
            shows(helper, A, null, "An empty hand on an empty sign");
            // Fluid: the first click shows the bucket, the second what is in it, and the bucket stays in hand.
            use(helper, player, A, new ItemStack(Items.WATER_BUCKET), false);
            shows(helper, A, key(Items.WATER_BUCKET), "First click with a water bucket");
            use(helper, player, A, player.getMainHandItem(), false);
            shows(helper, A, AEFluidKey.of(Fluids.WATER), "Second click with a water bucket");
            helper.assertTrue(player.getMainHandItem().is(Items.WATER_BUCKET), "The water bucket should stay in hand");
            leftClick(helper, player, A, Direction.NORTH, false);
            helper.assertTrue(helper.getBlockState(A).is(AHBlocks.HOLO_SIGN.get()), "A left-click on a fluid sign does nothing");
            use(helper, player, A, new ItemStack(Items.IRON_INGOT), false);
            shows(helper, A, key(Items.IRON_INGOT), "An item replaces the fluid");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void leftClicks(GameTestHelper helper) {
        build(helper, true);
        helper.runAfterDelay(40, () -> {
            ServerPlayer player = player(helper, GameType.SURVIVAL);
            use(helper, player, A, new ItemStack(Items.IRON_INGOT, 64), false);
            use(helper, player, A, player.getMainHandItem(), false);
            use(helper, player, A, new ItemStack(Items.IRON_INGOT, 16), false);
            check(helper, stored(helper, key(Items.IRON_INGOT)), 80, "Iron stored");
        });
        helper.runAfterDelay(45, () -> {
            check(helper, sign(helper, A).getAmount(), 80, "The count follows a click within a few ticks");
            ServerPlayer player = player(helper, GameType.SURVIVAL);
            leftClick(helper, player, A, Direction.NORTH, true);
            check(helper, player.getInventory().countItem(Items.IRON_INGOT), 1, "Sneak-left-click takes one");
            leftClick(helper, player, A, Direction.NORTH, false);
            check(helper, player.getInventory().countItem(Items.IRON_INGOT), 65, "Left-click takes a stack");
            leftClick(helper, player, A, Direction.NORTH, false);
            check(helper, player.getInventory().countItem(Items.IRON_INGOT), 80, "Left-click takes what is left");
            // Creative players click the screen too; only the edge mines the sign.
            ServerPlayer creative = player(helper, GameType.CREATIVE);
            leftClick(helper, creative, A, Direction.NORTH, false);
            leftClick(helper, creative, B, Direction.NORTH, false);
            helper.assertTrue(helper.getBlockState(A).is(AHBlocks.HOLO_SIGN.get()) && helper.getBlockState(B).is(AHBlocks.HOLO_SIGN.get()),
                    "A left-click on the screen should never mine a sign");
            leftClick(helper, creative, A, Direction.UP, false);
            helper.assertTrue(helper.getBlockState(A).isAir(), "A left-click on the edge should mine the sign");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void lockedClicks(GameTestHelper helper) {
        build(helper, true);
        helper.runAfterDelay(40, () -> {
            ServerPlayer player = player(helper, GameType.SURVIVAL);
            use(helper, player, A, new ItemStack(Items.IRON_INGOT), false);
            use(helper, player, A, ItemStack.EMPTY, true);
            helper.assertTrue(sign(helper, A).isLocked(), "A sneaking empty hand should lock the sign");
            shows(helper, A, key(Items.IRON_INGOT), "Locking");
            helper.assertTrue(!sign(helper, B).isLocked(), "Each sign has its own lock");
            // Empty hand: every stack of the shown item in the 36 main slots, as AE2 does it. The off hand is left alone.
            player.getInventory().clearContent();
            player.getInventory().setItem(3, new ItemStack(Items.IRON_INGOT, 20));
            player.getInventory().setItem(20, new ItemStack(Items.IRON_INGOT, 64));
            player.getInventory().setItem(21, new ItemStack(Items.GOLD_INGOT, 5));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_INGOT, 2));
            use(helper, player, A, ItemStack.EMPTY, false);
            shows(helper, A, key(Items.IRON_INGOT), "An empty hand on a locked sign");
            check(helper, stored(helper, key(Items.IRON_INGOT)), 84, "All carried iron stored");
            check(helper, player.getInventory().countItem(Items.IRON_INGOT), 2, "Iron left in the off hand");
            check(helper, player.getInventory().countItem(Items.GOLD_INGOT), 5, "Gold left on the player");
            // Any held item goes in without changing the sign; a wrench stays in hand.
            use(helper, player, A, new ItemStack(Items.DIAMOND, 7), false);
            shows(helper, A, key(Items.IRON_INGOT), "Another item on a locked sign");
            check(helper, stored(helper, key(Items.DIAMOND)), 7, "Diamonds stored");
            use(helper, player, A, AEItems.CERTUS_QUARTZ_WRENCH.stack(), false);
            helper.assertTrue(!player.getMainHandItem().isEmpty(), "A wrench should stay in hand on a locked sign");
            shows(helper, A, key(Items.IRON_INGOT), "A wrench on a locked sign");
            leftClick(helper, player, A, Direction.NORTH, true);
            check(helper, stored(helper, key(Items.IRON_INGOT)), 83, "A locked sign still gives items out");
            // A locked empty sign takes items but shows none.
            // Vanilla skips a block's sneak click while either hand holds something, so an item in the off hand keeps a sign
            // from locking, an AE2 monitor as well.
            use(helper, player, B, ItemStack.EMPTY, true);
            helper.assertTrue(!sign(helper, B).isLocked(), "A sneaking click with an item in the off hand should skip the sign");
            player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            use(helper, player, B, ItemStack.EMPTY, true);
            helper.assertTrue(sign(helper, B).isLocked(), "Two empty hands should lock an empty sign");
            use(helper, player, B, new ItemStack(Items.EMERALD, 4), false);
            shows(helper, B, null, "An item on a locked empty sign");
            check(helper, stored(helper, key(Items.EMERALD)), 4, "Emeralds stored");
            use(helper, player, A, ItemStack.EMPTY, true);
            helper.assertTrue(!sign(helper, A).isLocked(), "A second sneaking empty hand should unlock the sign");
            use(helper, player, A, ItemStack.EMPTY, false);
            shows(helper, A, null, "Clearing after unlocking");
        });
        helper.runAfterDelay(80, () -> {
            check(helper, sign(helper, A).getScreenWidth(), 3, "A cleared sign and a locked empty one belong to the screen");
            helper.assertTrue(sign(helper, B).isLocked() && !sign(helper, A).isLocked() && !sign(helper, C).isLocked(), "Only the middle sign is locked");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void saveAndLoad(GameTestHelper helper) {
        build(helper, true);
        helper.runAfterDelay(40, () -> {
            ServerPlayer player = player(helper, GameType.SURVIVAL);
            use(helper, player, A, new ItemStack(Items.IRON_INGOT), false);
            use(helper, player, A, ItemStack.EMPTY, true);
            HoloSignBlockEntity be = sign(helper, A);
            var registries = helper.getLevel().registryAccess();
            CompoundTag saved = be.saveWithFullMetadata(registries);
            HoloSignBlockEntity copy = load(helper, be, saved);
            helper.assertTrue(copy.isLocked() && key(Items.IRON_INGOT).equals(copy.getKey()), "A locked sign should load locked with its item");
            HoloSignBlockEntity client = load(helper, be, be.getUpdateTag(registries));
            helper.assertTrue(client.isLocked() && client.isOnline(), "Players should be sent the lock and the online state");
            // A sign saved before locks existed.
            saved.remove("Locked");
            saved.remove("Online");
            saved.remove("CanCraft");
            HoloSignBlockEntity old = load(helper, be, saved);
            helper.assertTrue(!old.isLocked() && key(Items.IRON_INGOT).equals(old.getKey()), "An old sign should load unlocked with its item");
            // A Memory Card copies neither the item nor the lock, as on AE2 monitors.
            ItemStack card = AEItems.MEMORY_CARD.stack();
            player.setShiftKeyDown(true);
            MemoryCards.use(helper.getLevel(), helper.absolutePos(A), player, card);
            player.setShiftKeyDown(false);
            MemoryCards.use(helper.getLevel(), helper.absolutePos(C), player, card);
            helper.assertTrue(sign(helper, C).getKey() == null && !sign(helper, C).isLocked(), "A Memory Card should not copy the item or the lock");
            helper.succeed();
        });
    }

    private static HoloSignBlockEntity load(GameTestHelper helper, HoloSignBlockEntity from, CompoundTag tag) {
        HoloSignBlockEntity copy = new HoloSignBlockEntity(from.getBlockPos(), from.getBlockState());
        copy.loadWithComponents(tag, helper.getLevel().registryAccess());
        return copy;
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void offlineSignIgnoresClicks(GameTestHelper helper) {
        build(helper, false);
        helper.runAfterDelay(40, () -> {
            ServerPlayer player = player(helper, GameType.SURVIVAL);
            use(helper, player, A, new ItemStack(Items.IRON_INGOT, 5), false);
            shows(helper, A, null, "A click without power");
            check(helper, player.getMainHandItem().getCount(), 5, "Iron in hand");
            use(helper, player, A, ItemStack.EMPTY, true);
            helper.assertTrue(!sign(helper, A).isLocked() && !sign(helper, A).isOnline(), "A sign without power should not lock");
            helper.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void craftableItemReadsCraft(GameTestHelper helper) {
        build(helper, true);
        BlockPos pProvider = new BlockPos(6, 3, 2);
        helper.setBlock(pProvider, AEBlocks.PATTERN_PROVIDER.block().defaultBlockState());
        helper.runAfterDelay(20, () -> {
            var details = HardlightTestCompat.planksPattern(helper.getLevel(), "spruce_planks", Items.SPRUCE_LOG, Items.SPRUCE_PLANKS);
            helper.assertTrue(details != null, "Spruce planks pattern should decode");
            PatternProviderBlockEntity provider = ((PatternProviderBlockEntity) helper.getBlockEntity(pProvider));
            provider.getLogic().getPatternInv().addItems(details.getDefinition().toStack());
        });
        helper.runAfterDelay(60, () -> use(helper, player(helper, GameType.SURVIVAL), A, new ItemStack(Items.SPRUCE_PLANKS, 2), false));
        helper.runAfterDelay(90, () -> {
            HoloSignBlockEntity be = sign(helper, A);
            helper.assertTrue(be.canCraft() && be.getAmount() == 0, "An empty stock the network can craft should read Craft");
            ServerPlayer player = player(helper, GameType.SURVIVAL);
            leftClick(helper, player, A, Direction.NORTH, false);
            check(helper, player.getInventory().countItem(Items.SPRUCE_PLANKS), 0, "Planks handed out with none in stock");
            // With planks in stock the same click hands them out.
            use(helper, player, A, new ItemStack(Items.SPRUCE_PLANKS, 2), false);
        });
        helper.runAfterDelay(100, () -> {
            check(helper, sign(helper, A).getAmount(), 2, "Planks on the sign");
            ServerPlayer player = player(helper, GameType.SURVIVAL);
            leftClick(helper, player, A, Direction.NORTH, false);
            check(helper, player.getInventory().countItem(Items.SPRUCE_PLANKS), 2, "Planks taken from stock");
            helper.succeed();
        });
    }
}
