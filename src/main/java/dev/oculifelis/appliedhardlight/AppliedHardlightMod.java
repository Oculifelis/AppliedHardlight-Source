package dev.oculifelis.appliedhardlight;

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
import dev.oculifelis.appliedhardlight.registry.AHItems;
import dev.oculifelis.appliedhardlight.registry.AHParticles;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.resource.PathPackResources;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.registries.RegisterEvent;
import org.slf4j.Logger;

@Mod(AppliedHardlightMod.MOD_ID)
public class AppliedHardlightMod {
    public static final String MOD_ID = "appliedhardlight";
    public static final Logger LOGGER = LogUtils.getLogger();

    public AppliedHardlightMod() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        appeng.api.networking.GridServices.register(dev.oculifelis.appliedhardlight.grid.HardlightTopology.class,
                dev.oculifelis.appliedhardlight.grid.HardlightTopology.class);
        // The feature switches decide registration and Forge reads common configs too late for that, so the file is
        // read right here, before any registry class loads.
        AHConfig.loadFeatures();
        for (AHFeatures f : AHFeatures.values()) {
            if (!f.on()) LOGGER.info("Applied Hardlight feature group '{}' is switched off", f.key());
        }
        AHNetwork.register();
        AHBlocks.BLOCKS.register(modEventBus);
        AHItems.ITEMS.register(modEventBus);
        AHBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        AHCreativeTabs.CREATIVE_TABS.register(modEventBus);
        AHParticles.PARTICLE_TYPES.register(modEventBus);
        HardlightUpgradeMenu.MENUS.register(modEventBus);

        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, AHConfig.SERVER_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, AHConfig.CLIENT_SPEC);

        modEventBus.addListener(this::registerCondition);
        modEventBus.addListener(this::registerUpgrades);
        modEventBus.addListener(this::addFeaturePacks);
        MinecraftForge.EVENT_BUS.addListener(this::onAddReloadListeners);
        MinecraftForge.EVENT_BUS.addListener(AHNetwork::onDatapackSync);
        // Clicks are handled late, so land claims and other protection have had their say first.
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOW, HardlightUpgradeMenu::onCapacityCardUse);
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOW, dev.oculifelis.appliedhardlight.block.MemoryCards::onUse);
        if (AHFeatures.PRISM_DYE_CARD.on() && AHFeatures.HARDLIGHT_BRIDGES.on()) {
            MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOW, dev.oculifelis.appliedhardlight.block.ColorApplicatorClicks::onUse);
        }
        if (AHFeatures.HOLO_CRAFTING.on()) {
            MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOW, dev.oculifelis.appliedhardlight.block.HoloPedestalClicks::onLeftClick);
        }
        if (AHFeatures.HOLO_SIGNS.on()) {
            MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOW, dev.oculifelis.appliedhardlight.block.HoloSignClicks::onLeftClick);
        }
        MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOW, dev.oculifelis.appliedhardlight.block.Wrenching::onWrenchUse);
        if (AHFeatures.HARDLIGHT_BRIDGES.on()) {
            MinecraftForge.EVENT_BUS.addListener(BridgeClaims::onLevelTick);
            MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.level.LevelEvent.Unload event) -> {
                if (event.getLevel() instanceof net.minecraft.world.level.Level level) dev.oculifelis.appliedhardlight.block.entity.BridgeProjectorBlockEntity.forget(level);
            });
        }
        if (AHFeatures.HARDLIGHT_BRIDGES.on()) {
            MinecraftForge.EVENT_BUS.addListener(dev.oculifelis.appliedhardlight.block.HardlightClimb::onPlayerTick);
        }
    }

    /**
     * One built-in client pack per switched-off group. Each sits on top and swaps that group's guide pages for
     * hidden or trimmed copies, so the guides never show blocks that are not in the game.
     */
    private void addFeaturePacks(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        for (AHFeatures f : AHFeatures.values()) {
            if (f.on()) continue;
            String folder = "featurepacks/" + f.key();
            var root = ModList.get().getModFileById(MOD_ID).getFile().findResource(folder);
            Pack pack = Pack.readMetaAndCreate("mod/" + id(folder), Component.translatable("pack.appliedhardlight.feature_off." + f.key()),
                    true, name -> new PathPackResources(name, true, root), PackType.CLIENT_RESOURCES, Pack.Position.TOP, PackSource.BUILT_IN);
            if (pack != null) event.addRepositorySource(packs -> packs.accept(pack));
        }
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }

    /** Forge keeps the conditions in a plain map, so they go in during registration and not while mods load side by side. */
    private void registerCondition(RegisterEvent event) {
        if (event.getRegistryKey().equals(Registries.RECIPE_SERIALIZER)) {
            CraftingHelper.register(FeatureCondition.Serializer.INSTANCE);
        }
    }

    private void registerUpgrades(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            if (AHBlocks.BRIDGE_PROJECTOR.isPresent()) {
                Upgrades.add(AEItems.CAPACITY_CARD, AHBlocks.BRIDGE_PROJECTOR.get(), BridgeProjectorBlockEntity.CAPACITY_SLOTS);
                Upgrades.add(AEItems.REDSTONE_CARD, AHBlocks.BRIDGE_PROJECTOR.get(), 1);
            }
            if (AHBlocks.HARDLIGHT_EMITTER.isPresent())
                Upgrades.add(AEItems.CAPACITY_CARD, AHBlocks.HARDLIGHT_EMITTER.get(), HardlightEmitterBlockEntity.CAPACITY_SLOTS);
            if (AHBlocks.HOLO_CORE.isPresent())
                Upgrades.add(AEItems.SPEED_CARD, AHBlocks.HOLO_CORE.get(), dev.oculifelis.appliedhardlight.block.entity.HoloCoreBlockEntity.ACCELERATION_SLOTS);
        });
    }

    private void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(AHDataReload.THEMES);
        event.addListener(AHDataReload.CRAFT_OVERRIDES);
    }
}
