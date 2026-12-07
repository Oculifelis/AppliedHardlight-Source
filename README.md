# Applied Hardlight

Use the Fundamentum guide key (G by default) to open this mod’s illustrated guide. Look up a covered item by pressing the same key over it in an inventory. The same subjects also appear in AE2’s GuideME guide.

Applied Hardlight is an Applied Energistics 2 addon with seven blocks and two tools that put the ME network out in the open. Light beams carry channels across open rooms, running autocrafts show up as holograms, powered hardlight bridges can be walked on, and a holotable draws a live 3D map of the network.

Version 1.0.3.1 for Minecraft 1.21.1 (NeoForge).

**Requires [Applied Energistics 2](https://www.curseforge.com/projects/223794) and [GuideME](https://www.curseforge.com/projects/1173950).** AE2 19.2.20 or newer on Minecraft 1.21.1, or AE2 26.1.13-beta or newer on 26.1.2. NeoForge.

Packs can change much of it without code.

- Datapacks add color themes and set how any item looks when the Holo-Core prints it.
- Tags set which blocks beams pass through and which blocks bridges can fill.
- Configs set beam range, mirror hops, bridge length, power use, holotable range and the Holo-Core crafting speed.

## Beams and mirrors

Two Hardlight Optical Emitters joined with the Optic Linker carry ME channels through open air, up to 32 blocks per hop. Fluix Relay Mirrors bend the beam around corners, up to four in a row, and use no channels. An emitter carries 8 channels, or 32 with an AE2 Capacity Card. Items moving through the network fly along the beam as small glowing packets. Beams pass through glass, quartz glass and iron bars.

The ME Flux Conduit Lens fits onto an AE2 cable, lines up with it and sends out a ring of light whenever items go in or out of storage.

## Holo-Core and Holo-Pedestal

The ME Holo-Core shows the network's running autocraft as a hologram above its four pylons. A band of light rises through it as the job progresses, and busy Molecular Assemblers nearby send arcs of light into it. The finished item waits in the hologram to be picked up. When nothing is crafting, any item can be put on show instead.

Placed next to a Pattern Provider, the Holo-Core also crafts like a Molecular Assembler. It holds up to 4 AE2 Acceleration Cards and crafts 1.25 times as fast as an assembler with the same cards.

The ME Holo-Pedestal shows one stored item or fluid as a hologram with a live count. Players can take items from it or put them back without opening a terminal. It can also start an autocraft.

## Hardlight bridges

The ME Hardlight Bridge Projector builds a solid walkway of hardlight up to 24 blocks long while the network powers it. The tiles join into one see-through surface. An AE2 Capacity Card makes it 3 blocks wide. Pointed up or sideways, it works as a wall or a door. Redstone switches it off, or with a sneak-right-click it only switches on with redstone. When power drops, the bridge is gone.

## Grid Holotable and themes

The ME Grid Holotable draws a small 3D wire map of every ME node within 16 blocks. Nodes and cables glow cyan, amber or crimson by how many channels they use. Right-click cycles three zoom levels.

The Prism Theme Card recolors the beams and holograms of any Applied Hardlight block. A block's color can also be copied to another with the Optic Linker. Six themes come built in (Fluix, Certus, Emerald, Amber, Crimson and Pearl). Datapacks can add more. Every block has its own page in the AE2 guide.

<details>
<summary>For pack makers</summary>

- Theme files in `data/<namespace>/appliedhardlight/themes/` set the core color, glow color, scanline speed and packet trail color.
- Files in `data/<namespace>/appliedhardlight/craft_overrides/` set the hologram size and theme the Holo-Core uses for one item.
- The `#appliedhardlight:beam_passable` block tag lists blocks beams can pass through.
- The `#appliedhardlight:bridge_replaceable` block tag lists blocks a bridge can fill.
- The `#appliedhardlight:holo_pedestal_blacklist` item tag lists items pedestals won't request crafts for.
- The server config sets beam range, mirror hops, bridge length, power draw, holotable scan radius and the Holo-Core crafting speed boost.
- The client config sets packets shown per beam, beam glow, assembler arcs, pedestal text size, the effect around shown items (soft glow, small sparkles or none) and whether the floating rings show.

</details>

---

Made by Oculifelis. MIT License.
