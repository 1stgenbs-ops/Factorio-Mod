# Ferroworks (working title)

A factory automation mod for Minecraft 1.21.1 on NeoForge, inspired by Factorio.
Not affiliated with Wube Software or Mojang. It contains no Factorio art, sounds or text.

- `core/` is the factory simulation in plain Java, without Minecraft classes. It keeps running while chunks are unloaded.
- `mod/` connects it with Minecraft: blocks, screens, drawing, ore generation and blueprints.
- `tools/assets.py` generates all textures, models, recipes and texts into `mod/src/main/resources`. Its parts for weapons, enemies and small machines are in `tools/combat.py`,
  `tools/enemies.py` and `tools/small_machines.py`, those of version 0.9.0 in `tools/late.py`, those of the 2 x 2 x 2 and 3 x 3 x 3 machines in `tools/large_machines.py`,
  those of giant machines in `tools/giants.py`, and those of armour in `tools/armour.py`.
- `bridges/` is a second, optional mod file with closer ties to other mods. Its data comes from `tools/bridges.py`.

Most items place a single block, and many larger machines, such as the assembly hall, are built out of single blocks. Giant machines are a single item that
puts down all of its blocks at once.

**Research:** labs turn five kinds of science packs into technologies, which unlock recipes. G opens the tree. It has a search,
shows how long a technology takes with the labs you have, and can queue a technology together with everything it needs first.
Mining Productivity and Richer Mines get 10% more out of the same ore and oil with each level.
Faster Labs, Stronger Turrets and Richer Mines can be researched again and again, and each level costs half as much more than the one before.
What is being researched also shows in a corner while playing. A checkbox in the tree turns that off.
After red, green and blue come purple packs, made of rails, an electric furnace and a productivity card, and yellow ones, made of light
structures, processing units and flying robot frames.
Technologies are data (`data/<pack>/ferroworks/technology`). Operators can use `/ferroworks research all` or `/ferroworks research automation`.

**Trains:** they follow rails between named stops. A rail signal stands beside the track and looks the way that trains pass it.
A train waits before it while another train is between it and the next signal. For two tracks with one direction each, set signals
that face that way on each track: trains prefer tracks whose signals face their way.

**Guide:** the Ferroworks tab of the advancements leads from the first drill to the nuclear reactor and all science packs in 29 steps.

**Machine windows:** each window says what is wrong when a machine stands still, how much it makes per minute and how much power it uses.
Assemblers sort their recipes into tabs and have a search. Everything costs the same in an assembler as by hand. Furnaces also take
ordinary smelting recipes. Chests can be limited to some of their slots.

**Keys**, which can be changed in the controls:

| | |
|---|---|
| R | turns the machine you look at |
| Ctrl + C, Ctrl + V | copies the settings of a machine and gives them to another one |
| G | opens the research tree |

A better machine, belt or arm can be placed right onto the old one. It keeps the direction, the settings and the contents.

**Ore deposits:** only drills get ore out of a deposit, hundreds of items from each block. It can stand up to 15
blocks above the ore, whatever is in between, and uses up the blocks farthest to the side first, so that a field shrinks towards its
drill. Breaking a deposit takes longer than obsidian with any tool, gives nothing, and the ore in it is lost. Explosions leave deposits
whole. The first drill is made of iron from ordinary iron ore.

**Oil:** oil seeps lie in small fields, the first one about 220 blocks from the start. Right-click the air with a pumpjack to
find the nearest one. Only land that is generated with version 0.4.0 or later has oil. A seep gets weaker with use, but never
runs dry. A pumpjack stands on a seep and feeds pipes on its sides and top. Each side of a refinery or chemical plant has its
own fluid:

| | Back | Bottom | Front | Left, seen from the front | Right | Top |
|---|---|---|---|---|---|---|
| Oil refinery | crude oil in | water in | light oil out | petroleum gas out | heavy oil out | |
| Chemical plant | oil or gas in | water in | | | | fluid out |

A refinery stops when one of its fluids has nowhere to go: store it in tanks, crack it, or make solid fuel.
Rocket fuel, pressed from solid fuel and light oil, holds 100 MJ, as much as 25 pieces of coal.
Underground pipes reach 10 blocks.

