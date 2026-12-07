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

The **ME Holo-Core** connects to an ME network and projects active autocrafting jobs in 3D space above its four emitter pylons. Participating Molecular Assemblers sweep curved fluix arcs into the rising scanline while the job builds.

<GameScene zoom="5" interactive={true}>
  <ImportStructure src="assets/scenes/holo_core.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

When a job finishes, right-click the Holo-Core with an empty hand to take the finished item. Sneak-right-click a Holo-Core while it shows a job to cancel that job.

Right-click an idle Holo-Core with any item to loop the 3D laser-print sweep as a display piece. Right-click with an empty hand to clear it.

The Holo-Core also crafts for an adjacent **Pattern Provider**, just like a Molecular Assembler. It takes crafting, smithing and stonecutting patterns and sends the result back to the provider. Right-click it with an empty hand, or with an **Acceleration Card**, to open its 4 card slots. With the same number of cards it crafts 1.25 times as fast as a Molecular Assembler. The server config sets that speed boost.

The **ME Holo-Pedestal** projects a live 3D hologram and stock count for any ME item or fluid. Right-click an empty pedestal with an item to choose what it shows. With a filled bucket, a right-click shows the fluid and a sneak-right-click shows the bucket itself. Left-click to take one item, or sneak-left-click to take a full stack. Right-click with matching items to deposit them. Sneak-right-click with an empty hand to queue an autocraft if a pattern exists.

<GameScene zoom="5" interactive={true}>
  <ImportStructure src="assets/scenes/holo_pedestal.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

<RecipeFor id="appliedhardlight:holo_core" />
<RecipeFor id="appliedhardlight:holo_pedestal" />
