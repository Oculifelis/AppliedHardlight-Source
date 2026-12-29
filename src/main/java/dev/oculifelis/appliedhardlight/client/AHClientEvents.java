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
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import dev.oculifelis.appliedhardlight.registry.AHItems;
import dev.oculifelis.appliedhardlight.registry.AHParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

@EventBusSubscriber(modid = AppliedHardlightMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AHClientEvents {
    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> PaintParts.clear());
    }

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        if (HardlightUpgradeMenu.CAPACITY.isBound()) event.<HardlightUpgradeMenu, UpgradeableScreen<HardlightUpgradeMenu>>register(
                HardlightUpgradeMenu.CAPACITY.get(), (menu, inventory, title) ->
                new UpgradeableScreen<>(menu, inventory, title,
                        StyleManager.loadStyleDoc("/screens/appliedhardlight_capacity.json")));
        if (HardlightUpgradeMenu.BRIDGE_PROJECTOR.isBound()) event.<dev.oculifelis.appliedhardlight.menu.BridgeProjectorMenu, dev.oculifelis.appliedhardlight.client.gui.BridgeProjectorScreen>register(
                HardlightUpgradeMenu.BRIDGE_PROJECTOR.get(), (menu, inventory, title) ->
                new dev.oculifelis.appliedhardlight.client.gui.BridgeProjectorScreen(menu, inventory, title,
                        StyleManager.loadStyleDoc("/screens/appliedhardlight_bridge_projector.json")));
        if (HardlightUpgradeMenu.HOLO_CORE.isBound()) event.<dev.oculifelis.appliedhardlight.menu.HoloCoreUpgradeMenu, dev.oculifelis.appliedhardlight.client.gui.HoloCoreScreen>register(
                HardlightUpgradeMenu.HOLO_CORE.get(), (menu, inventory, title) ->
                new dev.oculifelis.appliedhardlight.client.gui.HoloCoreScreen(menu, inventory, title,
                        StyleManager.loadStyleDoc("/screens/appliedhardlight_holo_core.json")));
        if (HardlightUpgradeMenu.GRID_HOLOTABLE.isBound()) event.<dev.oculifelis.appliedhardlight.menu.GridHolotableMenu, dev.oculifelis.appliedhardlight.client.gui.GridHolotableScreen>register(
                HardlightUpgradeMenu.GRID_HOLOTABLE.get(), (menu, inventory, title) ->
                new dev.oculifelis.appliedhardlight.client.gui.GridHolotableScreen(menu, inventory, title,
                        StyleManager.loadStyleDoc("/screens/appliedhardlight_holotable.json")));
        if (HardlightUpgradeMenu.HOLO_PEDESTAL.isBound()) event.<dev.oculifelis.appliedhardlight.menu.HoloPedestalMenu, dev.oculifelis.appliedhardlight.client.gui.HoloPedestalScreen>register(
                HardlightUpgradeMenu.HOLO_PEDESTAL.get(), (menu, inventory, title) ->
                new dev.oculifelis.appliedhardlight.client.gui.HoloPedestalScreen(menu, inventory, title,
                        StyleManager.loadStyleDoc("/screens/appliedhardlight_holo_pedestal.json")));
        if (HardlightUpgradeMenu.HOLO_GRID_PROJECTOR.isBound()) event.<dev.oculifelis.appliedhardlight.menu.HoloGridProjectorMenu, dev.oculifelis.appliedhardlight.client.gui.HoloGridProjectorScreen>register(
                HardlightUpgradeMenu.HOLO_GRID_PROJECTOR.get(), (menu, inventory, title) ->
                new dev.oculifelis.appliedhardlight.client.gui.HoloGridProjectorScreen(menu, inventory, title,
                        StyleManager.loadStyleDoc("/screens/appliedhardlight_grid_projector.json")));
        if (HardlightUpgradeMenu.PRISM_THEME_CARD.isBound()) event.<dev.oculifelis.appliedhardlight.menu.PrismThemeCardMenu, dev.oculifelis.appliedhardlight.client.gui.PrismThemeCardScreen>register(
                HardlightUpgradeMenu.PRISM_THEME_CARD.get(), (menu, inventory, title) ->
                new dev.oculifelis.appliedhardlight.client.gui.PrismThemeCardScreen(menu, inventory, title,
                        StyleManager.loadStyleDoc("/screens/appliedhardlight_prism_theme_card.json")));
    }

    @SubscribeEvent
    public static void onModels(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        if (AHFeatures.OPTICAL_NETWORK.on()) LensCables.onModels(event);
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        if (AHFeatures.OPTICAL_NETWORK.on()) {
            event.registerBlockEntityRenderer(AHBlockEntities.HARDLIGHT_EMITTER.get(), HardlightEmitterBER::new);
            event.registerBlockEntityRenderer(AHBlockEntities.FLUIX_MIRROR.get(), FluixMirrorBER::new);
            event.registerBlockEntityRenderer(AHBlockEntities.FLUX_CONDUIT_LENS.get(), FluxConduitLensBER::new);
        }
        if (AHFeatures.HOLO_CRAFTING.on()) {
            event.registerBlockEntityRenderer(AHBlockEntities.HOLO_CORE.get(), HoloCoreBER::new);
            event.registerBlockEntityRenderer(AHBlockEntities.HOLO_PEDESTAL.get(), HoloPedestalBER::new);
        }
        if (AHFeatures.HARDLIGHT_BRIDGES.on()) {
            event.registerBlockEntityRenderer(AHBlockEntities.BRIDGE_PROJECTOR.get(), BridgeProjectorBER::new);
        }
        if (AHFeatures.GRID_HOLOTABLE.on()) {
            event.registerBlockEntityRenderer(AHBlockEntities.GRID_HOLOTABLE.get(), GridHolotableBER::new);
        }
        if (AHFeatures.HOLO_SIGNS.on()) {
            event.registerBlockEntityRenderer(AHBlockEntities.HOLO_SIGN.get(), dev.oculifelis.appliedhardlight.client.renderer.HoloSignBER::new);
            event.registerBlockEntityRenderer(AHBlockEntities.HOLO_GRID_PROJECTOR.get(), dev.oculifelis.appliedhardlight.client.renderer.HoloGridProjectorBER::new);
        }
        NeoForge.EVENT_BUS.addListener(AHClientEvents::onRenderWorldLast);
    }

    @SubscribeEvent
    public static void onRegisterParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(AHParticles.SPARK.get(), HardlightSparkParticle.Provider::new);
    }

    @SubscribeEvent
    public static void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
        if (!AHItems.PRISM_DYE_CARD.isBound()) return;
        event.register((stack, tintIndex) -> {
            if (tintIndex != 1) return 0xFFFFFFFF;
            HardlightTheme theme = AHDataReload.getTheme(PrismDyeCardItem.getThemeId(stack));
            return 0xFF000000 | theme.glowColor();
        }, AHItems.PRISM_DYE_CARD.get());
    }

    private static void onRenderWorldLast(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && AHFeatures.HARDLIGHT_BRIDGES.on()) {
            OrphanTiles.render(event.getPoseStack(), mc.renderBuffers().bufferSource(), event.getCamera().getPosition(),
                    event.getPartialTick().getGameTimeDeltaPartialTick(false));
            LateRails.render(event.getPoseStack(), mc.renderBuffers().bufferSource(), event.getCamera().getPosition());
            LateFloors.mark(event.getPoseStack(), mc.renderBuffers().bufferSource(), event.getCamera().getPosition());
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (AHFeatures.HARDLIGHT_BRIDGES.on()) {
            LateFloors.render(event.getPoseStack(), mc.renderBuffers().bufferSource(), event.getCamera().getPosition());
        }
        Player player = mc.player;
        if (player == null || mc.level == null) return;
        ItemStack held = player.getMainHandItem();
        if (!held.is(AHItems.OPTIC_LINKER.get())) {
            held = player.getOffhandItem();
            if (!held.is(AHItems.OPTIC_LINKER.get())) return;
        }
        GlobalPos origin = held.get(AHDataComponents.BOUND_ORIGIN);
        if (origin == null || !origin.dimension().equals(mc.level.dimension())) return;
        if (!AHConfig.SHOW_LINKER_PREVIEW.get()) return;

        Vec3 cam = event.getCamera().getPosition();
        BlockPos target = (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK)
                ? bhr.getBlockPos() : null;
        Vec3 free = player.getEyePosition(event.getPartialTick().getGameTimeDeltaPartialTick(true))
                .add(player.getLookAngle().scale(8.0)).subtract(cam);
        LinkerPreview.render(event.getPoseStack(), mc.renderBuffers().bufferSource(),
                mc.getEntityRenderDispatcher().cameraOrientation(), mc.level, origin.pos(), target, free, cam);
    }

    private AHClientEvents() {}
}