**Pollution and enemies:** machines that burn or draw power pollute the air around them. Pollution spreads, and the ground
absorbs it. Nests of skitters appear from 250 blocks away from the start, or as set for the world. Pollution that reaches a nest makes it send groups
that attack the machines, and only while a player is near them. Enemies get stronger with pollution, time and destroyed nests.
Gun turrets (with magazines), walls and repair kits defend the factory. The pollution meter shows how far pollution has spread
and where the nests are. A warning names the direction an attack comes from. A destroyed nest leaves experience and some loot.

- Peaceful difficulty turns enemies off, and so do `/gamerule ferroworksNests false` (no new nests) and
  `/gamerule ferroworksAttacks false` (no attacks).
- Operators can use `/ferroworks attack <count>` and `/ferroworks evolution <percent>` to test their defences.
- Blocks in the tag `ferroworks:enemies_break` can be broken by enemies that find no other way.

**Spitters and worms:** once enemies have evolved past a quarter, about a third of them are spitters, which keep their distance
and spit acid at turrets, machines and players. Acid splashes, eats into what it hits and slows whoever gets some. Up to two
worms grow around a nest. They stay where they are, but reach further than a gun turret, and get stronger with the distance from
the start and with evolution. Nests in worlds from before this version get their worms too, when a player comes near.
Nests placed by hand have none.

**Weapons:** hold right-click to shoot. Ammunition comes from the other hand first, then from the inventory, and the number
beside the hotbar shows what is left. Walking is as fast as always while shooting.

| | Ammunition | Reaches | Shots per second |
|---|---|---|---|
| Pistol | magazines | 24 blocks | 4 |
| Submachine gun | magazines | 28 blocks | 10 |
| Shotgun | shotgun shells | 16 blocks | 1 |
| Combat shotgun, 20% more damage | shotgun shells | 18 blocks | 2 |
| Rocket launcher | rockets | 60 blocks | 1 |
| Flamethrower | flamethrower fuel | 12 blocks | 10 |

Magazines come plain, piercing and with uranium, and all three also fit into gun turrets. Grenades and cluster grenades explode where they land,
a poison capsule leaves a cloud that armour does not help against, and a slowdown capsule makes everything around it slower.
Explosions hurt enemies, nests and careless players. Damage, recipes and technologies follow Factorio, the ranges are shorter.

**What weapons do to the surroundings:**

- Flamethrower: sets fire to wood, wool, leaves and plants, melts snow and ice, and lights TNT, campfires and candles. The fire spreads like
  any other fire in Minecraft, so `/gamerule doFireTick false` stops that, and then flames only burn away what they hit.
- Rockets and grenades: leave craters. A grenade digs a small hole, a rocket hits a little softer than TNT, an explosive rocket harder.
- Bullets and shells: shatter glass, ice, leaves, lamps and pots and fly on, wear down wood and wool until it breaks, and light TNT.
- Poison capsule: kills grass, leaves, flowers and crops. Slowdown capsule: puts out fires within 7 blocks.

Machines, chests and everything else that holds something, also from other mods, stay whole, and so do ore deposits and oil seeps.
Turrets never damage blocks, so a flamethrower turret cannot burn down the factory it protects.
`/gamerule ferroworksWeaponsHitMachines true` lets weapons damage machines and chests as well, and `/gamerule ferroworksWeaponDamage false` turns all
damage to blocks off. Both are buttons for new worlds too. The tags `ferroworks:shots_shatter`, `shots_wear`, `flames_melt`,
`poison_kills`, `weapons_spare` and `weapons_ruin` say which blocks are meant. Mods that protect land are asked before anything breaks.

**Armour:** one item covers the whole body, is worn like a chestplate and never wears out. The three better ones have room for equipment.

| | Armour points | Fire / explosions / acid | Room |
|---|---|---|---|
| Light armour | 10 | -10 / 5 / 10% | |
| Heavy armour | 15 | -30 / 10 / 20% | |
| Modular armour | 17 | -40 / 15 / 25% | 5 x 5 |
| Power armour | 20 | -60 / 20 / 30% | 6 x 8 |
| Power armour MK2 | 20 | -70 / 25 / 35% | 10 x 10 |

K opens the equipment of the armour that is worn, and sneak and right-click that of one in the hand. Right-click a piece there to switch it off.
All pieces share one store of energy, which shows beside the hotbar together with the shield.

