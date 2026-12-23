package dev.oculifelis.appliedhardlight.test;

import dev.oculifelis.appliedhardlight.menu.HardlightUpgradeMenu;
import dev.oculifelis.appliedhardlight.AppliedHardlightMod;
import dev.oculifelis.appliedhardlight.config.AHFeatures;
import dev.oculifelis.appliedhardlight.registry.AHBlockEntities;
import dev.oculifelis.appliedhardlight.registry.AHBlocks;
import dev.oculifelis.appliedhardlight.registry.AHItems;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.RegistryObject;

/**
 * Feature switches in appliedhardlight-common.toml. Runs in the normal GameTest server (all groups on) and alone in
 * runGameTestServerOff (every group off, -Dappliedhardlight.expectAllOff=true), so each check holds either way.
 */
@GameTestHolder("appliedhardlight_cfg")
@PrefixGameTestTemplate(false)
public class FeatureSwitchTests {
    private static final boolean EXPECT_ALL_OFF = Boolean.getBoolean("appliedhardlight.expectAllOff");
    private static final List<String> PAGES = List.of("appliedhardlight-index", "optical-beams", "holographic-crafting",
            "hardlight-bridges", "grid-holotable", "prism-themes", "holo-signs");

    private record Group(AHFeatures feature, List<RegistryObject<?>> holders, List<String> recipes,
                         List<String> advancements, String guidePage) {}

    private static final List<Group> GROUPS = List.of(
            new Group(AHFeatures.OPTICAL_NETWORK, List.of(AHBlocks.HARDLIGHT_EMITTER, AHItems.HARDLIGHT_EMITTER,
                    AHBlockEntities.HARDLIGHT_EMITTER, AHBlocks.FLUIX_MIRROR, AHItems.FLUIX_MIRROR, AHBlockEntities.FLUIX_MIRROR,
                    AHBlocks.FLUX_CONDUIT_LENS, AHItems.FLUX_CONDUIT_LENS, AHBlockEntities.FLUX_CONDUIT_LENS,
                    HardlightUpgradeMenu.CAPACITY),
                    List.of("hardlight_emitter", "fluix_mirror", "flux_conduit_lens"), List.of("optical_bridge"), "optical-beams"),
            new Group(AHFeatures.HOLO_CRAFTING, List.of(AHBlocks.HOLO_CORE, AHItems.HOLO_CORE, AHBlockEntities.HOLO_CORE,
                    AHBlocks.HOLO_PEDESTAL, AHItems.HOLO_PEDESTAL, AHBlockEntities.HOLO_PEDESTAL,
                    HardlightUpgradeMenu.HOLO_CORE, HardlightUpgradeMenu.HOLO_PEDESTAL),
                    List.of("holo_core", "holo_pedestal"), List.of("holo_core"), "holographic-crafting"),
            new Group(AHFeatures.HARDLIGHT_BRIDGES, List.of(AHBlocks.BRIDGE_PROJECTOR, AHItems.BRIDGE_PROJECTOR,
                    AHBlockEntities.BRIDGE_PROJECTOR, AHBlocks.HARDLIGHT_TILE, AHBlocks.HARDLIGHT_BARRIER,
                    HardlightUpgradeMenu.BRIDGE_PROJECTOR),
                    List.of("bridge_projector"), List.of("hardlight_bridge"), "hardlight-bridges"),
            new Group(AHFeatures.GRID_HOLOTABLE, List.of(AHBlocks.GRID_HOLOTABLE, AHItems.GRID_HOLOTABLE, AHBlockEntities.GRID_HOLOTABLE,
                    HardlightUpgradeMenu.GRID_HOLOTABLE),
                    List.of("grid_holotable"), List.of("grid_holotable"), "grid-holotable"),
            new Group(AHFeatures.PRISM_DYE_CARD, List.of(AHItems.PRISM_DYE_CARD),
                    List.of("prism_dye_card"), List.of("prism_theme"), "prism-themes"),
            new Group(AHFeatures.HOLO_SIGNS, List.of(AHBlocks.HOLO_SIGN, AHItems.HOLO_SIGN, AHBlockEntities.HOLO_SIGN,
                    AHBlocks.HOLO_GRID_PROJECTOR, AHItems.HOLO_GRID_PROJECTOR, AHBlockEntities.HOLO_GRID_PROJECTOR,
                    HardlightUpgradeMenu.HOLO_GRID_PROJECTOR),
                    List.of("holo_sign", "holo_grid_projector"), List.of(), "holo-signs"));

