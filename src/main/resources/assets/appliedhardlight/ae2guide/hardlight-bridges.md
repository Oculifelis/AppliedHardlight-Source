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
* Sneak-right-click its front face with an empty hand to switch between three modes:
  * **Bridge** (the default): a walkway, or a climbable wall when it projects up or down.
  * **Barrier**: the same shape, as a hex field. Mobs, arrows and players from outside the network are stopped; players who own a part of the projector's ME network walk through. A projector facing up or down makes a standing wall, a level one makes a flat field.
  * **Room seal**: place the projector inside a closed room. It finds every doorway, window hole and gap in the walls, floor and ceiling and fills each with the same field. The projector's front glows amber while the room is not closed.
* Sneak-right-click any other face with an empty hand to flip **Redstone Security Gate** mode (active only when powered by redstone instead of disabled by redstone). Every mode follows it.
* Place it while looking up at a ceiling to project down, or looking down at a floor to project up. Up and down bridges form a wall that players can climb.
* Right-click with a wrench to turn the projector to its next direction, including up and down. Sneak-right-click with a wrench to pick it up.

<RecipeFor id="appliedhardlight:bridge_projector" />