- Energy: portable solar panels, a portable fission reactor that needs no fuel, and batteries. Chargers of other mods fill armour, too.
- Energy shields: hold 5 or 15 health each, take what the armour lets through, and recover by themselves.
- Exoskeleton: 30% faster each, and steps up whole blocks. It uses energy only while walking.
- Night vision, and belt immunity, which keeps belts from carrying you away.
- Personal laser defense: shoots at enemies and nests within 15 blocks.
- Discharge defense: H hits everything hostile within 8 blocks, throws it back and slows it down.
- Personal roboport: construction robots in the inventory build ghosts, take away what is marked and repair machines around you, with the blocks
  and repair kits that you carry. Up to 10 robots fly at once, 25 with the MK2, and more roboports add up.

Numbers, recipes and technologies follow Factorio, the ranges are shorter. The technologies need no military science, because there is none yet.
Stronger Turrets also helps the lasers and the discharge defense.

**Multiblock inspector:** every larger machine is put together out of single blocks and forms by itself as soon as the last block is in place.
The joining wrench is now an optional inspector: right-click a larger machine to show or hide a hologram of missing and wrong blocks, and to hear what is missing.
A machine that loses a block stands still, and forms again by itself when the block is back.

**Furnace banks:** a furnace bank is 2 x 2 x 2, the footprint of a stone or steel furnace. The control block sits at the bottom right of the front.
The other seven blocks are firebrick casing, steel casing, glass or ports, and a port may go on any of them. Steel casing makes the bank work like steel furnaces.
It is worth five furnaces and burns 20% less. A kiln bank is the same size. None of this needs research.

**Large machines:** most single machines have a larger version of 3 x 3 x 3 blocks, which needs its own technology: casing on the edges,
casing, glass or input and output blocks in the middle of the faces, the control block at the bottom of the front and one core in the middle.
An empty blueprint on the control block shows and adds the rest. Single machines keep working next to them.

| | Core | Worth |
|---|---|---|
| Large electric furnace | heating core | 4 electric furnaces |
| Large electric drill | drill head | 4 electric drills |
| Large lab | research lens | 4 labs |
| Large pumpjack | pump plunger | 4 pumpjacks |
| Large chemical plant | stirrer | 4 chemical plants |
| Large centrifuge | centrifuge rotor | 4 centrifuges |
| Large boiler | firebox | 4 boilers |
| Large heat exchanger | tube bundle | 4 heat exchangers |
| Large steam engine, 3 x 3 x 5 | three crankshafts in a row | 8 steam engines |

Those that run on electricity use 20% less than the small machines they replace. The input block of a large heat exchanger takes heat where a heat
pipe meets it, and water everywhere else.

**Giant pumpjack:** 3 blocks wide, 5 long and 4 high, with a walking beam, turning cranks and a rod that goes up and down in the well. It is a single
item: put it on an oil seep, and it reaches away from you. It needs no casing and no joining, but all of that room. It pumps like 8 pumpjacks with
a fifth less power, and oil comes out at both sides of the well. It cannot be turned once it stands. Whoever breaks one of its blocks gets all of it back
as one item. Blueprints and construction robots treat it as one block. It needs its own technology after the large pumpjack.

**Assembly hall:** 3 x 3 x 3 blocks, the footprint of an assembling machine, with a control block at the bottom in the middle of the front,
casing, glass or ports on the walls, and an empty middle. Ports may go anywhere on the walls, corners included. They move nothing themselves: inserters, hoppers and pipes
put ingredients into the input block and take products out of the output block. The rest of the hall is closed to them. Use
more of these blocks when one is not enough, and click one with an item to let only that item through. Both blocks are made of
iron and need no research.

**Big machines:** the blast furnace, chemical reactor, assembly line, battery bank, distillation tower, steam turbine, big tank, nuclear reactor
and cooling tower are built out of single blocks. Edges are casing. Faces are casing, glass or ports. The control block sits at the bottom in the middle of the front, and
its screen sets the size and says which block is missing. An empty blueprint on the control block shows the whole machine, and
a click builds it from the inventory. It forms by itself when the last block is in place. Only full layers inside count.

