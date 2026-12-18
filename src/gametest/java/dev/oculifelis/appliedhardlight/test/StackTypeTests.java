package dev.oculifelis.appliedhardlight.test;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.compat.KeyDisplay;
import dev.oculifelis.appliedhardlight.network.AHNetwork;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Every ME stack type in the showpieces: items, fluids and any add-on's own type. */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class StackTypeTests {

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void keyDisplayRoundTripsAnyStackType(GameTestHelper helper) {
        AEKey water = AEFluidKey.of(Fluids.WATER);
        ItemStack shown = KeyDisplay.displayStack(water);
        helper.assertTrue(!shown.isEmpty() && !shown.is(Items.WATER_BUCKET), "A fluid should ride in a wrapped display stack");
        helper.assertTrue(water.equals(KeyDisplay.keyOf(shown)) && water.equals(KeyDisplay.wrappedKey(shown)),
                "The wrapped display stack should give back the water key");
        ItemStack diamond = KeyDisplay.displayStack(AEItemKey.of(Items.DIAMOND));
        helper.assertTrue(diamond.is(Items.DIAMOND) && KeyDisplay.wrappedKey(diamond) == null,
                "An item key should display as the item itself");
        helper.assertTrue(KeyDisplay.displayStack(null).isEmpty() && KeyDisplay.keyOf(ItemStack.EMPTY) == null,
                "No key should give an empty display stack");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void beamPulseCarriesAnyStackType(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        AHNetwork.BeamPacketPulse pulse = new AHNetwork.BeamPacketPulse(new BlockPos(1, 2, 3),
                KeyDisplay.displayStack(AEFluidKey.of(Fluids.LAVA)));
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        AHNetwork.BeamPacketPulse.STREAM_CODEC.encode(buf, pulse);
        AHNetwork.BeamPacketPulse got = AHNetwork.BeamPacketPulse.STREAM_CODEC.decode(buf);
        buf.release();
        helper.assertTrue(got.emitterPos().equals(pulse.emitterPos())
                        && AEFluidKey.of(Fluids.LAVA).equals(KeyDisplay.keyOf(got.visualStack())),
                "A lava packet should reach the client as lava, got " + got.visualStack());
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void holoCorePrintsAndCancelsFluidJob(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        HoloCoreBlockEntity core = helper.getBlockEntity(pCore);
        AEKey lava = AEFluidKey.of(Fluids.LAVA);
        AppliedHardlightGameTests.StubCpu other = new AppliedHardlightGameTests.StubCpu(AEFluidKey.of(Fluids.WATER));
        AppliedHardlightGameTests.StubCpu shown = new AppliedHardlightGameTests.StubCpu(lava);

        core.showJob(other, KeyDisplay.displayStack(lava), 0.5f);
        helper.assertTrue(lava.equals(KeyDisplay.keyOf(core.getActiveOutput())), "The Holo-Core should print the lava job");
        helper.assertFalse(core.cancelShownJob(), "A CPU making water must not be cancelled for a lava print");
        core.showJob(shown, KeyDisplay.displayStack(lava), 0.5f);
        helper.assertTrue(core.cancelShownJob() && shown.cancelled, "The shown fluid job should be cancelled");
        helper.assertTrue(core.getActiveOutput().isEmpty() && !other.cancelled, "Only the shown fluid job may be cancelled");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void holoPedestalShowsAnyStackType(GameTestHelper helper) {
        BlockPos pPed = new BlockPos(2, 2, 2);
        helper.setBlock(pPed, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        HoloPedestalBlockEntity ped = helper.getBlockEntity(pPed);
        AEKey lava = AEFluidKey.of(Fluids.LAVA);
        helper.assertTrue(lava.equals(HoloPedestalBlockEntity.containedKey(new ItemStack(Items.LAVA_BUCKET))),
                "A lava bucket should be read as the lava it holds");
        helper.assertTrue(HoloPedestalBlockEntity.containedKey(new ItemStack(Items.BUCKET)) == null
                        && HoloPedestalBlockEntity.containedKey(new ItemStack(Items.DIAMOND)) == null,
                "An empty bucket or a plain item holds no stack");
        ped.setDisplayKeyDirect(lava);
        helper.assertTrue(lava.equals(ped.getConfiguredKey()) && ped.getDisplayItem().isEmpty()
                && ped.getDisplayFluid() == Fluids.LAVA, "The pedestal should show lava");

        // The shown stack survives a save and load, and a 1.0.x save with only a fluid id still loads.
        var registries = helper.getLevel().registryAccess();
        CompoundTag saved = ped.saveWithoutMetadata(registries);
        ped.setDisplayItemDirect(new ItemStack(Items.EMERALD));
        ped.loadWithComponents(saved, registries);
        helper.assertTrue(lava.equals(ped.getDisplayKey()), "The lava display should load back, got " + ped.getDisplayKey());
        CompoundTag old = ped.saveWithoutMetadata(registries);
        old.remove("DisplayKey");
        old.putString("DisplayFluid", "minecraft:water");
        ped.loadWithComponents(old, registries);
        helper.assertTrue(ped.getDisplayFluid() == Fluids.WATER, "An old fluid save should load as water");

        ped.setDisplayKeyDirect(AEItemKey.of(Items.EMERALD));
        helper.assertTrue(ped.getDisplayItem().is(Items.EMERALD) && ped.getDisplayKey() == null,
                "An item key should show as the item");
        helper.succeed();
    }
}
