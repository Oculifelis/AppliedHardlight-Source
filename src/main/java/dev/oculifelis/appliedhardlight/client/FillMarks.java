package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * The passes that show an even fill behind water, ice and stained glass. Depth alone cannot tell whether glass or a wall
 * hides the fill, so they keep a mark in the picture's alpha, which nothing on screen uses: 1 is hidden by something
 * solid, 0 is in sight. Water and glass drawn later raise the 0 but never quite to 1.
 */
enum FillMarks {
    CLEAR(SourceFactor.ONE, DestFactor.ZERO, GL11.GL_ALWAYS, false),
    IN_SIGHT(SourceFactor.ZERO, DestFactor.ZERO, GL11.GL_LEQUAL, false),
    /** Takes the projector's own face out again. The fill of its bridge starts right behind the lens. */
    LENS(SourceFactor.ONE, DestFactor.ZERO, GL11.GL_LEQUAL, false),
    /** Squares the mark, which brings it back toward 0 behind water and glass and leaves 1 alone. Each water surface on the way pushes it toward 1; eight times over, 0.99 falls to 0.08. */
    SHARPEN(SourceFactor.ZERO, DestFactor.DST_ALPHA, GL11.GL_GREATER, false),
    WEAKEN(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_ALPHA, GL11.GL_GREATER, false),
    /** The fill in its own color, as strong as the mark allows, only where water or glass is in front of it. */
    BEHIND(SourceFactor.ONE_MINUS_DST_ALPHA, DestFactor.DST_ALPHA, GL11.GL_GREATER, true);

    /** Vertex color of {@link #WEAKEN}. Its alpha is what the fill leaves of the picture behind it, seen through water or glass. */
    static final int KEEP = 0xB3FFFFFF;

    /** Texture of every pass but {@link #BEHIND}. */
    static final ResourceLocation BLANK = AppliedHardlightMod.id("textures/effect/hardlight_white.png");

    private static final BooleanSupplier SHADER_PACK = shaderPackCheck();

    private final SourceFactor source;
    private final DestFactor old;
    private final int depth;
    /** Writes the picture's color. Otherwise only its alpha. */
    private final boolean color;

    FillMarks(SourceFactor source, DestFactor old, int depth, boolean color) {
        this.source = source;
        this.old = old;
        this.depth = depth;
        this.color = color;
    }

    /** Not in Fabulous graphics, where water has a picture of its own, nor with a shader pack, which keeps its own data in the alpha. */
    static boolean usable() {
        return !Minecraft.useShaderTransparency() && !shaderPackOn();
    }

    static boolean shaderPackOn() {
        return SHADER_PACK.getAsBoolean();
    }

    void draw(ResourceLocation texture, Consumer<VertexConsumer> faces) {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
        faces.accept(builder);
        BufferBuilder.RenderedBuffer mesh = builder.endOrDiscardIfEmpty();
        if (mesh == null) return;

        RenderType base = TileLight.field(texture);
        base.setupRenderState();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(depth);
        RenderSystem.colorMask(color, color, color, !color);
        ShaderInstance shader = RenderSystem.getShader();
        uniforms(shader);
        shader.apply();
        // Applying a shader can switch to the blend its own file names, so this one is set last.
        RenderSystem.enableBlend();
        RenderSystem.blendEquation(GL14.GL_FUNC_ADD);
        RenderSystem.blendFunc(source, old);
        BufferUploader.draw(mesh);
        shader.clear();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        base.clearRenderState();
    }

    /** What the game sets before a draw, for the uniforms of the entity shader. */
    private static void uniforms(ShaderInstance shader) {
        for (int i = 0; i < 3; i++) shader.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
        if (shader.MODEL_VIEW_MATRIX != null) shader.MODEL_VIEW_MATRIX.set(RenderSystem.getModelViewMatrix());
        if (shader.PROJECTION_MATRIX != null) shader.PROJECTION_MATRIX.set(RenderSystem.getProjectionMatrix());
        if (shader.INVERSE_VIEW_ROTATION_MATRIX != null) shader.INVERSE_VIEW_ROTATION_MATRIX.set(RenderSystem.getInverseViewRotationMatrix());
        if (shader.COLOR_MODULATOR != null) shader.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        if (shader.FOG_START != null) shader.FOG_START.set(RenderSystem.getShaderFogStart());
        if (shader.FOG_END != null) shader.FOG_END.set(RenderSystem.getShaderFogEnd());
        if (shader.FOG_COLOR != null) shader.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        if (shader.FOG_SHAPE != null) shader.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
        RenderSystem.setupShaderLights(shader);
    }

    /** Oculus has the same class as Iris. */
    private static BooleanSupplier shaderPackCheck() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            Method inUse = api.getMethod("isShaderPackInUse");
            return () -> {
                try {
                    return (boolean) inUse.invoke(iris);
                } catch (ReflectiveOperationException e) {
                    return true;
                }
            };
        } catch (ReflectiveOperationException | RuntimeException | LinkageError noIris) {
            return () -> false;
        }
    }
}
