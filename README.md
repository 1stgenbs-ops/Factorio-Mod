# Ferroworks (working title)

A factory automation mod for Minecraft 1.21.1 on NeoForge, inspired by Factorio.
Not affiliated with Wube Software or Mojang. It contains no Factorio art, sounds or text.

- `core/` is the factory simulation in plain Java, without Minecraft classes. It keeps running while chunks are unloaded.
- `mod/` connects it with Minecraft: blocks, screens, drawing, ore generation and blueprints.
- `tools/assets.py` generates all textures, models, recipes and texts into `mod/src/main/resources`.

Every item places exactly one block. Larger machines, such as the assembly hall, are built out of single blocks.

**Research:** labs turn red and green science packs into technologies, which unlock recipes. G opens the tree.
Technologies are data (`data/<pack>/ferroworks/technology`). Operators can use `/ferroworks research all`.

**Blueprints:** right-click two corners to copy, then right-click to build. R turns the copy, sneak and right-click
clears it. An empty blueprint on an assembly hall control adds the blocks that are missing.

Needs Java 21.

    ./gradlew :core:test     # tests
    ./gradlew :core:bench    # timings against the design targets
    ./gradlew :mod:runGameTestServer    # tests on a real server
    ./gradlew :mod:runClient            # play
    ./gradlew :mod:jar                  # the mod file, in mod/build/libs
