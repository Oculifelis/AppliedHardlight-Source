package dev.oculifelis.appliedhardlight.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import appeng.client.InitScreens;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.StyleManager;
import appeng.menu.AEBaseMenu;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.client.gui.BridgeProjectorScreen;
import dev.oculifelis.appliedhardlight.client.gui.GridHolotableScreen;
import dev.oculifelis.appliedhardlight.client.gui.HoloCoreScreen;
import dev.oculifelis.appliedhardlight.client.gui.HoloGridProjectorScreen;
import dev.oculifelis.appliedhardlight.client.gui.HoloPedestalScreen;
import dev.oculifelis.appliedhardlight.client.gui.PrismThemeCardScreen;
import dev.oculifelis.appliedhardlight.client.renderer.BridgeProjectorBER;
import dev.oculifelis.appliedhardlight.client.renderer.FluixMirrorBER;
import dev.oculifelis.appliedhardlight.client.renderer.FluxConduitLensBER;
import dev.oculifelis.appliedhardlight.client.renderer.GridHolotableBER;
import dev.oculifelis.appliedhardlight.client.renderer.HardlightEmitterBER;
import dev.oculifelis.appliedhardlight.client.renderer.HoloCoreBER;
import dev.oculifelis.appliedhardlight.client.renderer.HoloGridProjectorBER;
import dev.oculifelis.appliedhardlight.client.renderer.HoloPedestalBER;
import dev.oculifelis.appliedhardlight.client.renderer.HoloSignBER;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import dev.oculifelis.appliedhardlight.registry.AHItems;
import dev.oculifelis.appliedhardlight.registry.AHParticles;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleResources;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = AppliedHardlightMod.MOD_ID, value = Dist.CLIENT)
public final class AHClientEvents {
    @SubscribeEvent
    public static void onRegisterPipelines(RegisterRenderPipelinesEvent event) {
        event.registerStaticPipeline(SoftBeam.CORE_PIPELINE, RenderPassLayouts.COLOR_DEPTH);
        event.registerStaticPipeline(HardlightGlow.SOLID_PIPELINE, RenderPassLayouts.COLOR_DEPTH);
        event.registerStaticPipeline(TileLight.FIELD_PIPELINE, RenderPassLayouts.COLOR_DEPTH);
        event.registerStaticPipeline(TileLight.EVEN_WEIGHT_PIPELINE, RenderPassLayouts.OIT_ACCUMULATE_SUBPASS);
        event.registerStaticPipeline(TileLight.LINE_DEPTH_PIPELINE, RenderPassLayouts.COLOR_DEPTH);
        for (RenderPipeline even : TileLight.EVEN_PIPELINES) event.registerStaticPipeline(even, RenderPassLayouts.COLOR_DEPTH);
        event.registerDynamicPipelines((registrar, context) -> registrar.registerVariant(HardlightGlow.VARIANT, HardlightGlow::pipeline));
        HardlightGlow.assignShaderPackPrograms();
    }

