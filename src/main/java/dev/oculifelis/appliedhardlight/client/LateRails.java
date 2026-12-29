package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * The white rails and sweep of patterned bridges. They are drawn once every pattern has its color and before any bridge
 * pattern has depth, so no pattern cuts them into dashes. Solid blocks are already there and still hide them.
 */
public final class LateRails {
    /** Faces drawn relative to a projector. */
    public interface Shape {
        void draw(PoseStack.Pose pose, VertexConsumer vertices);
    }

    /** The bright lines of a pattern, which get depth after the rails. */
    public record Lines(ResourceLocation texture, Shape shape) {}

    private record Waiting(Shape rails, Lines lines) {}

    private static final Map<BlockPos, Waiting> WAITING = new HashMap<>();

    private LateRails() {}

    /** Whether rails can wait. A shader pack also draws projectors for its shadows, where nothing would pick them up. */
    public static boolean usable() {
        return !FillMarks.shaderPackOn();
    }

    /** Keeps the rails and lines of a projector until {@link #render}. */
    public static void add(BlockPos projector, Shape rails, Lines lines) {
        WAITING.put(projector.immutable(), new Waiting(rails, lines));
    }

    /** Runs after the block entities and before water, ice and stained glass. */
    public static void render(PoseStack pose, MultiBufferSource.BufferSource buf, Vec3 cam) {
        if (WAITING.isEmpty()) return;
        WAITING.forEach((pos, w) -> draw(pose, buf.getBuffer(HardlightVfx.GLOW), pos, cam, w.rails()));
        buf.endBatch(HardlightVfx.GLOW);
        WAITING.forEach((pos, w) -> draw(pose, buf.getBuffer(TileLight.lineDepth(w.lines().texture())), pos, cam, w.lines().shape()));
        buf.endLastBatch();
        WAITING.clear();
    }

    private static void draw(PoseStack pose, VertexConsumer vertices, BlockPos pos, Vec3 cam, Shape shape) {
        pose.pushPose();
        pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
        shape.draw(pose.last(), vertices);
        pose.popPose();
    }
}
