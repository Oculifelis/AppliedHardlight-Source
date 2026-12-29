---
navigation:
  parent: appliedhardlight:appliedhardlight-index.md
  title: Optical Beams & Mirrors
  icon: appliedhardlight:hardlight_emitter
  position: 10
item_ids:
- appliedhardlight:hardlight_emitter
- appliedhardlight:fluix_mirror
- appliedhardlight:optic_linker
- appliedhardlight:flux_conduit_lens
---

# Optical Beams & Mirrors

<BlockImage id="appliedhardlight:hardlight_emitter" scale="6" />

The **ME Hardlight Optical Emitter** bridges two ME networks across open air using a visible light beam. A link carries 8 channels, or 32 with an AE2 **Capacity Card** in the upgrade slot of both Emitters. Each Emitter uses one channel itself. The beam goes dark while the network has no power.

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="assets/scenes/optical_link.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

Use the **Optic Linker** to wire optical links:
1. Sneak-right-click a source Emitter or Fluix Mirror to bind it.
2. Right-click a target Emitter or Fluix Mirror within beam range to connect them.

The Optic Linker also copies colors. Bind any Applied Hardlight block, such as a Holo-Core or Bridge Projector, then right-click another Applied Hardlight block to give it the same color theme. Between two Emitters or Mirrors the click makes a beam link instead. The bound block has to be loaded. There is no other range limit.

Beams are two thin lines with light running along them, in the color of the block that sends them. The server config can change the look of beams for everyone on the server.

Chain **Fluix Relay Mirrors** around corners and through skylights at zero channel cost. Place a **Flux Conduit Lens** along the network to see pixels of light fly off it whenever the contents of ME storage change.

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="assets/scenes/conduit_lens.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

<RecipeFor id="appliedhardlight:optic_linker" />
<RecipeFor id="appliedhardlight:hardlight_emitter" />
<RecipeFor id="appliedhardlight:fluix_mirror" />
<RecipeFor id="appliedhardlight:flux_conduit_lens" />
