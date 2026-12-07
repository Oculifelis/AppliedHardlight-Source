# Applied Hardlight (`appliedhardlight`) — v1.0 Merged Design Specification

**Author / Publisher:** Oculifelis  
**Mod ID:** `appliedhardlight`  
**Package Root:** `dev.oculifelis.appliedhardlight`  
**Parent Mod (Required):** Applied Energistics 2 (`ae2`)  
**Target Versions & Loaders:**
- **Primary:** Minecraft `1.21.1` — NeoForge (`21.1.x`, ModDevGradle `2.0.148`) + Fabric (`ae2-fabricated`, Loom)
- **Secondary:** Minecraft `1.20.1` — Forge + Fabric

**CurseForge / Modrinth Tagline:**  
*Beam ME channels and live item packets across open rooms in glowing hardlight, laser-print autocrafts in 3D mid-air, monitor live 3D channel maps, and walk across powered fluix bridges.*

---

## 1. Locked v1.0 Feature List, Progression, Recipes & Balance

### Core Progression
Unlocks as soon as a player crafts **Fluix Crystals**, **Formation/Annihilation Cores**, and an **ME Controller**. Every device crafts purely from AE2 + vanilla materials (`ae2:fluix_crystal`, `ae2:certus_quartz_crystal`, `ae2:smooth_sky_stone_block`, `ae2:quartz_glass`, `ae2:quartz_vibrant_glass`, processors, cores) — zero new ores, ingots, or library mods.

### v1.0 Content Inventory (8 Blocks/Parts + 2 Items)

| # | Registry ID | Role | AE2 Channel | Power Draw |
|---|---|---|---|---|
| 1 | `hardlight_emitter` | Optical ME Transmitter/Receiver. Pairs line-of-sight with another Emitter or Relay Mirror up to **32 blocks** away. Bridges **8 channels** (32 with Dense Upgrade Card) via native `GridHelper.createConnection` and renders live translucent 3D item/fluid packets zipping along the beam whenever items/crafts cross the link. | 1 ch (passes 8 / 32) | 4 AE/t base + 0.25 AE/t per block |
| 2 | `fluix_mirror` | Articulated Sky-Stone & Fluix Relay Mirror. Bounces an active Hardlight ME beam around 90° or 45° corners (up to **4 hops**, 128 blocks total). Rotatable by wrench or right-click. | 0 ch | 2 AE/t when lit |
| 3 | `holo_core` | **ME Holo-Core (3D Hardlight Autocrafting Pedestal).** Hooks into `ICraftingService` on the ME grid to project active autocrafting jobs in open 3D mid-air above its 4 emitter prongs: draws glowing fluix laser arcs from participating `Molecular Assemblers` / `Pattern Providers` within 16 blocks, orbits miniature ingredient holos inside a floating progress ring, and laser-prints the target item layer-by-layer with a rising scanline wireframe. When finished, the completed item hovers in a stasis beam — **right-click to pluck it straight out of mid-air** (or shift-right-click mid-job to cancel). Also accepts up to 4 AE2 Acceleration Cards to act as a 1.25× optical assembler for adjacent Pattern Providers. | 1 ch | 8 AE/t idle, 40 AE/t active |
| 4 | `holo_pedestal` | **World-Space ME Stock Pedestal (Items & Fluids).** Floats a gently rotating translucent 3D hologram of any configured ME **item OR fluid column** with a crisp pixel-font live stock count (`1.4k`, `64 B`). **Left-click** withdraws 1 item/bucket (**Shift+Left-click** withdraws 1 stack); **Right-click** deposits matching held items/fluid container; **Shift+Right-click** with empty hand requests a craft if a pattern exists (zero terminal GUI needed). | 1 ch | 3 AE/t |
| 5 | `bridge_projector` | **ME Hardlight Bridge & Force-Door Emitter.** Projects a walkable, solid translucent hardlight walkway or vertical barrier door up to **24 blocks** straight out (1-wide by default, up to 9 wide with four removable AE2 Capacity Cards). Controlled by Redstone, AE2 Level Emitter, or ME Security access. Blast resistance `24.0` while powered; snaps in/dissolves tile-by-tile at 2 tiles/tick. | 1 ch | 2 AE/t per projected tile |
| 6 | `hardlight_tile` | Non-obtainable projected hardlight surface placed and tracked by `bridge_projector`. Full collision, light level `7`, tinted to the projector's theme preset, drops nothing, auto-clears cleanly on power loss or projector break. | 0 ch | Included in projector |
| 7 | `grid_holotable` | **ME Grid Holotable (Live 3D Channel Map).** Projects a crisp miniature 3D wireframe hologram of the local ME cable & machine network (up to 32×32×32 around the table, scrollable via right-click pan/zoom tiers) color-coded live by channel load: **Certus Cyan** (healthy), **Amber** (≥75% full), **Crimson** (overloaded / missing channel). Lets players spot cable bottlenecks in 2 seconds without tracing walls. | 1 ch | 6 AE/t |
| 8 | `flux_conduit_lens` | **ME Flux Conduit Lens.** Clip-on optical collar mounted onto ME cables or P2P tunnel faces (block/part). Emits visible glowing fluix pulse-streaks whenever items or fluids pass through that branch — live network traffic visualization + industrial eye candy. | 0 ch | 0.5 AE/t |
| 9 | `optic_linker` | Handheld Pairing Tool (`item`). Shift-right-click Emitter/Mirror/Core/Projector to bind source, right-click target to link beam or sync hardlight color theme. Shows floating distance & line-of-sight preview rays while held. | — | — |
| 10 | `prism_dye_card` | Theme Upgrade Card (`item`, data-driven theme component). Slots into any Applied Hardlight block to switch its hardlight palette (Fluix Violet, Certus Cyan, Emerald Grid, Amber Alert, Crimson Lock, Pearl White, or any custom datapack theme). | — | — |

