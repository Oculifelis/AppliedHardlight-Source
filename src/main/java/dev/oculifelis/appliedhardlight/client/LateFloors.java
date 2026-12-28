package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Floors of painted bridges in the plain look. They are one even tint with no bright lines, so water behind them would
 * wash the color out. They are drawn twice: with the projector, which keeps them in sight through stained glass and
 * from under water, and here after water. The rims are drawn with the projector only.
 */
public final class LateFloors {
    private record Floor(List<BridgeTiles.Tile> tiles, BridgeTiles.Skin skin, long now) {}

    private static final Map<BlockPos, Floor> FLOORS = new HashMap<>();

    /** Vertex color of each of the two draws. The floor's alpha is about 0.3, and two layers at this share of it add up to one full layer. */
    public static final int HALF = 0x8BFFFFFF;

    private LateFloors() {}

    /** Keeps a floor for this frame. A shader pack's shadow pass asks a second time, which changes nothing. */
    public static void add(BlockPos projector, List<BridgeTiles.Tile> tiles, BridgeTiles.Skin skin, long now) {
        FLOORS.put(projector.immutable(), new Floor(tiles, skin, now));
    }

    public static void render(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam) {
        for (var e : FLOORS.entrySet()) {
            BlockPos pos = e.getKey();
            Floor f = e.getValue();
            RenderType type = TileLight.field(f.skin().floor());
            pose.pushPose();
            pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            BridgeTiles.drawFloors(pose.last(), buf.getBuffer(type), f.tiles(), f.skin(), f.now(),
                    cam.x - pos.getX(), cam.y - pos.getY(), cam.z - pos.getZ(), HALF);
            pose.popPose();
            buf.endBatch(type);
        }
        FLOORS.clear();
    }
}
