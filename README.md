# Ferroworks (working title)

A factory automation mod for Minecraft 1.21.1 on NeoForge, inspired by Factorio.
Not affiliated with Wube Software or Mojang. It contains no Factorio art, sounds or text.

- `core/` is the factory simulation in plain Java, without Minecraft classes. It keeps running while chunks are unloaded.
- `mod/` connects it with Minecraft: blocks, screens, drawing, ore generation and blueprints.
- `tools/assets.py` generates all textures, models, recipes and texts into `mod/src/main/resources`.

Every item places exactly one block. Larger machines, such as the assembly hall, are built out of single blocks.

**Research:** labs turn red, green and blue science packs into technologies, which unlock recipes. G opens the tree.
Technologies are data (`data/<pack>/ferroworks/technology`). Operators can use `/ferroworks research all`.

**Oil:** oil seeps lie in small fields, the first one about 220 blocks from the start. Right-click the air with a pumpjack to
find the nearest one. Only land that is generated with version 0.4.0 or later has oil. A seep gets weaker with use, but never
runs dry. A pumpjack stands on a seep and feeds pipes on its sides and top. Each side of a refinery or chemical plant has its
own fluid:

| | Back | Bottom | Front | Left, seen from the front | Right | Top |
|---|---|---|---|---|---|---|
| Oil refinery | crude oil in | water in | light oil out | petroleum gas out | heavy oil out | |
| Chemical plant | oil or gas in | water in | | | | fluid out |

A refinery stops when one of its fluids has nowhere to go: store it in tanks, crack it, or make solid fuel.
Underground pipes reach 10 blocks.

**Pollution and enemies:** machines that burn or draw power pollute the air around them. Pollution spreads, and the ground
absorbs it. Nests of skitters appear from 250 blocks away from the start, or as set for the world. Pollution that reaches a nest makes it send groups
that attack the machines, and only while a player is near them. Enemies get stronger with pollution, time and destroyed nests.
Gun turrets (with magazines), walls and repair kits defend the factory. The pollution meter shows how far pollution has spread.

- Peaceful difficulty turns enemies off, and so do `/gamerule ferroworksNests false` (no new nests) and
  `/gamerule ferroworksAttacks false` (no attacks).
- Operators can use `/ferroworks attack <count>` and `/ferroworks evolution <percent>` to test their defences.
- Blocks in the tag `ferroworks:enemies_break` can be broken by enemies that find no other way.

**Assembly hall:** 3 x 3 x 3 blocks with a control block in the middle of the front, 17 assemblers inside and corners of alloy
frames. Two of the corners are an input block and an output block. They move nothing themselves: inserters, hoppers and pipes
put ingredients into the input block and take products out of the output block. The rest of the hall is closed to them. Use
more of these blocks when one is not enough, and click one with an item to let only that item through.

**Big machines:** the blast furnace, distillation tower, steam turbine and big tank are boxes that you build out of single
blocks. Edges are casing. Faces are casing, glass or ports. The control block sits at the bottom in the middle of the front, and
its screen sets the size and says which block is missing. An empty blueprint on the control block shows the whole machine, and
a click builds it from the inventory. Only full layers inside count.

| | Size (width x height x depth) | Inside | Worth |
|---|---|---|---|
| Blast furnace | 5 x 5 to 9 x 5 | rings of 8 heating coils around an open middle, hearth left free | 8 electric furnaces per ring |
| Distillation tower | 5 x 5 to 16 x 5 | layers of 9 trays, free above and below | 1 refinery per layer |
| Steam turbine | 7 x 7 or 9 x 9, 5 to 32 long | a shaft from front to back with rings of blades | 12 steam engines per ring, 24 when 9 wide |
| Big tank | 3 x 3 x 3 to 15 x 15 x 15 | nothing | 25,000 units per block of space |

Items and fluids go through input and output blocks in the faces, as in the assembly hall. In a distillation tower the height
of an output block decides its fluid: petroleum gas leaves at the top, light oil in the middle, heavy oil at the bottom. An input
block takes the fluid of the pipe in front of it. Sneak and right-click it with an empty hand to choose another one.
A turbine takes steam from ordinary boilers and joins the network through
a pole nearby. A hole in the wall stops a machine but loses nothing. Breaking the control block of a tank pours its fluid away.

**Upgrades:** machines that craft, smelt or drill have an Upgrades tab for 2 or 3 cards. A big machine takes as many
cards as all the small machines it replaces. Sneak and right-click a machine with cards to put them in.

| | Speed | Power | Pollution | Extra items |
|---|---|---|---|---|
| Speed card | +20% | +50% | | |
| Efficiency card | | -30% | | |
| Productivity card | -5% | +40% | +5% | +4% |

Extra items come only from plates, parts, oil products and science packs.

**Splitters:** two splitter blocks side by side share items evenly. Right-click one half with an item, and only that item leaves
there while everything else leaves on the other half. Right-click it with an empty hand to fill or empty that half first. To
filter a machine or belt, hold it in the other hand and keep the main hand empty. Inserters take filters in the same way.

**Other mods:** machines use the standard connections of NeoForge, so no extra mod is needed.

- Items: inserters load and empty blocks of other mods, and hoppers, pipes and storage systems can use our machines and belts.
  Items with a name, damage or other data stay where they are, because a belt could not keep it.
- Fluids: pipes, tanks and machines join those of other mods on their open sides.
- Power: cables connect to machines directly. The power coupler joins a whole electric network to cables. Right-click it to
  choose whether it gives or takes. 1 FE is 100 J.
- JEI shows all recipes, and its + button sets up the machine. Jade shows what a machine is doing.
- Tested with Mekanism 10.7.20, Applied Energistics 2 19.2.20 and Create 6.0.10.

**World settings:** the World tab of the screen for a new world has a button for ore, oil and nests, with presets. The same
settings are game rules (`/gamerule ferroworksOreRichness 200`), which later on count for land that nobody has seen yet.

**Blueprints:** right-click two corners to copy, then right-click to build. R turns the copy, sneak and right-click
clears it. An empty blueprint on an assembly hall control adds the blocks that are missing, with an input and an output block.

Needs Java 21.

    ./gradlew :core:test     # tests
    ./gradlew :core:bench    # timings against the design targets
    ./gradlew :mod:runGameTestServer    # tests on a real server, with -PwithTechMods next to other mods
    ./gradlew :mod:runClient            # play, with -PwithMods together with JEI and Jade
    ./gradlew :mod:jar                  # the mod file, in mod/build/libs
