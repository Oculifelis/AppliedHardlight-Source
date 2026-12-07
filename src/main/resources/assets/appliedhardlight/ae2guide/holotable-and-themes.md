---
navigation:
  parent: appliedhardlight:appliedhardlight-index.md
  title: Holotable & Themes
  icon: appliedhardlight:grid_holotable
  position: 40
item_ids:
- appliedhardlight:grid_holotable
- appliedhardlight:prism_dye_card
---

# Grid Holotable & Prism Themes

<BlockImage id="appliedhardlight:grid_holotable" scale="6" />

The **ME Grid Holotable** renders a live 3D topological map of connected ME nodes and cable edges colored by channel load: cyan for light load, amber for busy branches, and crimson for saturated runs. Right-click to cycle zoom (1x, 1.5x, 2.0x).

<GameScene zoom="4" interactive={true}>
  <ImportStructure src="assets/scenes/holotable.snbt" />
  <IsometricCamera yaw="195" pitch="30" />
</GameScene>

Sneak-right-click with a **Prism Theme Card** in air to cycle through built-in and datapack color themes (Fluix, Certus, Emerald, Amber, Crimson, Pearl), then right-click any Applied Hardlight block to recolor its beams and holograms.

<RecipeFor id="appliedhardlight:grid_holotable" />
<RecipeFor id="appliedhardlight:prism_dye_card" />