    /** Each group's blocks, items, block entities and windows exist exactly when it is on, with its recipes and advancements. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void registryFollowsSwitches(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (Group g : GROUPS) {
            boolean on = g.feature().on();
            if (EXPECT_ALL_OFF && on) {
                helper.fail("Expected every group off but " + g.feature().key() + " is on");
                return;
            }
            for (RegistryObject<?> h : g.holders()) {
                if (h.isPresent() != on) {
                    helper.fail(h.getId() + " registered=" + h.isPresent() + " but " + g.feature().key() + "=" + on);
                    return;
                }
            }
            for (String r : g.recipes()) {
                if (server.getRecipeManager().byKey(AppliedHardlightMod.id(r)).isPresent() != on) {
                    helper.fail("Recipe appliedhardlight:" + r + " present != " + g.feature().key() + "=" + on);
                    return;
                }
            }
            for (String a : g.advancements()) {
                if ((server.getAdvancements().getAdvancement(AppliedHardlightMod.id(a)) != null) != on) {
                    helper.fail("Advancement appliedhardlight:" + a + " present != " + g.feature().key() + "=" + on);
                    return;
                }
            }
        }
        // the bridge and Holo-Core advancements hang off the root, so they stay earnable with the optical network off
        for (String child : List.of("hardlight_bridge", "holo_core")) {
            var adv = server.getAdvancements().getAdvancement(AppliedHardlightMod.id(child));
            if (adv != null && (adv.getParent() == null || !adv.getParent().getId().equals(AppliedHardlightMod.id("root")))) {
                helper.fail("Advancement appliedhardlight:" + child + " should hang off appliedhardlight:root");
                return;
            }
        }
        // the Optic Linker, its recipe and the root advancement stay in every setup
        if (!AHItems.OPTIC_LINKER.isPresent() || server.getRecipeManager().byKey(AppliedHardlightMod.id("optic_linker")).isEmpty()
                || server.getAdvancements().getAdvancement(AppliedHardlightMod.id("root")) == null) {
            helper.fail("Optic Linker, its recipe or the root advancement is missing");
            return;
        }
        // the shared pickaxe tag still loads when it names blocks that are switched off
        if (!Blocks.STONE.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            helper.fail("minecraft:mineable/pickaxe failed to load");
            return;
        }
        if (AHFeatures.OPTICAL_NETWORK.on()
                && !AHBlocks.HARDLIGHT_EMITTER.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            helper.fail("Hardlight Emitter left out of mineable/pickaxe");
            return;
        }
        helper.succeed();
    }

    /** Loot tables take no load conditions here, so drops run through item tags: every machine still drops itself. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void machinesDropThemselves(GameTestHelper helper) {
        var tool = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        for (var block : AHBlocks.BLOCKS.getEntries()) {
            if (List.of(AHBlocks.HARDLIGHT_TILE.getId(), AHBlocks.HARDLIGHT_BARRIER.getId()).contains(block.getId())) continue;
            var drops = net.minecraft.world.level.block.Block.getDrops(block.get().defaultBlockState(), helper.getLevel(),
                    helper.absolutePos(net.minecraft.core.BlockPos.ZERO), null, null, tool);
            if (drops.size() != 1 || !drops.get(0).is(block.get().asItem()) || drops.get(0).getCount() != 1) {
                helper.fail(block.getId() + " drops " + drops);
                return;
            }
        }
        helper.succeed();
    }

    /**
     * Every feature-off pack hides its group's guide page in both guide formats (or, for the optical network, trims it
     * to the Optic Linker), and every page that still shows with this run's switches names only registered items.
     */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void guideHidesSwitchedOffPages(GameTestHelper helper) throws Exception {
        for (Group g : GROUPS) {
            String pack = "/featurepacks/" + g.feature().key();
            if (resource(pack + "/pack.mcmeta") == null) {
                helper.fail("Missing pack " + pack);
                return;
            }
            String fund = resource(pack + "/assets/appliedhardlight/fundamentum/guide/" + g.guidePage() + ".md");
            String ae2 = resource(pack + "/assets/appliedhardlight/ae2guide/" + g.guidePage() + ".md");
            if (fund == null || ae2 == null) {
                helper.fail("Missing guide-off page " + g.feature().key() + "/" + g.guidePage());
                return;
            }
            boolean trimmed = g.feature() == AHFeatures.OPTICAL_NETWORK;
            if (!trimmed && (!fund.contains("unlock: appliedhardlight:feature_off") || ae2.contains("navigation:")
                    || ae2.contains("item_ids:"))) {
                helper.fail("Guide-off page " + g.guidePage() + " still shows in " + g.feature().key());
                return;
            }
            for (String text : List.of(fund, ae2)) {
                for (String id : refs(text)) {
                    if (!id.equals("optic_linker") && !id.equals("feature_off")) {
                        helper.fail("Guide-off page " + g.guidePage() + " in " + g.feature().key() + " names " + id);
                        return;
                    }
                }
            }
        }
        // with this run's switches: a page is the top-most off-pack copy if any, else the base page
        for (String format : List.of("fundamentum/guide", "ae2guide")) {
            for (String page : PAGES) {
                String text = null;
                for (Group g : GROUPS) {
                    if (g.feature().on()) continue;
                    String t = resource("/featurepacks/" + g.feature().key() + "/assets/appliedhardlight/" + format + "/" + page + ".md");
                    if (t != null) text = t;
                }
                if (text == null) text = resource("/assets/appliedhardlight/" + format + "/" + page + ".md");
                if (text == null) {
                    helper.fail("Missing guide page " + format + "/" + page);
                    return;
                }
                if (text.contains("unlock: appliedhardlight:feature_off")) continue;
                if (format.equals("ae2guide") && !text.contains("navigation:")) continue;
                for (String id : refs(text)) {
                    if (!BuiltInRegistries.ITEM.containsKey(AppliedHardlightMod.id(id))) {
                        helper.fail(format + "/" + page + " is visible and names a switched-off item " + id);
                        return;
                    }
                }
            }
        }
        helper.succeed();
    }

    private static List<String> refs(String text) {
        List<String> out = new java.util.ArrayList<>();
        Matcher m = Pattern.compile("appliedhardlight:([a-z_./-]+)").matcher(text);
        while (m.find()) {
            String id = m.group(1);
            // Fundamentum multiblock ids and page links are not items
            if (id.startsWith("guide/") || id.contains("-") || id.endsWith(".md")) continue;
            out.add(id);
        }
        return out;
    }

    private static String resource(String path) throws Exception {
        try (InputStream in = AppliedHardlightMod.class.getResourceAsStream(path)) {
            return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The climbing tick runs on clients that joined a server without bridges, where the tile is not registered. */
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void climbTickWorksWithoutTheTile(GameTestHelper helper) {
        var player = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(helper.getLevel());
        dev.oculifelis.appliedhardlight.block.HardlightClimb.onPlayerTick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(
                net.minecraftforge.event.TickEvent.Phase.END, player));
        helper.succeed();
    }
}
