package dev.oculifelis.appliedhardlight.gametest;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.core.definitions.AEBlocks;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HoloPedestalBlockEntity;
import dev.oculifelis.appliedhardlight.compat.AppliedThaumaturgeCompat;
import dev.oculifelis.appliedhardlight.compat.KeyDisplay;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import dev.oculifelis.appliedhardlight.data.KeyColors;
import dev.oculifelis.appliedhardlight.network.AHNetwork;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Every ME stack type in the showpieces, and the Applied Thaumaturge group (its tests run only with that mod). */
final class StackTypeTests {
    static final boolean EXPECT_COMPAT = Boolean.getBoolean("appliedhardlight.expectCompat");
    private static final int IGNIS = 0xFF5A01;

    private StackTypeTests() {}

    static void keyDisplayRoundTrips(GameTestHelper helper) {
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

    static void beamPulseCarriesAnyStackType(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        List<AHNetwork.BeamPacketPulse> sent = List.of(
                new AHNetwork.BeamPacketPulse(new BlockPos(1, 2, 3), AEFluidKey.of(Fluids.LAVA), 0x123456),
                new AHNetwork.BeamPacketPulse(new BlockPos(4, 5, 6), AEItemKey.of(Items.DIAMOND), KeyColors.NONE),
                new AHNetwork.BeamPacketPulse(new BlockPos(7, 8, 9), null, KeyColors.NONE));
        for (AHNetwork.BeamPacketPulse pulse : sent) {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
            AHNetwork.BeamPacketPulse.STREAM_CODEC.encode(buf, pulse);
            AHNetwork.BeamPacketPulse got = AHNetwork.BeamPacketPulse.STREAM_CODEC.decode(buf);
            buf.release();
            helper.assertTrue(got.equals(pulse), "Beam packet changed in transit: " + pulse + " -> " + got);
        }
        helper.succeed();
    }

    static void holoCorePrintsFluidJob(GameTestHelper helper) {
        BlockPos pCore = new BlockPos(2, 2, 2);
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        HoloCoreBlockEntity core = helper.getBlockEntity(pCore, HoloCoreBlockEntity.class);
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

    static void holoPedestalShowsAnyStackType(GameTestHelper helper) {
        BlockPos pPed = new BlockPos(2, 2, 2);
        helper.setBlock(pPed, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        HoloPedestalBlockEntity ped = helper.getBlockEntity(pPed, HoloPedestalBlockEntity.class);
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
        net.minecraft.nbt.CompoundTag saved = ped.saveWithoutMetadata(registries);
        ped.setDisplayItemDirect(new ItemStack(Items.EMERALD));
        ped.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, registries, saved));
        helper.assertTrue(lava.equals(ped.getDisplayKey()), "The lava display should load back, got " + ped.getDisplayKey());
        net.minecraft.nbt.CompoundTag old = ped.saveWithoutMetadata(registries);
        old.remove("DisplayKey");
        old.putString("DisplayFluid", "minecraft:water");
        ped.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING, registries, old));
        helper.assertTrue(ped.getDisplayFluid() == Fluids.WATER, "An old fluid save should load as water");