### Recipes (100% AE2 + Vanilla Ingredients)
- **`optic_linker`**: 1 `ae2:fluix_crystal`, 1 `ae2:quartz_glass`, 1 `ae2:calculation_processor`, 2 `minecraft:iron_ingot`.
- **`prism_dye_card`**: 1 `ae2:basic_card` + 1 `ae2:fluix_dust` + 1 `minecraft:amethyst_shard` (shapeless; craft with dyes or pack recipes to set theme).
- **`hardlight_emitter`** (×2): 4 `ae2:smooth_sky_stone_block`, 2 `ae2:quartz_glass`, 2 `ae2:fluix_crystal`, 1 `ae2:engineering_processor`.
- **`fluix_mirror`** (×2): 3 `ae2:smooth_sky_stone_block`, 3 `ae2:quartz_glass`, 2 `ae2:certus_quartz_crystal`, 1 `ae2:logic_processor`.
- **`holo_core`**: 4 `ae2:smooth_sky_stone_block`, 1 `ae2:molecular_assembler`, 2 `ae2:fluix_crystal`, 1 `ae2:engineering_processor`, 1 `ae2:quartz_vibrant_glass`.
- **`holo_pedestal`**: 3 `ae2:smooth_sky_stone_block`, 2 `ae2:quartz_glass`, 1 `ae2:annihilation_core`, 1 `ae2:formation_core`, 1 `ae2:calculation_processor`.
- **`bridge_projector`**: 4 `ae2:smooth_sky_stone_block`, 2 `ae2:quartz_vibrant_glass`, 2 `ae2:fluix_crystal`, 1 `ae2:formation_core`.
- **`grid_holotable`**: 4 `ae2:smooth_sky_stone_block`, 2 `ae2:quartz_glass`, 1 `ae2:calculation_processor`, 1 `ae2:logic_processor`, 1 `ae2:fluix_crystal`.
- **`flux_conduit_lens`** (×4): 2 `ae2:quartz_glass`, 2 `ae2:fluix_dust`, 1 `minecraft:iron_nugget`.

### Balance & Performance Rules
- **Packet VFX Rate Cap:** Max `6` simultaneous flying holographic item packets per Emitter beam; bursts brighten the core ribbon rather than spawning unbounded packets.
- **Holotable Snapshot Cadence:** Rebuilds the miniature 3D cable topology mesh lazily every 40 ticks (or on grid topology event) and caches vertex data client-side — near-zero render cost.
- **Line-of-Sight & Bridge Safety:** Emitters pass through `#appliedhardlight:beam_passable` (glass, quartz glass, iron bars, hardlight tiles). Bridges never overwrite non-replaceable blocks.

---

## 2. Complete Asset & VFX Manifest (Vanilla-Consistent 16x Craft)

100% original 16x art matched cleanly to AE2's dark smooth sky-stone chassis, chamfered dark-steel trim, recessed crystal vents, and glowing fluix/certus optics (never reusing AE2's ARR textures).

