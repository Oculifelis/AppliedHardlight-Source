package dev.oculifelis.appliedhardlight.test;

import appeng.api.upgrades.IUpgradeableObject;
import appeng.core.definitions.AEItems;
import com.mojang.authlib.GameProfile;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.MEStorage;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import dev.oculifelis.appliedhardlight.block.HoloSignBlock;
import dev.oculifelis.appliedhardlight.block.entity.HoloSignBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A land claim says no to a click by refusing the click event. The machine then stays as it was, whatever is in hand. */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class ClaimTests {
    private static final BlockPos CORE = new BlockPos(2, 2, 2);
    private static final BlockPos PROJECTOR = new BlockPos(5, 2, 2);

    private static ServerPlayer visitor(GameTestHelper helper) {
        ServerPlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "claim_test"));
        BlockPos at = helper.absolutePos(new BlockPos(3, 2, 4));
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        p.getInventory().clearContent();
        return p;
    }

    private static CompoundTag saved(GameTestHelper helper, BlockPos at) {
        BlockEntity be = helper.getLevel().getBlockEntity(helper.absolutePos(at));
        return be == null ? new CompoundTag() : be.saveWithoutMetadata(helper.getLevel().registryAccess());
    }

    private static PlayerInteractEvent.RightClickBlock click(GameTestHelper helper, ServerPlayer player, BlockPos at, ItemStack held, boolean sneak) {
        player.getInventory().clearContent();
        player.setShiftKeyDown(sneak);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(at);
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        NeoForge.EVENT_BUS.post(event);
        return event;
    }

    private static int count(Inventory inventory, ItemStack what) {
        int n = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (ItemStack.isSameItem(inventory.getItem(i), what)) n += inventory.getItem(i).getCount();
        }
        return n;
    }

    /** A Holo-Core with four cards and six diamonds waiting for room, and a Bridge Projector with two cards. */
    private static void machines(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        helper.setBlock(CORE, AHBlocks.HOLO_CORE.get().defaultBlockState());
        helper.setBlock(PROJECTOR, AHBlocks.BRIDGE_PROJECTOR.get().defaultBlockState());
        CompoundTag tag = saved(helper, CORE);
        ListTag held = new ListTag();
        held.add(new ItemStack(Items.DIAMOND, 6).save(level.registryAccess()));
        tag.put("HeldOutputs", held);
        level.getBlockEntity(helper.absolutePos(CORE)).loadWithComponents(tag, level.registryAccess());
        ((IUpgradeableObject) level.getBlockEntity(helper.absolutePos(CORE))).getUpgrades().addItems(AEItems.SPEED_CARD.stack(4));
        ((IUpgradeableObject) level.getBlockEntity(helper.absolutePos(PROJECTOR))).getUpgrades().addItems(AEItems.CAPACITY_CARD.stack(2));
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void refusedClicksLeaveMachinesAlone(GameTestHelper helper) {
        machines(helper);
        ServerPlayer player = visitor(helper);
        List<BlockPos> all = List.of(CORE, PROJECTOR);
        for (EventPriority priority : List.of(EventPriority.HIGH, EventPriority.NORMAL)) {
            for (boolean cancel : new boolean[]{true, false}) {
                // One kind of claim cancels the click, another only says the block may not be used.
                Consumer<PlayerInteractEvent.RightClickBlock> claim = e -> {
                    if (e.getEntity() != player) return;
                    if (cancel) {
                        e.setCanceled(true);
                        e.setCancellationResult(InteractionResult.FAIL);
                    } else {
                        e.setUseBlock(TriState.FALSE);
                    }
                };
                NeoForge.EVENT_BUS.addListener(priority, false, PlayerInteractEvent.RightClickBlock.class, claim);
                try {
                    for (BlockPos at : all) {
                        for (boolean sneak : new boolean[]{true, false}) {
                            for (ItemStack held : List.of(AEItems.CERTUS_QUARTZ_WRENCH.stack(), AEItems.MEMORY_CARD.stack(),
                                    AEItems.SPEED_CARD.stack(), AEItems.CAPACITY_CARD.stack())) {
                                String what = held.getItem() + (sneak ? " (sneaking)" : "") + " refused at " + priority;
                                BlockState state = helper.getBlockState(at);
                                CompoundTag before = saved(helper, at);
                                ItemStack handBefore = held.copy();
                                var event = click(helper, player, at, held, sneak);
                                helper.assertTrue(event.isCanceled() == cancel, what + ": nothing else should answer the click");
                                helper.assertTrue(helper.getBlockState(at) == state, what + ": the machine should stay as it stood");
                                helper.assertTrue(saved(helper, at).equals(before), what + ": its cards and contents should stay");
                                helper.assertTrue(ItemStack.matches(player.getMainHandItem(), handBefore), what + ": the held item should not change");
                                helper.assertTrue(player.containerMenu == player.inventoryMenu, what + ": no window should open");
                                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                                helper.assertTrue(player.getInventory().isEmpty(), what + ": the player should get nothing");
                            }
                        }
                    }
                } finally {
                    NeoForge.EVENT_BUS.unregister(claim);
                }
            }
        }
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                new AABB(helper.absolutePos(CORE)).inflate(6)).isEmpty(), "Nothing should drop");
        helper.succeed();
    }

    /** The same click with nobody against it still picks the machine up, with everything in it. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void allowedWrenchTakesTheMachineAndItsContents(GameTestHelper helper) {
        machines(helper);
        ServerPlayer player = visitor(helper);
        helper.assertTrue(click(helper, player, CORE, AEItems.CERTUS_QUARTZ_WRENCH.stack(), true).isCanceled(), "The wrench should answer the click");
        helper.assertTrue(helper.getBlockState(CORE).isAir(), "The core should be picked up");
        helper.assertTrue(count(player.getInventory(), new ItemStack(AHBlocks.HOLO_CORE.get())) == 1
                && count(player.getInventory(), AEItems.SPEED_CARD.stack()) == 4
                && count(player.getInventory(), new ItemStack(Items.DIAMOND)) == 6, "The player should hold the core, its cards and its items once");
        click(helper, player, PROJECTOR, AEItems.CERTUS_QUARTZ_WRENCH.stack(), true);
        helper.assertTrue(helper.getBlockState(PROJECTOR).isAir() && count(player.getInventory(), AEItems.CAPACITY_CARD.stack()) == 2,
                "The projector should be picked up with its cards");
        helper.succeed();
    }

    /** A left-click on a Holo Sign in a claim takes nothing out of the network; without the claim the same click does. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void refusedSignClickTakesNothing(GameTestHelper helper) {
        BlockPos pChest = new BlockPos(2, 2, 2), pSign = new BlockPos(3, 2, 2);
        helper.setBlock(new BlockPos(1, 2, 2), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pChest, AEBlocks.ME_CHEST.block().defaultBlockState());
        helper.setBlock(pSign, AHBlocks.HOLO_SIGN.get().defaultBlockState().setValue(HoloSignBlock.FACING, Direction.NORTH));
        helper.runAfterDelay(5, () -> ((MEChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pChest))).setCell(AEItems.ITEM_CELL_1K.stack()));
        helper.runAfterDelay(50, () -> {
            HoloSignBlockEntity sign = (HoloSignBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pSign));
            AEItemKey diamond = AEItemKey.of(Items.DIAMOND);
            MEStorage storage = sign.getMainNode().getGrid().getStorageService().getInventory();
            helper.assertTrue(storage.insert(diamond, 10, Actionable.MODULATE, IActionSource.empty()) == 10, "The chest should store the diamonds");
            sign.setKey(diamond);
            ServerPlayer player = visitor(helper);
            for (EventPriority priority : List.of(EventPriority.HIGH, EventPriority.NORMAL)) {
                for (boolean cancel : new boolean[]{true, false}) {
                    Consumer<PlayerInteractEvent.LeftClickBlock> claim = e -> {
                        if (e.getEntity() != player) return;
                        if (cancel) e.setCanceled(true);
                        else e.setUseBlock(TriState.FALSE);
                    };
                    NeoForge.EVENT_BUS.addListener(priority, false, PlayerInteractEvent.LeftClickBlock.class, claim);
                    try {
                        for (boolean sneak : new boolean[]{true, false}) {
                            leftClick(helper, player, pSign, sneak);
                            helper.assertTrue(player.getInventory().isEmpty() && storage.getAvailableStacks().get(diamond) == 10,
                                    "A sign click refused at " + priority + (cancel ? " (canceled)" : " (no block use)") + " should take nothing");
                        }
                    } finally {
                        NeoForge.EVENT_BUS.unregister(claim);
                    }
                }
            }
            leftClick(helper, player, pSign, false);
            helper.assertTrue(count(player.getInventory(), new ItemStack(Items.DIAMOND)) == 10 && storage.getAvailableStacks().get(diamond) == 0,
                    "With nobody against it the click should take the diamonds");
            helper.succeed();
        });
    }

    private static void leftClick(GameTestHelper helper, ServerPlayer player, BlockPos at, boolean sneak) {
        player.setShiftKeyDown(sneak);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.LeftClickBlock(player, helper.absolutePos(at), Direction.NORTH,
                PlayerInteractEvent.LeftClickBlock.Action.START));
        player.setShiftKeyDown(false);
    }
}
