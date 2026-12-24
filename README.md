# Ferroworks (working title)

A factory automation mod for Minecraft 1.21.1 on NeoForge, inspired by Factorio.
Not affiliated with Wube Software or Mojang. It contains no Factorio art, sounds or text.

- `core/` is the factory simulation in plain Java, without Minecraft classes. It keeps running while chunks are unloaded.

Needs Java 21.

    ./gradlew :core:test     # tests
    ./gradlew :core:bench    # timings against the design targets
