---
navigation:
  parent: appliedhardlight:appliedhardlight-index.md
  title: Grid Holotable
  icon: appliedhardlight:grid_holotable
  position: 40
item_ids:
- appliedhardlight:grid_holotable
---

# Grid Holotable

<BlockImage id="appliedhardlight:grid_holotable" scale="6" />

The **ME Grid Holotable** renders a live 3D topological map of connected ME nodes and cable edges colored by channel load: cyan for light load, amber for busy branches, and crimson for full ones. It maps up to 256 nodes, nearest first, and the header shows 256+ when more are in range. Right-click it to open its window, where the zoom button steps through 1x, 1.5x and 2.0x. A right-click on the button steps back. It needs no channel.

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="assets/scenes/holotable.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

<RecipeFor id="appliedhardlight:grid_holotable" />