| | Size (width x height x depth) | Inside | Worth |
|---|---|---|---|
| Blast furnace | 5 x 5 to 9 x 5 | rings of 8 heating coils around an open middle, hearth left free | 8 electric furnaces per ring |
| Distillation tower | 5 x 5 to 16 x 5 | layers of 9 trays, free above and below | 1 refinery per layer |
| Chemical reactor | 5 x 5 to 11 x 5 | stirrers under each other in the middle, free above and below | 4 chemical plants per stirrer |
| Assembly line | 5 x 5, 9 to 25 long | a track from front to back, and pairs of robot arms beside it | 12 assemblers of level 2 per pair |
| Battery bank | 3 x 3 x 3 to 9 x 9 x 9 | layers of battery cells | 5 MJ and 300 kW per cell |
| Steam turbine | 7 x 7 or 9 x 9, 5 to 32 long | a shaft from front to back with rings of blades | 12 steam engines per ring, 24 when 9 wide |
| Big tank | 3 x 3 x 3 to 15 x 15 x 15 | nothing | 25,000 units per block of space |
| Nuclear reactor | 7 x 10 x 7 to 15 x 18 x 15, even height | columns of fuel channels, each with a control rod at the top | 10 MW per channel, and more for each column beside it |
| Cooling tower | 7 x 10 x 7 to 15 x 24 x 15, open at the top | layers of cooling fins | 60 used steam per second per fin |

Items and fluids go through input and output blocks in the faces, as in the assembly hall. In a distillation tower the height
of an output block decides its fluid: petroleum gas leaves at the top, light oil in the middle, heavy oil at the bottom. An input
block takes the fluid of the pipe in front of it. Sneak and right-click it with an empty hand to choose another one.
A turbine takes steam from ordinary boilers and joins the network through
a pole nearby. A hole in the wall stops a machine but loses nothing. Breaking the control block of a tank pours its fluid away.

**Solar power and batteries:** a solar panel makes 60 kW by day under the open sky, less in rain. An accumulator holds 5 MJ. It takes
what sunlight and steam have to spare and gives it back when the network runs short. Its lights show how full it is, and so do the
glowing bars behind the glass of a battery bank. A network uses sunlight first, then steam, then batteries.

**Lubricant, blue belts and barrels:** heavy oil becomes lubricant, which goes into electric engines and blue belts. A blue belt
moves 45 items a second, and its tunnels cross 8 blocks. Assemblers of level 2 and assembly lines take one fluid through a pipe, for
recipes that need it, but an assembly hall does not. A barrel holds 50 units of a fluid. Chemical plants fill and empty barrels, so fluids can travel on belts.
A fluid pump moves fluid one way.

**Nuclear power:** uranium lies in patches from 600 blocks away from the start. Use a centrifuge in the air to find the nearest one.
Only electric drills that get sulfuric acid can mine it. The centrifuge sorts raw uranium, 0.7% of which is the rare kind that
fuel cells need, and later makes more of it (Uranium Enrichment) or gets some back out of used fuel cells (Fuel Recycling).

- The reactor takes fuel cells and gives back used ones. One cell holds 8 GJ. The smallest reactor makes 480 MW of heat, one of
  9 x 12 x 9 makes 1,650 MW.
- With water it makes superheated steam at 500 °C and above. An output block beside heat pipes gives heat instead, and heat
  exchangers make steam out of it elsewhere. A turbine makes over three times as much power out of superheated steam.
- An output block in the turbine lets its used steam out. A cooling tower turns ten units of it into one unit of water.
- The rods move by themselves and make as much heat as is used. The screen can also hold them in one place. At 1,000 °C the
  reactor shuts down, and it can start again when it has cooled to 800 °C.
- `/gamerule ferroworksMeltdown true`, also a button for new worlds, takes that protection away: at 1,200 °C the reactor explodes.

