package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/** Writes the models submitted to it straight into vertex consumers of its owner. Text, shadows and the like are left out. */
final class ModelCatcher implements SubmitNodeCollector {
    private final Function<RenderType, VertexConsumer> buffers;

    ModelCatcher(Function<RenderType, VertexConsumer> buffers) {
        this.buffers = buffers;
    }

    @Override
    public OrderedSubmitNodeCollector order(int order) {
        return this;
    }

    @Override
    public <S> void submitModel(Model<? super S> model, S state, PoseStack pose, RenderType type, int light, int overlay, int tint,
                                @Nullable TextureAtlasSprite sprite, int outline,
                                ModelFeatureRenderer.@Nullable CrumblingOverlay crumbling) {
        VertexConsumer vc = buffers.apply(type);
        model.setupAnim(state);
        model.renderToBuffer(pose, sprite == null ? vc : sprite.wrap(vc), light, overlay, tint);
    }

    @Override
    public void submitItem(PoseStack pose, ItemDisplayContext context, int light, int overlay, int outline, int[] tints,
                           List<BakedQuad> quads, ItemStackRenderState.FoilType foil) {
        QuadInstance look = new QuadInstance();
        look.setLightCoords(light);
        look.setOverlayCoords(overlay);
        for (BakedQuad quad : quads) {
            BakedQuad.MaterialInfo material = quad.materialInfo();
            int tint = material.tintIndex();
            look.setColor(material.isTinted() && tint >= 0 && tint < tints.length ? tints[tint] : -1);
            buffers.apply(material.itemRenderType()).putBakedQuad(pose.last(), quad, look);
        }
    }

    @Override
    public void submitCustomGeometry(PoseStack pose, RenderType type, CustomGeometryRenderer geometry) {
        geometry.render(pose.last(), buffers.apply(type));
    }

    @Override public void submitShadow(PoseStack pose, float radius, List<EntityRenderState.ShadowPiece> pieces) {}
    @Override public void submitNameTag(PoseStack pose, @Nullable Vec3 at, int offset, Component name, boolean seeThrough, int light,
                                        CameraRenderState camera) {}
    @Override public void submitText(PoseStack pose, float x, float y, FormattedCharSequence text, boolean shadow, Font.DisplayMode mode,
                                     int light, int color, int background, int outline) {}
    @Override public void submitFlame(PoseStack pose, EntityRenderState state, Quaternionf rotation) {}
    @Override public void submitLeash(PoseStack pose, EntityRenderState.LeashState leash) {}
    @Override public void submitMovingBlock(PoseStack pose, MovingBlockRenderState block, int outline) {}
    @Override public void submitBlockModel(PoseStack pose, RenderType type, List<BlockStateModelPart> parts, int[] tints, int light,
                                           int overlay, int outline) {}
    @Override public void submitBreakingBlockModel(PoseStack pose, List<BlockStateModelPart> parts, int progress) {}
    @Override public void submitShapeOutline(PoseStack pose, VoxelShape shape, RenderType type, int color, float width,
                                             boolean afterTerrain) {}
    @Override public void submitQuadParticleGroup(QuadParticleRenderState particles) {}
    @Override public void submitGizmoPrimitives(DrawableGizmoPrimitives.Group group, CameraRenderState camera, boolean onTop) {}
}