        ped.setDisplayKeyDirect(AEItemKey.of(Items.EMERALD));
        helper.assertTrue(ped.getDisplayItem().is(Items.EMERALD) && ped.getDisplayKey() == null,
                "An item key should show as the item");
        helper.succeed();
    }

    static void keyColorsFollowCompatGroup(GameTestHelper helper) {
        boolean on = AHFeatures.APPLIED_THAUMATURGE_COMPAT.on();
        if (EXPECT_COMPAT && !on) {
            helper.fail("The compat run needs Applied Thaumaturge loaded and appliedThaumaturgeCompat on");
            return;
        }
        int entries = KeyColors.size(AppliedThaumaturgeCompat.ESSENTIA_TYPE);
        helper.assertTrue(on ? entries >= 37 : entries == 0,
                "Essentia colors loaded=" + entries + " but applied_thaumaturge_compat=" + on);
        int ignis = KeyColors.tint(AppliedThaumaturgeCompat.ESSENTIA_TYPE, Identifier.fromNamespaceAndPath("thaumaturge", "ignis"));
        helper.assertTrue(on ? ignis == IGNIS : ignis == KeyColors.NONE, "Ignis color " + Integer.toHexString(ignis));
        helper.assertTrue(KeyColors.tint(AEItemKey.of(Items.DIAMOND)) == KeyColors.NONE
                && KeyColors.tint(AEFluidKey.of(Fluids.WATER)) == KeyColors.NONE, "Items and fluids have no key color by default");
        helper.assertTrue(AppliedThaumaturgeCompat.machinesFound() == on, "Machine lookup should run only with the group on");
        helper.succeed();
    }

    /** An Applied Thaumaturge essentia key for an aspect, built by name so this class loads without the mod. */
    private static AEKey essentia(String aspect) throws ReflectiveOperationException {
        Class<?> iAspect = Class.forName("com.leclowndu93150.thaumaturge.api.aspect.IAspect");
        Object registry = iAspect.getField("REGISTRY_KEY").get(null);
        @SuppressWarnings("unchecked")
        ResourceKey<Object> key = ResourceKey.create(
                (ResourceKey<? extends net.minecraft.core.Registry<Object>>) registry,
                Identifier.fromNamespaceAndPath("thaumaturge", aspect));
        Class<?> essentiaKey = Class.forName("com.traverse.appliedthaumaturge.me.key.EssentiaKey");
        return (AEKey) essentiaKey.getMethod("of", ResourceKey.class).invoke(null, key);
    }

    static void appliedThaumaturgeEssentiaColors(GameTestHelper helper) {
        AEKey ignis;
        AEKey aqua;
        try {
            ignis = essentia("ignis");
            aqua = essentia("aqua");
        } catch (ReflectiveOperationException e) {
            helper.fail("Could not make an essentia key: " + e);
            return;
        }
        helper.assertTrue(AppliedThaumaturgeCompat.isEssentia(ignis), "Essentia key type is " + ignis.getType().getId());
        helper.assertTrue(KeyColors.tint(ignis) == IGNIS,
                "Ignis essentia should glow #FF5A01, got " + Integer.toHexString(KeyColors.tint(ignis)) + " for id " + ignis.getId());

        BlockPos pPed = new BlockPos(2, 2, 2);
        BlockPos pLens = new BlockPos(4, 2, 2);
        helper.setBlock(pPed, AHBlocks.HOLO_PEDESTAL.get().defaultBlockState());
        helper.setBlock(pLens, AHBlocks.FLUX_CONDUIT_LENS.get().defaultBlockState());
        HoloPedestalBlockEntity ped = helper.getBlockEntity(pPed, HoloPedestalBlockEntity.class);
        ped.setDisplayKeyDirect(ignis);
        helper.assertTrue(ignis.equals(ped.getConfiguredKey()) && ped.getDisplayTint() == IGNIS,
                "The pedestal should show ignis essentia in its aspect color");
        FluxConduitLensBlockEntity lens = helper.getBlockEntity(pLens, FluxConduitLensBlockEntity.class);
        helper.assertTrue(lens.pulseColorFor(ignis) == IGNIS && lens.pulseColorFor(aqua) == KeyColors.tint(aqua),
                "The lens should pulse in the aspect color");
        helper.assertTrue(lens.pulseColorFor(AEItemKey.of(Items.DIAMOND)) == lens.getTheme().glowColor(),
                "Items keep the theme pulse");

        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        AHNetwork.BeamPacketPulse pulse = new AHNetwork.BeamPacketPulse(new BlockPos(1, 1, 1), ignis, IGNIS);
        AHNetwork.BeamPacketPulse.STREAM_CODEC.encode(buf, pulse);
        AHNetwork.BeamPacketPulse got = AHNetwork.BeamPacketPulse.STREAM_CODEC.decode(buf);
        buf.release();
        helper.assertTrue(got.equals(pulse), "Essentia beam packet changed in transit: " + got);
        helper.assertTrue(ignis.equals(KeyDisplay.keyOf(KeyDisplay.displayStack(ignis))), "Essentia should round trip as a display stack");
        helper.succeed();
    }

    static void appliedThaumaturgeHoloCoreArcs(GameTestHelper helper) {
        helper.assertTrue(AppliedThaumaturgeCompat.machinesFound(), "Arcane Assembler and Infusion Provider classes not found");
        AEKey ignis;
        AEKey aqua;
        try {
            ignis = essentia("ignis");
            aqua = essentia("aqua");
        } catch (ReflectiveOperationException e) {
            helper.fail("Could not make an essentia key: " + e);
            return;
        }
        Map<AEKey, Long> before = new HashMap<>(Map.of(ignis, 100L, aqua, 50L));
        Map<AEKey, Long> after = new HashMap<>(Map.of(ignis, 60L, aqua, 45L));
        helper.assertTrue(ignis.equals(AppliedThaumaturgeCompat.mostDrawn(before, after)), "Ignis was drawn the most");
        helper.assertTrue(AppliedThaumaturgeCompat.mostDrawn(after, before) == null, "Nothing was drawn when stock rose");

        BlockPos pCell = new BlockPos(1, 2, 1);
        BlockPos pCore = new BlockPos(2, 2, 1);
        BlockPos pAsm = new BlockPos(3, 2, 1);
        BlockPos pProv = new BlockPos(4, 2, 1);
        helper.setBlock(pCell, AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        helper.setBlock(pCore, AHBlocks.HOLO_CORE.get().defaultBlockState());
        var asmBlock = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("appliedthaumaturge", "arcane_assembler"));
        var provBlock = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("appliedthaumaturge", "infusion_provider"));
        helper.setBlock(pAsm, asmBlock.defaultBlockState());
        helper.setBlock(pProv, provBlock.defaultBlockState());

        helper.runAfterDelay(20, () -> {
            HoloCoreBlockEntity core = helper.getBlockEntity(pCore, HoloCoreBlockEntity.class);
            var grid = core.getMainNode().getGrid();
            helper.assertTrue(grid != null, "The Holo-Core should be on a grid");
            List<BlockPos> arcs = new ArrayList<>();
            List<Integer> colors = new ArrayList<>();
            // An idle assembler sends no arc; a provider arcs only while essentia is drawn.
            AppliedThaumaturgeCompat.addArcs(grid, helper.getLevel(), helper.absolutePos(pCore), null, arcs, colors, 12);
            helper.assertTrue(arcs.isEmpty(), "Idle machines should send no arcs, got " + arcs);
            AppliedThaumaturgeCompat.addArcs(grid, helper.getLevel(), helper.absolutePos(pCore), ignis, arcs, colors, 12);
            helper.assertTrue(arcs.contains(helper.absolutePos(pProv)) && colors.contains(IGNIS),
                    "A provider on the grid should arc in the drawn aspect color while essentia is drawn; arcs=" + arcs
                            + " machines=" + grid.getMachineClasses());
            helper.succeed();
        });
    }
}
