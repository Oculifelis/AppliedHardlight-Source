---
navigation:
  parent: appliedhardlight:appliedhardlight-index.md
  title: Hardlight Bridges
  icon: appliedhardlight:bridge_projector
  position: 30
item_ids:
- appliedhardlight:bridge_projector
---

# Hardlight Bridges

<BlockImage id="appliedhardlight:bridge_projector" scale="6" />

The **ME Hardlight Bridge Projector** extends a solid translucent walkway across gaps while powered by an ME network. If power drops or the projector is broken, every projected tile retracts cleanly.

<GameScene zoom="3" interactive={true}>
  <ImportStructure src="assets/scenes/bridge.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

* Open the projector to install up to four AE2 **Capacity Cards**. Each card adds one block to each side, for widths of 1, 3, 5, 7, or 9 blocks.
* Sneak-right-click with an empty hand to flip **Redstone Security Gate** mode (active only when powered by redstone instead of disabled by redstone).
* Place it while looking up at a ceiling to project down, or looking down at a floor to project up. Up and down bridges form a wall that players can climb.
* Right-click the projector's front face with a wrench to tilt a level bridge: flat, ramp up, ramp down. A ramp climbs one block for every two blocks out, so players and mobs walk up it without jumping. An up ramp starts at the projector's base, a down ramp at its top.
* Right-click any other face with a wrench to turn the projector to its next direction, including up and down. Sneak-right-click with a wrench to pick it up.

<RecipeFor id="appliedhardlight:bridge_projector" />
