# Aster's Astral Projection

A Minecraft mod about leaving your body and bending the world by will: astral projection, telekinesis, flight, rift gates and more, all cast from a grimoire that floats over your hand.

Mod id `asterian_astral`. Built for **NeoForge 1.21.1** and **Forge 1.20.1** from one source tree. Needed on both client and server.

## What it does

| Art | What you get |
| --- | --- |
| Grimoire | Every art in a floating book: point at a sigil to read about it, let go to cast it. Later pages are yours to write notes in. A controller gets a power wheel instead. |
| Astral Projection | Meditate to slip out of your body. You stay tied to it by a silver cord and can sink through the astral, etheric and physical planes. |
| Meditation | Sit still to gather focus. The more you meditate, the higher your level and focus cap, and the stronger every art becomes. |
| Telekinesis | Grab blocks, creatures and dropped items, move them, throw them, or pull an item straight into your inventory. A burst tears up a ring of blocks around you. |
| Telekinetic Flight | Fly without wings, with a boost, its own poses and a soft landing when you let go. |
| Telekinetic Shield | A shell of force paid for in focus. |
| Teleport | By sight, from a view of the sky, or to another player. |
| Rift Gates | Two linked gates that show the other side and carry players, items and thrown blocks. |
| Gravity Shift | Turn gravity up, down or sideways in an area. |
| Black Hole / White Hole | One swallows what is near, the other throws it away. Taking blocks can be switched off. |
| Astral Double | A glowing copy that draws mobs away; swap places with it. |
| Astral Pocket | A private starry space, reached while projecting, that keeps what you leave in it. |
| Extra Sensory Perception | Creatures glow through walls, by kind; sparkling threads lead to items. |
| Star Mending | Heal yourself or a friend through a thread of light. |
| Possession | While projecting, step into the empty body of another projecting player. |
| Dream Walking | Visit a sleeping player's dream. |
| Group Meditation | Players meditating together gain focus and levels faster. |
| Constellation Tree | Spend levels by lighting stars in a sky you look around in. |

Works with shader packs (Iris), Sodium, Distant Horizons, Controlify, Better Combat, Custom Player Models and Entity Model Features when they are installed. None of them is required and none is included.

## Layout

| Folder | Holds |
| --- | --- |
| `neoforge-1.21.1/src` | The source. Edit here. |
| `neoforge-1.21.1/dev` | Test driver that is only built into the test jar (`tools/TESTING.md`). |
| `forge-1.20.1/src` | Generated from the 1.21.1 source by `tools/port120.py`, plus a few hand-written files (entry point, network, mixins). |
| `common-res` | Textures, models, sounds, shaders and language files shared by both versions. |
| `tools` | Port script, art generators, test scenes, the preview video script. |
| `blockbench` | The grimoire as a Blockbench model (`tools/make_grimoire_bbmodel.py` writes it). |

## Building

The build does not use Gradle. `build.sh` compiles against the game jars of an existing Prism Launcher install and a few compile-only mod jars, so the paths at the top of the script have to be changed to match your machine before it will run.

```
python tools/port120.py     # after editing the 1.21.1 source
./build.sh 121              # dist/asterian_astral-…-neoforge-1.21.1.jar
./build.sh 120              # dist/asterian_astral-…-forge-1.20.1.jar
./build.sh test             # 1.21.1 jar with the test driver
```

## Licence

MIT, see `LICENSE`.
