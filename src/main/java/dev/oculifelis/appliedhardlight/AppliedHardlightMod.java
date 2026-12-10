package dev.oculifelis.appliedhardlight;

import appeng.api.AECapabilities;
import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import com.mojang.logging.LogUtils;
import dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity;
import dev.oculifelis.appliedhardlight.block.entity.HardlightEmitterBlockEntity;
import dev.oculifelis.appliedhardlight.config.AHConfig;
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
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import org.slf4j.Logger;

@Mod(AppliedHardlightMod.MOD_ID)
public class AppliedHardlightMod {
    public static final String MOD_ID = "appliedhardlight";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AppliedHardlightMod(IEventBus modEventBus, ModContainer modContainer) {
        AHDataComponents.DATA_COMPONENTS.register(modEventBus);
        AHBlocks.BLOCKS.register(modEventBus);
        AHItems.ITEMS.register(modEventBus);
        AHBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        AHCreativeTabs.CREATIVE_TABS.register(modEventBus);
        AHParticles.PARTICLE_TYPES.register(modEventBus);
        HardlightUpgradeMenu.MENUS.register(modEventBus);

        modContainer.registerConfig(ModConfig.Type.SERVER, AHConfig.SERVER_SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, AHConfig.CLIENT_SPEC);

        modEventBus.addListener(this::registerCapabilities);
        modEventBus.addListener(this::registerUpgrades);
        modEventBus.addListener(AHNetwork::registerPayloads);
        NeoForge.EVENT_BUS.addListener(this::onAddReloadListeners);
        NeoForge.EVENT_BUS.addListener(AHNetwork::onDatapackSync);
        NeoForge.EVENT_BUS.addListener(BridgeClaims::onLevelTick);
        NeoForge.EVENT_BUS.addListener(HardlightUpgradeMenu::onCapacityCardUse);
        NeoForge.EVENT_BUS.addListener(dev.oculifelis.appliedhardlight.block.HoloPedestalBlock::onSneakBucketUse);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, dev.oculifelis.appliedhardlight.block.BridgeProjectorBlock::onWrenchUse);
        NeoForge.EVENT_BUS.addListener(dev.oculifelis.appliedhardlight.block.HardlightClimb::onPlayerTick);
        dev.oculifelis.appliedhardlight.gametest.AppliedHardlightGameTests.init(modEventBus);
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    private void registerUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            Upgrades.add(AEItems.CAPACITY_CARD, AHBlocks.BRIDGE_PROJECTOR.get(), BridgeProjectorBlockEntity.CAPACITY_SLOTS);
            Upgrades.add(AEItems.CAPACITY_CARD, AHBlocks.HARDLIGHT_EMITTER.get(), HardlightEmitterBlockEntity.CAPACITY_SLOTS);
            Upgrades.add(AEItems.SPEED_CARD, AHBlocks.HOLO_CORE.get(), dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity.ACCELERATION_SLOTS);
        });
    }

    private void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.HARDLIGHT_EMITTER.get(), (be, ctx) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.HOLO_CORE.get(), (be, ctx) -> be);
        event.registerBlockEntity(AECapabilities.CRAFTING_MACHINE, AHBlockEntities.HOLO_CORE.get(), (be, side) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.HOLO_PEDESTAL.get(), (be, ctx) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.BRIDGE_PROJECTOR.get(), (be, ctx) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.GRID_HOLOTABLE.get(), (be, ctx) -> be);
        event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, AHBlockEntities.FLUX_CONDUIT_LENS.get(), (be, ctx) -> be);
    }

    private void onAddReloadListeners(AddServerReloadListenersEvent event) {
        event.addListener(id("data_reload"), AHDataReload.LISTENER);
    }
}