### Models & 16x Textures
1. **`hardlight_emitter`** — 6-way directional sky-stone base, 4 steel focusing fins, recessed fullbright crystal lens (`sky_chassis_side.png`, `sky_chassis_top.png`, `emitter_lens.png`, `emitter_core_emissive.png`).
2. **`fluix_mirror`** — Yoke-mounted tilting hexagonal crystal mirror on sky-stone plinth; yaw/pitch smoothly tracks its linked beam target (`mirror_frame.png`, `mirror_glass.png`).
3. **`holo_core`** — Open 1×1×1 pedestal with 4 angled corner laser pylons + central stasis ring (`cradle_base.png`, `cradle_pylon.png`, `cradle_glow_emissive.png`).
4. **`holo_pedestal`** — Tapered half-height sky-stone lectern with upward crystal ring (`pedestal_side.png`, `pedestal_top.png`, `pedestal_ring_emissive.png`).
5. **`bridge_projector`** — Slotted sky-stone emitter housing with a front projection slit and four flush, emissive lid indicators (`projector_front.png`, `projector_side.png`, `projector_slit_emissive.png`).
6. **`hardlight_tile`** — Translucent animated 8-frame 16×16 scanline/hex-edge field texture (`hardlight_field.png`).
7. **`grid_holotable`** — Low 1×1 sleek sky-stone projection table with recessed glass well and 4 corner node emitters (`holotable_top.png`, `holotable_side.png`, `holotable_glow_emissive.png`).
8. **`flux_conduit_lens`** — Slim snap-on crystal ring collar (`lens_collar.png`, `lens_glow_emissive.png`).
9. **`optic_linker`** & **`prism_dye_card`** — Crisp 16×16 item sprites (`prism_dye_card` uses tintable `layer1`).

### Custom Render Passes, Shaders & Particles
- **Unified Additive Hologram & Beam Pipeline (Iris/Sodium-Safe):** Standard `RenderType` additive translucent quads + crisp scanline UV scroll (zero fragile core shaders that break under Iris).
- **Hardlight Beam & Flying Item Packets (`HardlightBeamBER`):** Dual-layer white-core + theme-tinted outer beam ribbon + scaled (`0.38×`) glowing 3D item/fluid packet ghosts with 4×4 additive pixel trail sparks.
- **3D Layer-by-Layer Laser Printing (`HoloCoreBER`):** Renders the active crafting output's 3D model rising through a glowing horizontal laser scan plane with 4 corner pylon beams tracking the print height, orbiting translucent sub-ingredients, a crisp world-space circular progress ring, and fluix laser arcs sweeping in from nearby Molecular Assemblers/Pattern Providers. Flashes white-fluix on completion and holds the item in a gentle stasis hover.
- **Live 3D Grid Wireframe (`GridHolotableBER`):** Scaled (`1/32`) glowing voxel-wireframe cubes/lines of nearby ME cables and machines colored live by channel usage (`cyan` / `amber` / `crimson`).
- **Fluid Column Holo (`HoloPedestalBER`):** Renders animated translucent tinted fluid columns for AE2 fluid keys alongside rotating 3D item holos and crisp pixel-font numerals.
- **Audio Cues:** Subtle pitched vanilla/amethyst chimes on beam link, print finish, and bridge extend/retract.

---

## 3. Data-Driven Architecture (Headline Modpack Feature)

1. **Hardlight Themes (`data/<ns>/appliedhardlight/themes/<id>.json`):**
   ```json
   {
     "core_color": "#E6FFFF",
     "glow_color": "#7A5CFF",
     "scanline_speed": 1.0,
     "packet_trail_color": "#B388FF",
     "crafting_item": "ae2:fluix_dust"
   }
   ```
   Ships 6 built-in themes (`fluix`, `certus`, `emerald`, `amber`, `crimson`, `pearl`).
2. **Trophy Craft Overrides (`data/<ns>/appliedhardlight/craft_overrides/<id>.json`):**
   ```json
   {
     "item": "minecraft:nether_star",
     "scale": 1.65,
     "theme": "amber",
     "extra_beam_arcs": true,
     "completion_burst": "epic"
   }
   ```
   Lets modpack authors give endgame items (e.g., pack stars, quantum cores) dramatic oversized 3D print animations over the `holo_core`.
3. **Tags:**
   - `#appliedhardlight:beam_passable` (glass, quartz glass, iron bars, hardlight tiles)
   - `#appliedhardlight:bridge_replaceable` (air variants)
   - `#appliedhardlight:holo_pedestal_blacklist` (items barred from one-click pedestal crafting)
