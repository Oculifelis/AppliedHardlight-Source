package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Floors of painted bridges in the plain look. They are one even tint with no bright lines, so water behind them would
 * wash the color out. They are drawn twice: with the projector, before water, ice and stained glass, and here after them.
 * Where those are in front of a floor, the passes of {@link FillMarks} add its color back. The rims are drawn with the
 * projector only.
 */
public final class LateFloors {
    private record Floor(List<BridgeTiles.Tile> tiles, BridgeTiles.Skin skin, double loopTime, Direction lens) {}

    private static final Map<BlockPos, Floor> FLOORS = new HashMap<>();

    /** Vertex color of each of the two draws. The floor's alpha is about 0.3, and two layers at this share of it add up to one full layer. */
    public static final int HALF = 0x8BFFFFFF;

    /** Whether {@link #mark} ran this frame. */
    private static boolean marked;

    private LateFloors() {}

    /** Whether the floor is also drawn with the projector. Fabulous graphics draws it once, after water, into the water's own picture. */
    public static boolean drawnEarly() {
        return !Minecraft.useShaderTransparency();
    }

    /** Keeps a floor for this frame. A shader pack's shadow pass asks a second time, which changes nothing. */
    public static void add(BlockPos projector, List<BridgeTiles.Tile> tiles, BridgeTiles.Skin skin, double loopTime, Direction lens) {
        FLOORS.put(projector.immutable(), new Floor(tiles, skin, loopTime, lens));
    }

    /** Marks which floors are in sight. Runs before water, ice and stained glass. */
    public static void mark(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam) {
        marked = (!FLOORS.isEmpty() || OrphanTiles.any()) && FillMarks.usable();
        if (!marked) return;
        buf.endLastBatch(); // lines still waiting to be drawn count as solid too
        every(FillMarks.CLEAR, pose, cam, BridgeTiles.WHITE);
        every(FillMarks.IN_SIGHT, pose, cam, BridgeTiles.WHITE);
        FillMarks.LENS.draw(FillMarks.BLANK, vc -> FLOORS.forEach((pos, f) -> {
            pose.pushPose();
            pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            BridgeTiles.lens(pose.last(), vc, f.lens());
            pose.popPose();
        }));
    }

    public static void render(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam) {
        for (var e : FLOORS.entrySet()) {
            RenderType type = lateType(e.getValue().skin());
            draw(pose, buf.getBuffer(type), e.getKey(), e.getValue(), cam, lateColor());
            buf.endBatch(type);
        }
        if (marked) {
            for (int i = 0; i < 8; i++) every(FillMarks.SHARPEN, pose, cam, BridgeTiles.WHITE);
            every(FillMarks.WEAKEN, pose, cam, FillMarks.KEEP);
            for (var e : FLOORS.entrySet()) {
                FillMarks.BEHIND.draw(e.getValue().skin().floor(), vc -> draw(pose, vc, e.getKey(), e.getValue(), cam, BridgeTiles.WHITE));
            }
            BridgeTiles.Skin orphans = OrphanTiles.floorSkin();
            if (orphans != null) FillMarks.BEHIND.draw(orphans.floor(), vc -> OrphanTiles.drawFloors(pose, vc, cam, BridgeTiles.WHITE));
            every(FillMarks.CLEAR, pose, cam, BridgeTiles.WHITE);
            marked = false;
        }
        FLOORS.clear();
    }

    /** What the floors are drawn with after water. */
    static RenderType lateType(BridgeTiles.Skin skin) {
        return drawnEarly() ? TileLight.field(skin.floor()) : TileLight.fieldOverWater(skin.floor());
    }

    static int lateColor() {
        return drawnEarly() ? HALF : BridgeTiles.WHITE;
    }

    /** One pass over every floor. A pass has to be done with all of them before the next one starts. */
    private static void every(FillMarks pass, PoseStack pose, Vec3 cam, int color) {
        pass.draw(FillMarks.BLANK, vc -> {
            FLOORS.forEach((pos, f) -> draw(pose, vc, pos, f, cam, color));
            OrphanTiles.drawFloors(pose, vc, cam, color);
        });
    }

    private static void draw(PoseStack pose, VertexConsumer vc, BlockPos pos, Floor f, Vec3 cam, int color) {
        pose.pushPose();
        pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
        BridgeTiles.drawFloors(pose.last(), vc, f.tiles(), f.skin(), f.loopTime(),
                cam.x - pos.getX(), cam.y - pos.getY(), cam.z - pos.getZ(), color);
        pose.popPose();
    }
}
