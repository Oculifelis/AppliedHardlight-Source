---
navigation:
  parent: appliedhardlight:appliedhardlight-index.md
  title: Holo-Core & Pedestals
  icon: appliedhardlight:holo_core
  position: 20
item_ids:
- appliedhardlight:holo_core
- appliedhardlight:holo_pedestal
---

# Holo-Core & Holo-Pedestals

<BlockImage id="appliedhardlight:holo_core" scale="6" />

The **Holo-Core** connects to an ME network and projects active autocrafting jobs in 3D space above its four emitter pylons. Participating Molecular Assemblers sweep curved fluix arcs into the rising scanline while the job builds. Like a Molecular Assembler, it needs no channel.

<GameScene zoom="5" interactive={true}>
  <ImportStructure src="assets/scenes/holo_core.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

Right-click the Holo-Core to open its window. While it shows a job, the cancel button on the window's left edge cancels that job. When a job finishes, the finished item waits in the window's output slot, and taking it pulls one from ME storage.

An item set in the window's display slot loops the 3D laser-print sweep as a display piece while no job runs. The item is not used up. A craft that finishes shows first for ten seconds. Click the slot with an empty hand to clear it.

The Holo-Core also crafts for an adjacent **Pattern Provider**, just like a Molecular Assembler. It takes crafting, smithing and stonecutting patterns and sends the result back to the provider. Its window also holds 4 **Acceleration Card** slots. With the same number of cards it crafts 1.25 times as fast as a Molecular Assembler. An assembler takes a fifth card, and with all five it is faster than a full Holo-Core. The server config sets the speed boost.

The **ME Holo-Pedestal** projects a live 3D hologram and stock count for any ME item or fluid. It works like an AE2 Conversion Monitor and uses one channel. Right-click an empty pedestal with an item to choose what it shows, or with a filled bucket to show the fluid. Right-click with matching items to deposit them. Left-click takes a full stack, sneak-left-click takes one. In creative mode those clicks do not break a pedestal that shows an item. Without power or a channel it shows nothing. Right-click with an empty hand to open its window, where the slot sets the shown stack (a bucket there shows the bucket itself) and the craft button opens AE2's own crafting window when a pattern exists.

<GameScene zoom="5" interactive={true}>
  <ImportStructure src="assets/scenes/holo_pedestal.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

<RecipeFor id="appliedhardlight:holo_core" />
<RecipeFor id="appliedhardlight:holo_pedestal" />
