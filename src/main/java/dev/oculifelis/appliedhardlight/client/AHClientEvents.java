package dev.oculifelis.appliedhardlight.client;

import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.init.client.InitScreens;
import dev.oculifelis.appliedhardlight.client.gui.BridgeProjectorScreen;
import dev.oculifelis.appliedhardlight.client.gui.GridHolotableScreen;
import dev.oculifelis.appliedhardlight.client.gui.HoloCoreScreen;
import dev.oculifelis.appliedhardlight.client.gui.HoloGridProjectorScreen;
import dev.oculifelis.appliedhardlight.client.gui.HoloPedestalScreen;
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
import dev.oculifelis.appliedhardlight.block.HardlightTileBlock;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import dev.oculifelis.appliedhardlight.config.BridgeTileStyle;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.HardlightTheme;
import dev.oculifelis.appliedhardlight.item.PrismDyeCardItem;
import dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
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
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.common.MinecraftForge;

@Mod.EventBusSubscriber(modid = AppliedHardlightMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AHClientEvents {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            if (HardlightUpgradeMenu.CAPACITY.isPresent()) InitScreens.<HardlightUpgradeMenu, UpgradeableScreen<HardlightUpgradeMenu>>register(
                    HardlightUpgradeMenu.CAPACITY.get(), UpgradeableScreen::new, "/screens/appliedhardlight_capacity.json");
            if (HardlightUpgradeMenu.BRIDGE_PROJECTOR.isPresent()) InitScreens.register(
                    HardlightUpgradeMenu.BRIDGE_PROJECTOR.get(), BridgeProjectorScreen::new, "/screens/appliedhardlight_bridge_projector.json");
            if (HardlightUpgradeMenu.HOLO_CORE.isPresent()) InitScreens.register(
                    HardlightUpgradeMenu.HOLO_CORE.get(), HoloCoreScreen::new, "/screens/appliedhardlight_holo_core.json");
            if (HardlightUpgradeMenu.GRID_HOLOTABLE.isPresent()) InitScreens.register(
                    HardlightUpgradeMenu.GRID_HOLOTABLE.get(), GridHolotableScreen::new, "/screens/appliedhardlight_holotable.json");
            if (HardlightUpgradeMenu.HOLO_PEDESTAL.isPresent()) InitScreens.register(
                    HardlightUpgradeMenu.HOLO_PEDESTAL.get(), HoloPedestalScreen::new, "/screens/appliedhardlight_holo_pedestal.json");
            if (HardlightUpgradeMenu.HOLO_GRID_PROJECTOR.isPresent()) InitScreens.register(
                    HardlightUpgradeMenu.HOLO_GRID_PROJECTOR.get(), HoloGridProjectorScreen::new, "/screens/appliedhardlight_grid_projector.json");
        });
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
        MinecraftForge.EVENT_BUS.addListener(AHClientEvents::onRenderWorldLast);
    }

    @SubscribeEvent
    public static void onRegisterParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(AHParticles.SPARK.get(), HardlightSparkParticle.Provider::new);
    }

    @SubscribeEvent
    public static void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
        if (!AHItems.PRISM_DYE_CARD.isPresent()) return;
        event.register((stack, tintIndex) -> {
            if (tintIndex != 1) return 0xFFFFFFFF;
            HardlightTheme theme = AHDataReload.getTheme(PrismDyeCardItem.getThemeId(stack));
            return 0xFF000000 | theme.glowColor();
        }, AHItems.PRISM_DYE_CARD.get());
    }

    private static void onRenderWorldLast(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        // Joining a server with bridges switched off takes the tile out of the client's registry.
        if (AHBlocks.HARDLIGHT_TILE.isPresent()) {
            syncTileStyle();
            OrphanTiles.render(event.getPoseStack(), mc.renderBuffers().bufferSource(), event.getCamera().getPosition());
        }
        Player player = mc.player;
        if (player == null || mc.level == null) return;
        ItemStack held = player.getMainHandItem();
        if (!held.is(AHItems.OPTIC_LINKER.get())) {
            held = player.getOffhandItem();
            if (!held.is(AHItems.OPTIC_LINKER.get())) return;
        }
        GlobalPos origin = AHDataComponents.BOUND_ORIGIN.get(held);
        if (origin == null || !origin.dimension().equals(mc.level.dimension())) return;
        if (!AHConfig.SHOW_LINKER_PREVIEW.get()) return;

        Vec3 cam = event.getCamera().getPosition();
        BlockPos target = (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK)
                ? bhr.getBlockPos() : null;
        Vec3 free = player.getEyePosition(event.getPartialTick())
                .add(player.getLookAngle().scale(8.0)).subtract(cam);
        LinkerPreview.render(event.getPoseStack(), mc.renderBuffers().bufferSource(),
                HardlightVfx.facingCamera(), mc.level, origin.pos(), target, free, cam);
    }

    /** Hides the tile block model while a themed tile style is picked, and rebuilds chunks when that changes. */
    private static void syncTileStyle() {
        boolean hide = AHConfig.BRIDGE_TILE_STYLE.get() != BridgeTileStyle.CLASSIC;
        if (hide == HardlightTileBlock.modelHidden) return;
        HardlightTileBlock.modelHidden = hide;
        Minecraft.getInstance().levelRenderer.allChanged();
    }

    private AHClientEvents() {}
}