4. **Config (`appliedhardlight-server.toml` & `appliedhardlight-client.toml`):**
   - Server: `maxBeamRange` (`32`), `maxMirrorHops` (`4`), `maxBridgeSpan` (`24`), `holotableScanRadius` (`16`), `cradleSpeedMultiplier` (`1.25`), power draw & channel cost toggles.
   - Client: `maxVisiblePacketsPerBeam` (`6`), `beamBloomIntensity` (`1.0`), `enableAssemblerArcs` (`true`), `pedestalTextScale` (`1.0`).

---

## 4. Architecture, Loader Plan & AE2 API Integration

- **Layout:** Clean `neoforge-1.21.1/` flagship build first (with pure logic/codec/math cleanly separated so `fabric-1.21.1/` and `forge-1.20.1/` ports require minimal glue).
- **AE2 API Hooks (MIT `appeng.api`):**
  - `IInWorldGridNodeHost`, `IManagedGridNode`, `GridHelper.createManagedNode`, `GridHelper.createConnection` (native channel bridging for `hardlight_emitter`), `GridFlags.REQUIRE_CHANNEL` / `DENSE_CAPACITY`.
  - `ICraftingService` (`getCpus()`, active job output/progress/ingredients, `isCraftable`, `beginCraftingCalculation`, `submitJob`) for `holo_core` and `holo_pedestal`.
  - `IStorageService` (`AEItemKey`, `AEFluidKey`, `MEStorage.extract/insert`) for `holo_pedestal` (items + fluids).
  - `IGrid.getNodes()` / `IGridNode.getGrid()` / `IPathingService` for `grid_holotable` live 3D channel load inspection.
  - `IEnergyService` (`extractAEPower`) + security check for `bridge_projector`.

---

## 5. Branding Direction

- **Visual Identity:** Technical-minimalist obsidian slate (`#11131A`) + crisp 16x pixel-art fluix-cyan geometric light beams, clean geometric wordmark (`APPLIED HARDLIGHT`), Oculifelis presentation.
- **Icon Concept (400×400):** Front-on crisp pixel-art Optical Emitter at the base beaming a split fluix/cyan hardlight ray into a half-printed glowing 3D wireframe cube above a sleek sky-stone pedestal.
- **Hero Showcase Shots & Clips (CurseForge / Modrinth):**
  1. **15s Hero Clip:** Request craft at a Holo-Pedestal → fluix arcs shoot from Assemblers into the central Holo-Core → laser-prints a 3D item inside an orbiting progress ring → player plucks it straight out of mid-air.
  2. **Open-Hall Beam Clip (10s):** Glowing hardlight beams bounce across a cathedral workshop through Fluix Mirrors carrying translucent item packets (zero ceiling cable spaghetti).
  3. **Hardlight Bridge Clip (8s):** Lever flips → cyan ME Hardlight Bridge snaps tile-by-tile across a base chasm.
  4. **Grid Holotable Diagnostic Shot:** Close-up of a glowing 3D miniature wireframe of a multi-floor ME base with an amber/red bottleneck highlighted clearly.
  5. **Holo-Pedestal Wall Shot:** Row of glowing item & fluid pedestals with live counts + 6 theme palettes side by side.

---

## 6. Milestone Checklist

- [ ] **M0 — API & Build Harness Verification:** Lock verified AE2 `1.21.1` NeoForge (+ `1.20.1` Forge) Maven coordinates and `appeng.api` signatures; confirm clean `./gradlew compileJava`.
- [ ] **M1 — Art & VFX Pass:** Produce all 10 original 16x textures/models and verify clean pixel contrast against AE2 sky-stone and fluix.
- [ ] **M2 — Optical Link & Bridge Slice:** Implement `hardlight_emitter`, `fluix_mirror`, `optic_linker`, `bridge_projector`, `hardlight_tile`, `flux_conduit_lens`, native channel bridging, and beam/packet BER.
- [ ] **M3 — Holo-Core, Pedestal & Holotable:** Implement `holo_core` 3D laser-printing + assembler arcs, `holo_pedestal` (items + fluids + craft), `grid_holotable` 3D channel wireframe, `prism_dye_card`, and datapack themes & trophy overrides.
- [ ] **M4 — Automated Verification & Survival Playtest:** Run headless recipe/GameTest suite and full survival playthrough on `1.21.1` NeoForge.
- [ ] **M5 — Ports & Release Kit:** Port to `1.21.1` Fabric + `1.20.1` Forge, verify page copy and assets, and stage release packages for publishing.
