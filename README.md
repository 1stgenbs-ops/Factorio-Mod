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
absorbs it. Nests of skitters appear from 250 blocks away from the start. Pollution that reaches a nest makes it send groups
that attack the machines, and only while a player is near them. Enemies get stronger with pollution, time and destroyed nests.
Gun turrets (with magazines), walls and repair kits defend the factory. The pollution meter shows how far pollution has spread.

- Peaceful difficulty turns enemies off, and so do `/gamerule ferroworksNests false` (no new nests) and
  `/gamerule ferroworksAttacks false` (no attacks).
- Operators can use `/ferroworks attack <count>` and `/ferroworks evolution <percent>` to test their defences.
- Blocks in the tag `ferroworks:enemies_break` can be broken by enemies that find no other way.

**Blueprints:** right-click two corners to copy, then right-click to build. R turns the copy, sneak and right-click
clears it. An empty blueprint on an assembly hall control adds the blocks that are missing.

Needs Java 21.

    ./gradlew :core:test     # tests
    ./gradlew :core:bench    # timings against the design targets
    ./gradlew :mod:runGameTestServer    # tests on a real server
    ./gradlew :mod:runClient            # play
    ./gradlew :mod:jar                  # the mod file, in mod/build/libs
