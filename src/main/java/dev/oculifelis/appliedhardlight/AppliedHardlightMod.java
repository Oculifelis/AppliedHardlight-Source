package dev.oculifelis.appliedhardlight;

import appeng.api.AECapabilities;
import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import com.mojang.logging.LogUtils;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.config.AHConfig;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import dev.oculifelis.appliedhardlight.config.FeatureCondition;
import dev.oculifelis.appliedhardlight.data.AHDataReload;
import dev.oculifelis.appliedhardlight.data.BridgeClaims;
import dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu;
import dev.oculifelis.appliedhardlight.network.AHNetwork;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import dev.oculifelis.appliedhardlight.registry.AHCreativeTabs;
import dev.oculifelis.appliedhardlight.registry.AHDataComponents;
import dev.oculifelis.appliedhardlight.registry.AHItems;
import dev.oculifelis.appliedhardlight.registry.AHParticles;
import com.mojang.serialization.MapCodec;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.slf4j.Logger;

@Mod(AppliedHardlightMod.MOD_ID)
public class AppliedHardlightMod {
    public static final String MOD_ID = "appliedhardlight";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<MapCodec<? extends ICondition>> CONDITIONS =
            DeferredRegister.create(NeoForgeRegistries.Keys.CONDITION_CODECS, MOD_ID);
    static {
        CONDITIONS.register("feature", () -> FeatureCondition.CODEC);
    }

    public AppliedHardlightMod(IEventBus modEventBus, ModContainer modContainer) {
        appeng.api.networking.GridServices.register(dev.oculifelis.appliedhardlight.grid.HardlightTopology.class,
                dev.oculifelis.appliedhardlight.grid.HardlightTopology.class);
        // startup config: read here, before any registry below decides what to register
        modContainer.registerConfig(ModConfig.Type.STARTUP, AHConfig.FEATURES_SPEC, AHConfig.FEATURES_FILE);
        for (AHFeatures f : AHFeatures.values()) {
            if (!f.on()) LOGGER.info("Applied Hardlight feature group '{}' is switched off", f.key());
        }
        CONDITIONS.register(modEventBus);
        AHDataComponents.DATA_COMPONENTS.register(modEventBus);
        AHBlocks.BLOCKS.register(modEventBus);
        AHItems.ITEMS.register(modEventBus);
        AHBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        AHCreativeTabs.CREATIVE_TABS.register(modEventBus);
        AHParticles.PARTICLE_TYPES.register(modEventBus);
        HardlightUpgradeMenu.MENUS.register(modEventBus);

        modContainer.registerConfig(ModConfig.Type.SYNCED, AHConfig.SERVER_SPEC, AHConfig.SERVER_FILE);
        modContainer.registerConfig(ModConfig.Type.CLIENT, AHConfig.CLIENT_SPEC);

        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener(this::registerUpgrades);
        modEventBus.addListener(AHNetwork::registerPayloads);
        modEventBus.addListener(this::addFeaturePacks);
        NeoForge.EVENT_BUS.addListener(this::onAddReloadListeners);
        NeoForge.EVENT_BUS.addListener(AHNetwork::onDatapackSync);
        // Clicks are handled late, so land claims and other protection have had their say first.
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, HardlightUpgradeMenu::onCapacityCardUse);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, dev.oculifelis.appliedhardlight.block.MemoryCards::onUse);
        if (AHFeatures.PRISM_DYE_CARD.on() && AHFeatures.HARDLIGHT_BRIDGES.on()) {
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, dev.oculifelis.appliedhardlight.block.ColorApplicatorClicks::onUse);
        }
        if (AHFeatures.HOLO_CRAFTING.on()) {
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, dev.oculifelis.appliedhardlight.block.HoloPedestalClicks::onLeftClick);
        }
        if (AHFeatures.HOLO_SIGNS.on()) {
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, dev.oculifelis.appliedhardlight.block.HoloSignClicks::onLeftClick);
        }
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOW, dev.oculifelis.appliedhardlight.block.Wrenching::onWrenchUse);
        if (AHFeatures.HARDLIGHT_BRIDGES.on()) {
            NeoForge.EVENT_BUS.addListener(BridgeClaims::onLevelTick);
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload event) -> {
                if (event.getLevel() instanceof net.minecraft.world.level.Level level) BridgeProjectorBlockEntity.forget(level);
            });
        }
        if (AHFeatures.HARDLIGHT_BRIDGES.on()) {
            NeoForge.EVENT_BUS.addListener(dev.oculifelis.appliedhardlight.block.HardlightClimb::onPlayerTick);
        }
    }

    /**
     * One built-in client pack per switched-off group. Each sits on top and swaps that group's guide pages for
     * hidden or trimmed copies, so the guides never show blocks that are not in the game.
     */
    private void addFeaturePacks(AddPackFindersEvent event) {
        for (AHFeatures f : AHFeatures.values()) {
            if (f.on() || !f.hasGuidePack()) continue;
            event.addPackFinders(id("featurepacks/" + f.key()), PackType.CLIENT_RESOURCES,
                    Component.translatable("pack.appliedhardlight.feature_off." + f.key()),
                    PackSource.BUILT_IN, true, Pack.Position.TOP);
        }
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    private void registerUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            if (AHBlocks.BRIDGE_PROJECTOR.isBound()) {
                Upgrades.add(AEItems.CAPACITY_CARD, AHBlocks.BRIDGE_PROJECTOR.get(), BridgeProjectorBlockEntity.CAPACITY_SLOTS);
                Upgrades.add(AEItems.REDSTONE_CARD, AHBlocks.BRIDGE_PROJECTOR.get(), 1);
            }
            if (AHBlocks.HARDLIGHT_EMITTER.isBound())
                Upgrades.add(AEItems.CAPACITY_CARD, AHBlocks.HARDLIGHT_EMITTER.get(), HardlightEmitterBlockEntity.CAPACITY_SLOTS);
            if (AHBlocks.HOLO_CORE.isBound())
                Upgrades.add(AEItems.SPEED_CARD, AHBlocks.HOLO_CORE.get(), dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity.ACCELERATION_SLOTS);
        });
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        if (AHFeatures.OPTICAL_NETWORK.on()) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.HARDLIGHT_EMITTER.get(), (be, ctx) -> be);
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.FLUX_CONDUIT_LENS.get(), (be, ctx) -> be);
        }
        if (AHFeatures.HOLO_CRAFTING.on()) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.HOLO_CORE.get(), (be, ctx) -> be);
            event.registerBlockEntity(AECapabilities.CRAFTING_MACHINE, AHBlockEntities.HOLO_CORE.get(), (be, side) -> be);
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.HOLO_PEDESTAL.get(), (be, ctx) -> be);
        }
        if (AHFeatures.HARDLIGHT_BRIDGES.on()) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.BRIDGE_PROJECTOR.get(), (be, ctx) -> be);
        }
        if (AHFeatures.GRID_HOLOTABLE.on()) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.GRID_HOLOTABLE.get(), (be, ctx) -> be);
        }
        if (AHFeatures.HOLO_SIGNS.on()) {
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.HOLO_SIGN.get(), (be, ctx) -> be);
            event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.HOLO_GRID_PROJECTOR.get(), (be, ctx) -> be);
        }
    }

    private void onAddReloadListeners(AddServerReloadListenersEvent event) {
        event.addListener(id("data_reload"), AHDataReload.LISTENER);
    }
}
