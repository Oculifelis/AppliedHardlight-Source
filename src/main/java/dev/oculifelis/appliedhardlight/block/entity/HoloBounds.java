package dev.oculifelis.appliedhardlight.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;

/**
 * Where the holograms draw and the boxes the game checks before drawing them. The renderers use these numbers, so a
 * hologram that grows past its box fails the server test instead of vanishing at the edge of the screen.
 */
public final class HoloBounds {
    /** Hovering displays move this far up and down. */
    public static final double BOB = 0.04;

    public static final int MAX_MAP_RADIUS = 48;
    public static final float MAX_MAP_ZOOM = 2.0f;
    public static final double MAP_SCALE = 1.0 / 28.0;
    public static final double MAP_Y = 1.06;
    public static final double MAP_HEADER_Y = 1.66;
    public static final float MAP_HEADER_SCALE = 0.013f;

    public static final double MAX_PEDESTAL_TEXT = 2.0;
    public static final double PEDESTAL_LABEL_Y = 1.72;
    public static final float PEDESTAL_LABEL_SCALE = 0.018f;

    /** How far the edge of a flying pixel gets from the middle of the lens: 16.1 pixels, and 0.6 for half its size. */
    public static final double LENS_PIXEL_REACH = 16.7 / 16.0;

    public static final double MIRROR_RING_Y = 1.0425;
    public static final double MIRROR_RING = 0.30;

    private HoloBounds() {}

    /** Half the size of one node on the map. */
    public static double mapNodeHalf(double scale) {
        return Math.max(0.6 / 16.0, scale * 0.44);
    }

    /** The map and its header float above the table. The widest case is the largest scan radius at 2.0x zoom. */
    public static AABB holotable(BlockPos pos) {
        return new AABB(pos).inflate(4.0);
    }

    /** The item and the stock label float above the block. A long label at the largest text size reaches well to the sides. */
    public static AABB pedestal(BlockPos pos) {
        return new AABB(pos).inflate(1.5, 1.0, 1.5);
    }

    /** The pixels of the pulse fly past the block. */
    public static AABB lens(BlockPos pos) {
        return new AABB(pos).inflate(0.6);
    }

    /** The optional ring floats above the mirror. */
    public static AABB mirror(BlockPos pos) {
        return new AABB(pos).inflate(0.5);
    }
}
