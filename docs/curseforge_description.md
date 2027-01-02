# Susy Plus Plus

Susy Plus Plus (SUSY++) is a lightweight add-on mod made for the **SUSY** modpack.

You can also run it outside SUSY by enabling `vanillaGtCompat` in the config (note: the Wireless Energy Transmission Tower is disabled in that mode).

The mod does not alter the normal SUSY progression. Every feature has its own independent toggle (defaults listed below), and disabling one turns it off completely.

## Requirements

- **Minecraft 1.12.2**, **Forge 14.23.5.2847**
- **GregTech CE: Unofficial 2.8.x** (required)
- **MixinBooter** (required)
- Optional integrations (patches only activate when the corresponding mod is installed): XNet, HoloInventory, Industrial Renewal

## Feature Overview

| Feature | Description | Crafting Voltage | Config | With `vanillaGtCompat` |
| --- | --- | --- | --- | --- |
| **Battery Case** (item) | Portable battery holder / power item, supports the Baubles accessory slot. Nesting (battery cases inside battery cases) is off by default; battery count (default 4) is configurable. | MV | Default On | On |
| **Configurator** (item) | Adjusts machine auto-output sides (item/fluid separately), copies machine configurations, toolbox functions (including a DASII-like "no duplicate inputs" rule), edits container capacity (up to its original maximum), and renames machines. | LV | Default On | On |
| **Trolley** (item) | Moves machines around, similar to the JABBA trolley. | LV | Default On | On |
| **Waterproof Spray Can** (item) | Makes machines immune to water, rain, and terrain explosions. | HV | Default On | On (different recipe) |
| **Steam Pump** (item / cover) | Like GTNH's steam valve: high throughput, steam only. | LV | Default On | On |
| **Low / High Pressure Steam Pipes** | High-throughput pipes that carry steam only. | Steam | Default On | On |
| **Storage Scanner** (machine) | An enhanced version of RFTools' Storage Scanner: supports containers not placed by players, and storage access (no item grid in the UI — pair it with an Assembly Station or AE). | MV | Default On | On |
| **Fluid Samples Storage** (machine) | MV / HV / EV versions of SUSY's Fluid Samples Storage. | MV / HV / EV | Default On | Off |
| **Fluid / Item Valves** (machine) | Open/close fluid or item lines without extracting. The Industrial Renewal fluid valve has an unlimited extraction rate (same as Industrial Renewal's own fluid valve). | LV / HV | Default On | On |
| **Electric Grinder** (multiblock) | Electric version of the Steam Grinder with 32 parallel recipes; uses the vanilla Macerator recipe map. | LV | Default On | On |
| **Multiblock Tank / Crate** (multiblock) | LV / HV / EV versions of GT's steel multiblock tanks (removed after 1.1.0), plus multiblock single-item storage crates and their LV / HV / EV versions. | LV / HV / EV | Default On | On |
| **Reinforced Primitive Blast Furnace** (multiblock) | A Primitive Blast Furnace that can use the Warehouse's PBF (4 parallel recipes built in). | Steam | Default On | On |
| **Wireless Energy Transmission Tower** (multiblock) | Charges battery boxes remotely using "marked drones". | HV | Default On | Off |
| **GTCEu Enhancements** | Right-click a tape-packed crate in your inventory to open it directly; Sneak + Right-click toggles automatic pickup into the crate and voiding of overflow items. | — | Default On | On |
| **XNet Patch** | English + Chinese localization for XNet controller hard-coded text. | — | Default On | On |
| **Industrial Renewal Patch** | Fixes Industrial Renewal Storage so breaking a stacked unit no longer drops every item in the stack. | — | Default On | On |
| **Industrial Renewal Fluid Tank Tweaks** | Removes the Fluid Tank's hardcoded 1000 mB/t output limit and adds a GTCEu multiblock-tank-style GUI on right-click (bucket fill/empty supported). | — | Default On | Off |
| **HoloInventory Patch** | Fixes machine names not being displayed correctly. | — | Default On | On |
| **Rubber Pipe Tweaks** | Rebalances rubber pipe throughput. | — | Default Off | Off |
| **Pyrotech Recipes** | Adds a few Pyrotech recipes to GT machines. | — | Default On | Off |

## Configuration

Config file: `config/susyplusplus.cfg` (load-time toggles — restart the game after editing).

## Usage Guides

### Configurator

1. Open its UI with **Shift + V**;
2. Select a mode in the Configurator UI;
3. Adjust a machine's auto-output side: **Shift + Right-click** the machine to open the configuration UI;
4. Copy configuration: **Shift + Right-click** a machine to copy, then **Right-click** another machine to paste;
5. Toolbox functions: toggle machines on/off, toggle machine sounds, block/allow input on output hatches, multiblock maintenance, and transformer step-up / step-down.

### Wireless Energy Transmission Tower

1. Rename a **Susy-Core Cargo Drone** in an anvil to coordinates, e.g. `120 64 -350` (also accepts `120,64,-350`, `x120 y64 z-350`, etc.);
2. Put the renamed drone into the Input Bus — the item name is the coordinate, read directly by the machine (up to 9 targets);
3. Put batteries in the Input Bus as well: total battery capacity = the controller's energy cap (up to 16 batteries count toward capacity), and transmission voltage = the **lowest** battery voltage (use low-voltage batteries to charge low-voltage machines);
4. The controller has two ways to gain energy: an Energy Hatch (from the power grid) and discharging batteries from the bus;
5. Once a target machine's energy falls below 50%, a transmission automatically starts.

## Languages & Compatibility

- **Languages:** Full Simplified Chinese and English support.
- **Platform:** Minecraft 1.12.2, Forge 14.23.5.2847, GTCEu 2.8.x.

## Links & License

- Source / Issues: https://github.com/SiO-0/susy-plusplus
- License: GNU Lesser General Public License v3.0 (LGPL-3.0); parts derived from the CleanroomMC TemplateDevEnv remain MIT (see `LICENSE-TemplateDevEnv-MIT.txt`).
- Thanks to GTCEu, Dank Storage, and Industrial Renewal for reference implementations.
