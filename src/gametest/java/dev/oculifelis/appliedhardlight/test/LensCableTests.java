package dev.oculifelis.appliedhardlight.test;

import appeng.api.parts.PartHelper;
import appeng.api.util.AECableType;
import appeng.api.util.AEColor;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEParts;
import appeng.core.definitions.ColoredItemDefinition;
import appeng.items.parts.ColoredPartItem;
import dev.oculifelis.appliedhardlight.block.FluxConduitLensBlock;
import dev.oculifelis.appliedhardlight.block.entity.FluxConduitLensBlockEntity;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Flux Conduit Lens shows a piece of glass cable on the sides that are connected, and on no others. */
@GameTestHolder("appliedhardlight_test")
@PrefixGameTestTemplate(false)
public class LensCableTests {
    private static final BlockPos LENS = new BlockPos(3, 2, 3);

    private static void cable(GameTestHelper helper, Direction side, AEColor color) {
        cable(helper, side, AEParts.GLASS_CABLE, color);
    }

    private static void cable(GameTestHelper helper, Direction side, ColoredItemDefinition<? extends ColoredPartItem<?>> kind, AEColor color) {
        PartHelper.setPart(helper.getLevel(), helper.absolutePos(LENS.relative(side)), null, null, kind.item(color));
    }

    private static FluxConduitLensBlockEntity lens(GameTestHelper helper) {
        return (FluxConduitLensBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(LENS));
    }

    private static void shows(GameTestHelper helper, String when, Direction... wanted) {
        BlockState state = helper.getBlockState(LENS);
        Set<Direction> shown = EnumSet.noneOf(Direction.class);
        for (Direction side : Direction.values()) if (state.getValue(FluxConduitLensBlock.CONNECTED.get(side))) shown.add(side);
        Set<Direction> sides = EnumSet.noneOf(Direction.class);
        sides.addAll(List.of(wanted));
        helper.assertTrue(shown.equals(sides), when + " the lens should show cable on " + sides + ", got " + shown);
        helper.assertTrue(state.getValue(FluxConduitLensBlock.AXIS) == Direction.Axis.X, when + " the lens turned");
        helper.assertTrue(lens(helper).getMainNode().getNode().getConnectedSides().equals(sides), when + " AE2 connects other sides");
    }

    /** Cables come and go, in more than one color, next to a plain block and next to an AE2 machine. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void lensShowsConnectedCables(GameTestHelper helper) {
        helper.setBlock(LENS, AHBlocks.FLUX_CONDUIT_LENS.get().defaultBlockState().setValue(FluxConduitLensBlock.AXIS, Direction.Axis.X));
        helper.setBlock(LENS.north(), Blocks.STONE.defaultBlockState());
        FluxConduitLensBlockEntity first = lens(helper);
        helper.runAfterDelay(10, () -> {
            shows(helper, "Alone,");
            cable(helper, Direction.EAST, AEColor.TRANSPARENT);
            cable(helper, Direction.UP, AEColor.RED);
        });
        helper.runAfterDelay(20, () -> {
            shows(helper, "With two cables,", Direction.EAST, Direction.UP);
            helper.setBlock(LENS.east(), Blocks.AIR.defaultBlockState());
            cable(helper, Direction.WEST, AEColor.BLUE);
            helper.setBlock(LENS.south(), AEBlocks.ENERGY_ACCEPTOR.block().defaultBlockState());
        });
        helper.runAfterDelay(30, () -> {
            shows(helper, "After one cable moved,", Direction.UP, Direction.WEST, Direction.SOUTH);
            // A cable anchor closes that side of the cable, and AE2 drops the connection
            PartHelper.setPart(helper.getLevel(), helper.absolutePos(LENS.west()), Direction.EAST, null, AEParts.CABLE_ANCHOR.asItem());
        });
        helper.runAfterDelay(40, () -> {
            shows(helper, "With a cable anchor in the way,", Direction.UP, Direction.SOUTH);
            helper.assertTrue(lens(helper) == first, "The lens was replaced instead of updated");
            helper.assertTrue(first.getMainNode().getNode().getGrid().size() == 3, "The lens should join the cable and the energy acceptor in one network");
            // The same block with bare sides, as a command or a turned block would leave it
            helper.setBlock(LENS, AHBlocks.FLUX_CONDUIT_LENS.get().defaultBlockState().setValue(FluxConduitLensBlock.AXIS, Direction.Axis.X));
        });
        helper.runAfterDelay(50, () -> {
            shows(helper, "Set again in place,", Direction.UP, Direction.SOUTH);
            helper.succeed();
        });
    }

    /** Every kind of cable joins the lens, and the lens never makes AE2 draw one of them thinner. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void lensJoinsEveryKindOfCable(GameTestHelper helper) {
        helper.setBlock(LENS, AHBlocks.FLUX_CONDUIT_LENS.get().defaultBlockState().setValue(FluxConduitLensBlock.AXIS, Direction.Axis.X));
        cable(helper, Direction.EAST, AEParts.COVERED_CABLE, AEColor.LIME);
        cable(helper, Direction.WEST, AEParts.SMART_CABLE, AEColor.TRANSPARENT);
        cable(helper, Direction.UP, AEParts.COVERED_DENSE_CABLE, AEColor.RED);
        cable(helper, Direction.SOUTH, AEParts.SMART_DENSE_CABLE, AEColor.BLUE);
        helper.runAfterDelay(10, () -> {
            shows(helper, "With four kinds of cable,", Direction.EAST, Direction.WEST, Direction.UP, Direction.SOUTH);
            for (Direction side : Direction.values()) {
                for (AECableType kind : AECableType.values()) {
                    helper.assertTrue(AECableType.min(kind, lens(helper).getCableConnectionType(side)) == kind, "The lens narrows " + kind);
                }
            }
            // Another cable in the same place
            cable(helper, Direction.EAST, AEParts.SMART_DENSE_CABLE, AEColor.ORANGE);
        });
        helper.runAfterDelay(20, () -> {
            shows(helper, "After a swap,", Direction.EAST, Direction.WEST, Direction.UP, Direction.SOUTH);
            helper.succeed();
        });
    }

    /** A lens saved before it had these pieces knows only its axis. It keeps that and finds its cables by itself. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void savedLensFindsItsCables(GameTestHelper helper) {
        CompoundTag saved = new CompoundTag();
        saved.putString("Name", "appliedhardlight:flux_conduit_lens");
        CompoundTag axis = new CompoundTag();
        axis.putString("axis", "x");
        saved.put("Properties", axis);
        BlockState old = BlockState.CODEC.parse(NbtOps.INSTANCE, saved).result().orElseThrow();
        cable(helper, Direction.EAST, AEColor.TRANSPARENT);
        // One side is saved as connected although nothing is there any more
        helper.setBlock(LENS, old.setValue(FluxConduitLensBlock.CONNECTED.get(Direction.DOWN), true));
        helper.runAfterDelay(10, () -> {
            shows(helper, "Loaded from an old world,", Direction.EAST);
            helper.succeed();
        });
    }
}