**Biomes:** they appear only when [TerraBlender](https://modrinth.com/mod/terrablender) is installed too, and only in new land.

- Ashen Craters: a grey land with craters, dead trees and twice as much uranium.
- Rust Flats: orange plains with dry grass and iron-stained rock. Patches of iron and copper cover twice the ground, but almost
  nothing absorbs pollution.
- Tar Basin: black pools and dead trees under low fog. Large oil fields lie close together. Whoever walks on tar is slow.

**Upgrades:** machines that craft, smelt or drill have an Upgrades tab for 2 to 4 cards. A big machine takes as many
cards as all the small machines it replaces. Sneak and right-click a machine with cards to put them in.

| | Speed | Power | Pollution | Extra items |
|---|---|---|---|---|
| Speed card, level 1 / 2 / 3 | +20 / 30 / 50% | +50 / 60 / 70% | | |
| Efficiency card | | -30 / 40 / 50% | | |
| Productivity card | -5 / 10 / 15% | +40 / 60 / 80% | +5 / 7 / 10% | +4 / 6 / 10% |

Extra items come only from plates, parts, oil products and science packs. Four cards of one level make one of the next.

**Beacon:** shares two speed or efficiency cards with every machine up to 3 blocks away on all sides, also above and below, at one and
a half times their strength. More beacons add up, but each one counts for less: two give 2.1 times as much as a card, three 2.6 times.
A beacon draws 480 kW while it has cards and machines. Whoever looks at one or holds one sees its reach and the machines in it.

**Assembler Mk 3:** two and a half times as fast as the first assembler, with room for four cards and one fluid at the back.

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
- Furnaces make plates out of the iron, copper and tin dust of other mods.
- Tested with Mekanism 10.7.20, Applied Energistics 2 19.2.20, Create 6.0.10 and TerraBlender 4.1.0.8.

**Ferroworks Bridges** is a second file for those who want more than that. Each part works only when its mod is installed.

- Applied Energistics 2: a pattern provider beside a machine, or beside an input block of a larger one, orders from it. The machine
  makes whatever the patterns say, changes its recipe for that while it is empty, and gives everything back, fluids too. The recipe
  has to be researched. A pattern lists what one craft needs and makes, with its fluids or without. Then they come through pipes.
- Mekanism: pressurized tubes and chemical tanks join our pipes for steam and sulfuric acid. One unit of our steam is worth 75 of
  theirs, because it holds as much energy. An oxidizer makes 2,000 mB of fissile fuel out of a uranium-235 and 200 mB of nuclear waste out of a
  used fuel cell, and a crystallizer makes a uranium-235 out of 5,000 mB of fissile fuel.
- Without the bridge, the steam of Mekanism does not fit into our pipes. One for one it would be free energy.

**World settings:** the World tab of the screen for a new world has a button for ore, oil and nests, with presets. The same
settings are game rules (`/gamerule ferroworksOreRichness 200`), which later on count for land that nobody has seen yet.

**Blueprints:** right-click two corners to copy, then right-click to build. R turns the copy, sneak and right-click
clears it. An empty blueprint on an assembly hall control adds the blocks that are missing, with an input and an output block.
Blocks that you do not have stay behind as ghosts where construction robots can reach, and robots bring them. You can also fill a
ghost by hand. The block then gets the settings from the blueprint.

A blueprint book holds up to 30 blueprints. Sneak and turn the mouse wheel to change the page. The blank page behind the last one
copies something new. In the inventory, right-click the book with a blueprint to put it in, and with an empty hand to take the open page out.

**Robots:** a roboport is one block with four charging pads. It needs power and holds the robots and their repair kits. Roboports
whose logistic areas touch work together. Hold a roboport, or look at one, to see both areas:

| | Area around the roboport | Speed | What it does |
|---|---|---|---|
| Logistic robot | 51 x 51, orange | 3 blocks per second | carries items between logistic chests |
| Construction robot | 111 x 111, green | 3.6 blocks per second | builds, takes away, upgrades, repairs and rebuilds what enemies destroyed |

The areas count from the bottom of the world to the top. Research makes robots up to 240% faster and lets them carry up to four items.
Flying uses up their battery, and with an empty one they go on slowly.

| Chest | |
|---|---|
| Passive provider | robots take from it what somebody needs |
| Active provider | robots empty it as soon as another chest has room |
| Storage | takes what is left over or was taken away, and can be kept for one item |
| Buffer | asks for items and gives them to construction robots, and to requester chests that allow it |
| Requester | asks for up to 12 items. Click a place with an item, then type the amount. JEI items can be dragged there |

**Planners** give orders to construction robots between two corners. The removal planner takes away machines, or everything that robots
can carry. The upgrade planner puts the next better belt, arm, chest, furnace, assembler or pole in place of the old one, and the settings
stay. R switches between these, and to calling off orders. Robots leave ordinary chests and the machines of other mods alone, because they
cannot carry what is inside.

Needs Java 21.

    ./gradlew :core:test     # tests
    ./gradlew :core:bench    # timings against the design targets
    ./gradlew :mod:runGameTestServer    # tests on a real server, with -PwithTechMods next to other mods
    ./gradlew :bridges:runGameTestServer    # tests of the bridges next to their mods, with -Palone without them
    ./gradlew :mod:runClient            # play, with -PwithMods together with JEI and Jade, with -PwithBiomes with TerraBlender
    ./gradlew :mod:jar :bridges:jar     # the mod files, in mod/build/libs and bridges/build/libs
