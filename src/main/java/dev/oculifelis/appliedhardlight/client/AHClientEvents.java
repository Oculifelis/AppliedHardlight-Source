package dev.oculifelis.appliedhardlight.client;

import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.StyleManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.client.renderer.BridgeProjectorBER;
import dev.oculifelis.appliedhardlight.client.renderer.FluixMirrorBER;
import dev.oculifelis.appliedhardlight.client.renderer.FluxConduitLensBER;
import dev.oculifelis.appliedhardlight.client.renderer.GridHolotableBER;
import dev.oculifelis.appliedhardlight.client.renderer.HardlightEmitterBER;
import dev.oculifelis.appliedhardlight.client.renderer.HoloCoreBER;
import dev.oculifelis.appliedhardlight.client.renderer.HoloPedestalBER;
import dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import dev.oculifelis.appliedhardlight.registry.AHItems;
import dev.oculifelis.appliedhardlight.registry.AHParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid = AppliedHardlightMod.MOD_ID, value = Dist.CLIENT)
public final class AHClientEvents {
    @SubscribeEvent
    public static void onRegisterPipelines(RegisterRenderPipelinesEvent event) {
        event.registerPipeline(SoftBeam.CORE_PIPELINE);
    }

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.<HardlightUpgradeMenu, UpgradeableScreen<HardlightUpgradeMenu>>register(
                HardlightUpgradeMenu.CAPACITY.get(), (menu, inventory, title) ->
                new UpgradeableScreen<>(menu, inventory, title,
                        StyleManager.loadStyleDoc("/screens/appliedhardlight_capacity.json")));
        event.<dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu, UpgradeableScreen<dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu>>register(
                HardlightUpgradeMenu.HOLO_CORE.get(), (menu, inventory, title) ->
                new UpgradeableScreen<>(menu, inventory, title,
                        StyleManager.loadStyleDoc("/screens/appliedhardlight_holo_core.json")));
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(AHBlockEntities.HARDLIGHT_EMITTER.get(), HardlightEmitterBER::new);
        event.registerBlockEntityRenderer(AHBlockEntities.FLUIX_MIRROR.get(), FluixMirrorBER::new);
        event.registerBlockEntityRenderer(AHBlockEntities.HOLO_CORE.get(), HoloCoreBER::new);
        event.registerBlockEntityRenderer(AHBlockEntities.HOLO_PEDESTAL.get(), HoloPedestalBER::new);
        event.registerBlockEntityRenderer(AHBlockEntities.BRIDGE_PROJECTOR.get(), BridgeProjectorBER::new);
        event.registerBlockEntityRenderer(AHBlockEntities.GRID_HOLOTABLE.get(), GridHolotableBER::new);
        event.registerBlockEntityRenderer(AHBlockEntities.FLUX_CONDUIT_LENS.get(), FluxConduitLensBER::new);
    }

    @SubscribeEvent
    public static void onRegisterItemTints(RegisterColorHandlersEvent.ItemTintSources event) {
        event.register(AppliedHardlightMod.id("prism_theme"), PrismThemeTint.MAP_CODEC);
    }

    @SubscribeEvent
    public static void onRegisterParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(AHParticles.SPARK.get(), HardlightSparkParticle.Provider::new);
    }

    @SubscribeEvent
    public static void onRenderWorldLast(RenderLevelStageEvent.AfterTranslucentBlocks event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.level == null) return;
        ItemStack held = player.getMainHandItem();
        if (!held.is(AHItems.OPTIC_LINKER.get())) {
            held = player.getOffhandItem();
            if (!held.is(AHItems.OPTIC_LINKER.get())) return;
        }
        GlobalPos origin = held.get(AHDataComponents.BOUND_ORIGIN);
        if (origin == null || !origin.dimension().equals(mc.level.dimension())) return;
        BlockPos bound = origin.pos();

        Vec3 cam = mc.gameRenderer.getMainCamera().position();
        Vec3 from = Vec3.atCenterOf(bound).subtract(cam);
        Vec3 to = (mc.hitResult instanceof BlockHitResult bhr)
                ? Vec3.atCenterOf(bhr.getBlockPos()).subtract(cam)
                : player.getEyePosition().add(player.getLookAngle().scale(8.0)).subtract(cam);

        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buf.getBuffer(HardlightVfx.GLOW);
        PoseStack.Pose p = pose.last();
        HardlightVfx.bar(p, vc, from.x, from.y, from.z, to.x, to.y, to.z, HardlightVfx.PX * 0.3,
                HardlightVfx.rgba(0x7FEBFF, 0.9f));
        HardlightVfx.wireCube(p, vc, from.x, from.y, from.z, 0.54, HardlightVfx.PX * 0.4,
                HardlightVfx.rgba(0xB0A0FF, 0.85f));
        buf.endBatch(HardlightVfx.GLOW);
    }

    private AHClientEvents() {}
}
