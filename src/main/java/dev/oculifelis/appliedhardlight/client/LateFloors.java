package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Floors of painted bridges in the plain look. They are one even tint with no bright lines, so water behind them would
 * wash the color out. They are drawn twice: with the projector, and here after water, ice and stained glass. Where those
 * are in front of the floor, marked passes add its color back. Fabulous graphics draws the floor once, here, into the
 * picture of the water. The rims are drawn with the projector only.
 */
public final class LateFloors {
    private record Floor(List<BridgeTiles.Tile> tiles, BridgeTiles.Skin skin, double loopTime, Direction lens) {}

    private static final Map<BlockPos, Floor> FLOORS = new HashMap<>();

    /** Vertex color of each of the two draws. The floor's alpha is about 0.3, and two layers at this share of it add up to one full layer. */
    public static final int HALF = 0x8BFFFFFF;
    /** Its alpha is what the floor leaves of the picture behind it, seen through water or glass. */
    private static final int KEEP = 0xB3FFFFFF;

    /** The marks of this frame are in the picture. */
    private static boolean marked;

    private LateFloors() {}

    /** Whether the floor is also drawn with the projector. */
    public static boolean drawnEarly() {
        return !Minecraft.useShaderTransparency();
    }

    /** Keeps a floor for this frame. A shader pack's shadow pass asks a second time, which changes nothing. */
    public static void add(BlockPos projector, List<BridgeTiles.Tile> tiles, BridgeTiles.Skin skin, double loopTime, Direction lens) {
        FLOORS.put(projector.immutable(), new Floor(tiles, skin, loopTime, lens));
    }

    /** Before water, after the depth of every line, so lines in front of a floor count as solid. */
    public static void mark(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam) {
        marked = drawnEarly() && !TileLight.shaderPackOn(); // a shader pack keeps its own data in the alpha
        if (!marked) return;
        buf.endLastBatch();
        all(pose, buf, cam, s -> TileLight.CLEAR, BridgeTiles.WHITE);
        all(pose, buf, cam, s -> TileLight.IN_SIGHT, BridgeTiles.WHITE);
        VertexConsumer lens = buf.getBuffer(TileLight.LENS);
        FLOORS.forEach((pos, f) -> {
            pose.pushPose();
            pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            BridgeTiles.lens(pose.last(), lens, f.lens());
            pose.popPose();
        });
        buf.endBatch(TileLight.LENS);
    }

    /** After water, ice and stained glass. */
    public static void render(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam) {
        if (!drawnEarly()) {
            all(pose, buf, cam, s -> TileLight.fieldOverWater(s.floor()), BridgeTiles.WHITE);
        } else {
            all(pose, buf, cam, s -> TileLight.field(s.floor()), HALF);
            if (marked) {
                for (int i = 0; i < 8; i++) all(pose, buf, cam, s -> TileLight.SHARPEN, BridgeTiles.WHITE);
                all(pose, buf, cam, s -> TileLight.WEAKEN, KEEP);
                all(pose, buf, cam, s -> TileLight.behind(s.floor()), BridgeTiles.WHITE);
                all(pose, buf, cam, s -> TileLight.CLEAR, BridgeTiles.WHITE);
            }
        }
        marked = false;
        FLOORS.clear();
    }

    /** One pass over every floor, those without a projector too. */
    private static void all(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam, Function<BridgeTiles.Skin, RenderType> pass, int color) {
        OrphanTiles.floors(pose, buf, cam, pass, color);
        for (var e : FLOORS.entrySet()) {
            BlockPos pos = e.getKey();
            Floor f = e.getValue();
            RenderType type = pass.apply(f.skin());
            pose.pushPose();
            pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            BridgeTiles.drawFloors(pose.last(), buf.getBuffer(type), f.tiles(), f.skin(), f.loopTime(),
                    cam.x - pos.getX(), cam.y - pos.getY(), cam.z - pos.getZ(), color);
            pose.popPose();
            buf.endBatch(type);
        }
    }
}
