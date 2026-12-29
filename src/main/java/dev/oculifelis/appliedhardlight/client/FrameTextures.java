package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/** Pictures of the running frame under texture names, for the fills that {@link TileLight} draws with improved transparency on. */
final class FrameTextures {
    /** Depth of the layer that has water, ice and stained glass. */
    static final Identifier WATER_DEPTH = Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "water_depth");
    /** The main picture. Its alpha has the marks of {@link TileLight}. */
    static final Identifier MARK = Identifier.fromNamespaceAndPath(AppliedHardlightMod.MOD_ID, "fill_mark");

    /**
     * Textures are looked up before the frame starts, when the layer of the water does not exist yet. This one is kept
     * between frames and gets that layer's depth once the water is drawn.
     */
    private static final class WaterDepth extends AbstractTexture {
        void fit(GpuTexture like) {
            int width = like.getWidth(0), height = like.getHeight(0);
            if (texture != null && texture.getWidth(0) == width && texture.getHeight(0) == height && texture.getFormat() == like.getFormat()) return;
            releaseTextures();
            texture = RenderSystem.getDevice().createTexture(() -> "Hardlight water depth",
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT,
                    like.getFormat(), width, height, 1, 1);
            textureView = RenderSystem.getDevice().createTextureView(texture);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        }
    }

    private static final class Mark extends AbstractTexture {
        @Override
        public GpuTextureView getTextureView() {
            return OutputTarget.MAIN_TARGET.getRenderTarget().getColorTextureView();
        }
    }

    private static WaterDepth waterDepth;
    private static boolean wanted;

    private FrameTextures() {}

    /** Call before anything that uses these textures is sent. */
    static void ready() {
        if (wanted) return;
        if (waterDepth == null) {
            waterDepth = new WaterDepth();
            var textures = Minecraft.getInstance().getTextureManager();
            textures.register(WATER_DEPTH, waterDepth);
            textures.register(MARK, new Mark());
        }
        waterDepth.fit(OutputTarget.MAIN_TARGET.getRenderTarget().getDepthTexture());
        wanted = true;
    }

    /** Right after water, ice and stained glass are drawn. */
    static void takeWaterDepth() {
        if (!wanted) return;
        wanted = false;
        RenderTarget water = Minecraft.getInstance().levelRenderer.translucentTarget();
        if (water == null) return;
        GpuTexture from = water.getDepthTexture(), to = waterDepth.getTexture();
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(from, to, 0, 0, 0, 0, 0,
                Math.min(from.getWidth(0), to.getWidth(0)), Math.min(from.getHeight(0), to.getHeight(0)));
    }
}
