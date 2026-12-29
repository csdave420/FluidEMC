# Fluid EMC

A ProjectE addon for Minecraft 1.20.1 (Forge 47.4.29) that turns fluids into EMC, and EMC back into fluids.

**[Download Fluid EMC 1.3.0](https://github.com/csdave420/FluidEMC/raw/main/builds/1.3.0/fluidemc-1.20.1-1.3.0.jar)** · [All builds](builds) · [Changelog](CHANGELOG.md)

![The Fluid EMC Link: four blocks, three of them showing the fluid they send out, and the menu to pick a fluid](docs/images/fluid-emc-link.png)

| Block | What it does |
| --- | --- |
| [Fluid Transmuter](#the-fluid-transmuter) | Burns fluids for EMC |
| [Fluid Table](#the-fluid-table) | A Transmutation Table for fluids |
| [Fluid EMC Link](#the-fluid-emc-link) | Lets pipes and AE2 buy and sell fluids for your EMC |

## Installing

1. Install Forge for Minecraft 1.20.1 and [ProjectE](https://www.curseforge.com/minecraft/mc-mods/projecte).
2. Download [fluidemc-1.20.1-1.3.0.jar](https://github.com/csdave420/FluidEMC/raw/main/builds/1.3.0/fluidemc-1.20.1-1.3.0.jar) and put it in your `mods` folder.
3. Remove any older Fluid EMC jar from that folder.

SHA-256 of the jar: `9b0631a2a1511b7068d50d8860f37d354834f0d7bbfe6c69b49bb45f2d5b5d9e`

On a server, the server and the players need the same version of the mod. If only you have it, you can still join, but the blocks won't exist there.

## The Fluid Transmuter

![The Fluid Transmuter with lava in it, and its menu](docs/images/fluid-transmuter.png)

```
Obsidian   Bucket                Obsidian
Glass      Transmutation Table   Glass
Obsidian   Diamond               Obsidian
```

- Pipe a fluid into any side, or right-click with a bucket.
- It burns 100 mB per tick (2 buckets a second) and holds 16 buckets.
- EMC goes to touching relays, condensers and other EMC blocks first.
- What is left goes into the transmutation tablet of whoever placed it. If they are offline, it waits in the machine.
- Right-click with an empty hand to see what is inside and to turn the tablet link on or off.
- A comparator reads how full the tank is. Breaking the machine keeps the fluid and EMC in the item.

## The Fluid Table

![The Fluid Table and its menu full of fluids](docs/images/fluid-table.png)

```
Lava Bucket   Glass                 Water Bucket
Obsidian      Transmutation Table   Obsidian
Obsidian      Diamond               Obsidian
```

A Transmutation Table for fluids. It uses the EMC and the knowledge of your transmutation tablet, so the Tome of Knowledge unlocks every fluid.

- **Sell & learn:** put in a full bucket or tank. You learn the fluid and get its EMC. Fluids that are worth nothing are learned too, but stay in the container.
- **Fill:** put a bucket or tank in the Fill slot, or hold it on the cursor, then click a fluid. Shift-click fills the whole stack.
- Search by name, or by mod with `@`, such as `@mekanism`.
- Fluids without an EMC value cost 100,000 EMC per bucket (`unvaluedFluidCost` in the config, 0 hides them). They can't be sold. Water costs 1.

## The Fluid EMC Link

```
Low Dust      Medium Dust    High Dust
Tablet        Fluid Table    Tablet
High Dust     Medium Dust    Low Dust
```

Dust is ProjectE's covalence dust, Tablet is the Transmutation Tablet.

An EMC Link for fluids. It has no tank: it buys and sells straight from the tablet EMC of whoever placed it.

- **Pick the fluid:** right-click a new link with a full bucket or tank (you keep it), or use an empty hand to choose from the fluids you know. The block shows the fluid in its windows.
- **Take it out:** pipes, machines and AE2 can pull that fluid from any side, as much as your EMC can pay for. An empty bucket works too.
- **Put it in:** any fluid that is worth EMC gets sold and learned. The button in the menu turns this off.
- **With AE2:** put a Storage Bus on it. Your network then sees all the fluid you can afford.
- Prices are the same as in the Fluid Table.
- It only works while its owner is online, and only the owner can open it.
- There is no speed limit. Set `linkRate` in the config (mB per tick) if you want one.

## What fluids are worth

| Fluid | EMC per bucket |
| --- | --- |
| Lava | 64 (ProjectE's own value) |
| Milk | 16 (only if another mod adds milk as a fluid) |
| Water | 0, because ProjectE counts it as free |
| Molten metals and gems | The EMC of the ingot or gem (Tinkers' amounts: 90 mB per ingot, 100 mB per gem) |
| Other modded fluids | The EMC of the full bucket minus the empty one |

Fluids that are worth nothing are refused, so they can't clog the tank. That includes most modded fluids, because ProjectE gives their buckets no EMC (all of Mekanism's fluids, for example). Give them a value with `/fluidemc set`.

### Setting your own values

In game, as an operator (or with cheats on):

| Command | What it does |
| --- | --- |
| `/fluidemc set <fluid> <emc>` | Sets the EMC per bucket. Tab fills in the fluid's name. 0 means it can't be sold. |
| `/fluidemc set hand <emc>` | The same, for the fluid in the bucket or tank you are holding |
| `/fluidemc get <fluid>` | Shows what a fluid sells for and costs. Everyone can use this. |
| `/fluidemc remove <fluid>` | Goes back to the automatic value |
| `/fluidemc list` | Shows every value you set |

It works at once, without `/reload`. The value is for the fluid alone, without the bucket around it, and it doesn't change the EMC of the bucket item.

The values are saved in `config/fluidemc_values.json`. You can also edit that file and run `/reload`, for example to use a fluid tag:

```json
{
  "mekanism:hydrogen": 200,
  "#forge:crude_oil": 500
}
```

`config/fluidemc-common.toml` has a `fluidValues` list too, along with the speed and the tank size. Close the game before you edit that one, because Forge can reset it when it changes while the game is running. The command wins if both have a value.

To make every other fluid worth something, set `defaultValue` in `fluidemc-common.toml`. It counts for water too, unless you run `/fluidemc set minecraft:water 0`.

## Building the jar

Double-click `BUILD.bat` on Windows, or run `./gradlew build`. The jar ends up in `build/libs`. The first build needs internet.

## License

MIT. `src/projecteApi` is ProjectE's API source by sinkillerj and contributors, also MIT. It is only used to compile and is not in the jar.