    /** Screens, renderers, particles and item tints are client registries now. Entries go under their type's own id. */
    @SubscribeEvent
    public static void onRegister(RegisterEvent event) {
        event.register(ClientRegistries.MENU_SCREEN, AHClientEvents::registerScreens);
        event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, AHClientEvents::registerRenderers);
        event.register(ClientRegistries.ITEM_TINT_SOURCE_TYPE,
                helper -> helper.register(AppliedHardlightMod.id("prism_theme"), PrismThemeTint.MAP_CODEC));
        event.register(ClientRegistries.PARTICLE_PROVIDER, helper -> helper.register(AHParticles.SPARK.getId(),
                ParticleResources.instantiateSpriteParticleRegistration(AHParticles.SPARK.get(), HardlightSparkParticle.Provider::new)));
    }

    private static void registerScreens(RegisterEvent.RegisterHelper<MenuScreens.ScreenConstructor<?, ?>> helper) {
        screen(helper, HardlightUpgradeMenu.CAPACITY, UpgradeableScreen<HardlightUpgradeMenu>::new, "capacity");
        screen(helper, HardlightUpgradeMenu.BRIDGE_PROJECTOR, BridgeProjectorScreen::new, "bridge_projector");
        screen(helper, HardlightUpgradeMenu.HOLO_CORE, HoloCoreScreen::new, "holo_core");
        screen(helper, HardlightUpgradeMenu.GRID_HOLOTABLE, GridHolotableScreen::new, "holotable");
        screen(helper, HardlightUpgradeMenu.HOLO_PEDESTAL, HoloPedestalScreen::new, "holo_pedestal");
        screen(helper, HardlightUpgradeMenu.HOLO_GRID_PROJECTOR, HoloGridProjectorScreen::new, "grid_projector");
        screen(helper, HardlightUpgradeMenu.PRISM_THEME_CARD, PrismThemeCardScreen::new, "prism_theme_card");
    }

    /** Registers a window with its AE2 screen style, unless its feature group is off. */
    private static <M extends AEBaseMenu, S extends AEBaseScreen<M>> void screen(
            RegisterEvent.RegisterHelper<MenuScreens.ScreenConstructor<?, ?>> helper, DeferredHolder<MenuType<?>, MenuType<M>> type,
            InitScreens.StyledScreenFactory<M, S> factory, String style) {
        if (!type.isBound()) return;
        MenuScreens.ScreenConstructor<M, S> constructor = (menu, inventory, title) -> factory.create(menu, inventory, title,
                StyleManager.loadStyleDoc("/screens/appliedhardlight_" + style + ".json"));
        helper.register(type.getId(), constructor);
    }

    @SubscribeEvent
    public static void onModels(net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult event) {
        if (AHFeatures.OPTICAL_NETWORK.on()) LensCables.onModels(event);
    }

    private static void registerRenderers(RegisterEvent.RegisterHelper<BlockEntityRendererProvider<?, ?>> helper) {
        if (AHFeatures.OPTICAL_NETWORK.on()) {
            renderer(helper, AHBlockEntities.HARDLIGHT_EMITTER, HardlightEmitterBER::new);
            renderer(helper, AHBlockEntities.FLUIX_MIRROR, FluixMirrorBER::new);
            renderer(helper, AHBlockEntities.FLUX_CONDUIT_LENS, FluxConduitLensBER::new);
        }
        if (AHFeatures.HOLO_CRAFTING.on()) {
            renderer(helper, AHBlockEntities.HOLO_CORE, HoloCoreBER::new);
            renderer(helper, AHBlockEntities.HOLO_PEDESTAL, HoloPedestalBER::new);
        }
        if (AHFeatures.HARDLIGHT_BRIDGES.on()) {
            renderer(helper, AHBlockEntities.BRIDGE_PROJECTOR, BridgeProjectorBER::new);
        }
        if (AHFeatures.GRID_HOLOTABLE.on()) {
            renderer(helper, AHBlockEntities.GRID_HOLOTABLE, GridHolotableBER::new);
        }
        if (AHFeatures.HOLO_SIGNS.on()) {
            renderer(helper, AHBlockEntities.HOLO_SIGN, HoloSignBER::new);
            renderer(helper, AHBlockEntities.HOLO_GRID_PROJECTOR, HoloGridProjectorBER::new);
        }
    }

    private static <T extends BlockEntity, S extends BlockEntityRenderState> void renderer(
            RegisterEvent.RegisterHelper<BlockEntityRendererProvider<?, ?>> helper,
            DeferredHolder<BlockEntityType<?>, BlockEntityType<T>> type, BlockEntityRendererProvider<T, S> provider) {
        helper.register(type.getId(), provider);
    }

    @SubscribeEvent
    public static void onSubmitGeometry(SubmitCustomGeometryEvent event) {
        OrphanTiles.State tiles = event.getLevelRenderState().getRenderData(OrphanTiles.STATE);
        if (tiles != null) OrphanTiles.submit(event.getPoseStack(), event.getSubmitNodeCollector(), tiles);
        LinkerPreview.State preview = event.getLevelRenderState().getRenderData(LinkerPreview.STATE);
        if (preview != null) LinkerPreview.submit(event.getPoseStack(), event.getSubmitNodeCollector(), preview);
    }

    @SubscribeEvent
    public static void onExtractLevel(ExtractLevelRenderStateEvent event) {
        event.getRenderState().setRenderData(OrphanTiles.STATE, AHFeatures.HARDLIGHT_BRIDGES.on()
                ? OrphanTiles.extract(event.getLevel(), event.getCamera().position(),
                        event.getDeltaTracker().getGameTimeDeltaPartialTick(false)) : null);
        event.getRenderState().setRenderData(LinkerPreview.STATE, extractPreview(event.getLevel(), event.getCamera()));
    }

    @Nullable
    private static LinkerPreview.State extractPreview(ClientLevel level, Camera camera) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) return null;
        ItemStack held = player.getMainHandItem();
        if (!held.is(AHItems.OPTIC_LINKER.get())) {
            held = player.getOffhandItem();
            if (!held.is(AHItems.OPTIC_LINKER.get())) return null;
        }
        GlobalPos origin = held.get(AHDataComponents.BOUND_ORIGIN);
        if (origin == null || !origin.dimension().equals(level.dimension())) return null;
        if (!AHConfig.SHOW_LINKER_PREVIEW.get()) return null;

        Vec3 cam = camera.position();
        BlockPos target = (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK)
                ? bhr.getBlockPos() : null;
        Vec3 free = player.getEyePosition().add(player.getLookAngle().scale(8.0)).subtract(cam);
        return LinkerPreview.extract(level, origin.pos(), target, free, cam, camera.rotation());
    }

    private AHClientEvents() {}
}
