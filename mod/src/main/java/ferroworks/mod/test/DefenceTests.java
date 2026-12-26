package ferroworks.mod.test;

import ferroworks.core.Factory;
import ferroworks.core.node.FlameTurret;
import ferroworks.core.node.LaserTurret;
import ferroworks.core.node.Node;
import ferroworks.core.swarm.Species;
import ferroworks.mod.Content;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.Reason;
import ferroworks.mod.block.MachineBlock;
import ferroworks.mod.research.ResearchData;
import ferroworks.mod.swarm.Skitter;
import ferroworks.mod.swarm.SwarmLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Modpack tags, laser turrets and flamethrower turrets. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class DefenceTests {
    private static void floor(GameTestHelper h) {
        for (int x = 0; x < 10; x++) for (int z = 0; z < 6; z++) h.setBlock(x, 1, z, Blocks.STONE);
    }

    private static boolean tagged(GameTestHelper h, TagKey<Block> tag, Block block) {
        return h.getLevel().registryAccess().registryOrThrow(Registries.BLOCK).wrapAsHolder(block).is(tag);
    }

    /** Enemies break our own chests, but not the chests and barrels of other mods. */
    @GameTest(template = "empty")
    public static void enemiesDoNotBreakOtherModsStorage(GameTestHelper h) {
        var tags = h.getLevel().registryAccess().registryOrThrow(Registries.BLOCK);
        var breaks = tags.getTag(SwarmLevel.BREAKS);
        h.assertTrue(breaks.isPresent(), "the tag is there");
        for (var holder : breaks.get()) {
            String id = holder.getRegisteredName();
            h.assertFalse(id.equals("#c:chests") || id.equals("#c:barrels"), "generic storage tag " + id);
        }
        for (String chest : List.of("wooden_chest", "iron_chest", "steel_chest", "requester_chest")) {
            h.assertTrue(tagged(h, SwarmLevel.BREAKS, Content.MACHINES.get(chest).get()), chest + " can be broken");
        }
        h.assertFalse(tagged(h, SwarmLevel.BREAKS, Blocks.CHEST), "a plain chest of others is not in the tag by itself");
        h.succeed();
    }

    /** Mineral deposits are ores for other mods. */
    @GameTest(template = "empty")
    public static void depositsAreOres(GameTestHelper h) {
        TagKey<Block> ores = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores"));
        for (String d : List.of("iron", "copper", "coal", "stone", "tin", "uranium")) {
            Block deposit = h.getLevel().registryAccess().registryOrThrow(Registries.BLOCK).get(Ferroworks.id(d + "_deposit"));
            TagKey<Block> ore = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "ores/" + d));
            h.assertTrue(tagged(h, ore, deposit), d + " deposit is c:ores/" + d);
            h.assertTrue(tagged(h, ores, deposit), d + " deposit is c:ores");
        }
        h.succeed();
    }

    private static Skitter enemy(GameTestHelper h, int x, int z) {
        Skitter s = h.spawn(Content.SKITTERS.get(Species.SMALL).get(), new BlockPos(x, 2, z));
        s.setNoAi(true);
        return s;
    }

    /** A laser turret without power does nothing, with power it kills, and it takes no magazines. */
    @GameTest(template = "empty", batch = "laser", timeoutTicks = 400)
    public static void laserTurretShootsWithPower(GameTestHelper h) {
        floor(h);
        LaserTurret t = (LaserTurret) FactoryTests.put(h, "laser_turret", 1, 2, 2, Direction.EAST);
        Skitter s = enemy(h, 6, 2);
        h.assertTrue(t.accepts(FactoryTests.id(h, FactoryTests.ours("magazine"))) == 0, "no magazines");
        boolean[] powered = {false};
        h.runAtTickTime(40, () -> {
            h.assertTrue(s.isAlive(), "it shot without power");
            h.assertTrue(t.charge() == 0, "charged without power");
            powered[0] = true;
        });
        h.onEachTick(() -> {
            if (powered[0] && FactoryTests.factory(h).byId(t.id) == t) FactoryTests.factory(h).feed(t, Math.max(0, t.demand - t.intake()));
        });
        h.succeedWhen(() -> {
            h.assertTrue(s.isAlive() == false, "the enemy still lives");
            h.assertTrue(t.shots() > 0, "no beam fired");
        });
    }

    /** While its capacitor fills it only charges. That power is low is said when the network really brings too little. */
    @GameTest(template = "empty", batch = "laser_reason", timeoutTicks = 100)
    public static void laserTurretTellsChargingFromLowPower(GameTestHelper h) {
        floor(h);
        Factory f = FactoryTests.factory(h);
        LaserTurret t = (LaserTurret) FactoryTests.put(h, "laser_turret", 1, 2, 2, Direction.EAST);
        // All that it asks for at first, and a tenth of it later.
        long[] part = {1};
        h.onEachTick(() -> f.feed(t, Math.max(0, t.demand / part[0] - t.intake())));
        h.runAtTickTime(20, () -> t.charge(0));
        h.runAtTickTime(23, () -> {
            h.assertTrue(t.charge() > 0 && t.charge() < LaserTurret.START, "it is filling up, " + t.charge());
            Reason why = Reason.of(f, t).why();
            h.assertTrue(why.name().equals("CHARGING"), "it gets all the power it wants, but says " + why);
            part[0] = 10;
        });
        h.runAtTickTime(30, () -> t.charge(0));
        h.runAtTickTime(33, () -> {
            Reason why = Reason.of(f, t).why();
            h.assertTrue(why == Reason.LOW_POWER, "a tenth of the power, but says " + why);
            h.succeed();
        });
    }

    /** A charged laser turret lights up. */
    @GameTest(template = "empty", batch = "laser_light", timeoutTicks = 200)
    public static void laserTurretGlowsWhenCharged(GameTestHelper h) {
        floor(h);
        LaserTurret t = (LaserTurret) FactoryTests.put(h, "laser_turret", 1, 2, 2, Direction.EAST);
        h.onEachTick(() -> FactoryTests.factory(h).feed(t, Math.max(0, t.demand - t.intake())));
        h.succeedWhen(() -> {
            h.assertTrue(t.charge() >= LaserTurret.START, "not charged yet");
            h.assertBlockProperty(new BlockPos(1, 2, 2), MachineBlock.ACTIVE, true);
        });
    }

    private static void oil(GameTestHelper h, FlameTurret t, String fluid, long amount) {
        Factory f = FactoryTests.factory(h);
        f.segments();
        t.boxes()[0].segment.fill(f.catalog.fluids.id(fluid), amount);
    }

    /** A flamethrower turret burns oil from its tank, kills and sets enemies on fire, and leaves blocks alone. */
    @GameTest(template = "empty", batch = "flame_turret", timeoutTicks = 400)
    public static void flamethrowerTurretBurnsEnemiesNotBlocks(GameTestHelper h) {
        floor(h);
        FlameTurret t = (FlameTurret) FactoryTests.put(h, "flamethrower_turret", 1, 2, 2, Direction.EAST);
        Node chest = FactoryTests.put(h, "iron_chest", 6, 2, 4, Direction.NORTH);
        h.setBlock(5, 2, 3, Blocks.OAK_PLANKS);
        Skitter s = enemy(h, 6, 2);
        boolean[] burned = {false};
        long[] used = {0};
        h.onEachTick(() -> {
            burned[0] |= s.isOnFire();
            if (t.amount() < 20_000) oil(h, t, "crude_oil", 60_000);
            used[0] = Math.max(used[0], 0);
        });
        h.succeedWhen(() -> {
            h.assertFalse(s.isAlive(), "the enemy still lives");
            h.assertTrue(burned[0], "the enemy never burned");
            h.assertBlockPresent(Blocks.OAK_PLANKS, new BlockPos(5, 2, 3));
            h.assertTrue(FactoryTests.node(h, new BlockPos(6, 2, 4)) == chest && chest.damage == 0, "the chest is whole");
            h.assertFalse(h.getBlockState(new BlockPos(5, 3, 3)).is(Blocks.FIRE), "no fire on the planks");
        });
    }

    /** Without oil it does not shoot. */
    @GameTest(template = "empty", batch = "flame_dry", timeoutTicks = 120)
    public static void flamethrowerTurretNeedsOil(GameTestHelper h) {
        floor(h);
        FlameTurret t = (FlameTurret) FactoryTests.put(h, "flamethrower_turret", 1, 2, 2, Direction.EAST);
        Skitter s = enemy(h, 5, 2);
        h.runAtTickTime(80, () -> {
            h.assertTrue(s.isAlive() && s.getHealth() == s.getMaxHealth(), "it shot without oil");
            h.assertTrue(t.status == Node.Status.NO_FUEL, "status " + t.status);
            Reason why = Reason.of(FactoryTests.factory(h), t).why();
            h.assertTrue(why.name().equals("NO_TURRET_OIL"), "it burns oil, not coal or wood, but says " + why);
            h.assertBlockProperty(new BlockPos(1, 2, 2), MachineBlock.ACTIVE, false);
            h.succeed();
        });
    }

    /** Light oil does more damage than crude oil. */
    @GameTest(template = "empty", batch = "flame_bonus", timeoutTicks = 100)
    public static void refinedOilHitsHarder(GameTestHelper h) {
        FlameTurret t = (FlameTurret) FactoryTests.put(h, "flamethrower_turret", 1, 2, 2, Direction.EAST);
        Factory f = FactoryTests.factory(h);
        int crude = t.bonus(f.catalog.fluids.id("crude_oil")), heavy = t.bonus(f.catalog.fluids.id("heavy_oil")), light = t.bonus(f.catalog.fluids.id("light_oil"));
        h.assertTrue(light > heavy && heavy > crude, "light " + light + ", heavy " + heavy + ", crude " + crude);
        f.segments();
        h.assertTrue(t.boxes()[0].segment.room(f.catalog.fluids.id("water")) == 0, "water gets in");
        h.assertTrue(t.boxes()[0].segment.room(f.catalog.fluids.id("light_oil")) > 0, "light oil does not get in");
        h.succeed();
    }

    private static boolean craftable(GameTestHelper h, List<String> grid) {
        CraftingInput input = CraftingInput.of(3, 3, grid.stream().map(n -> n.isEmpty() ? ItemStack.EMPTY : new ItemStack(FactoryTests.ours(n))).toList());
        return h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel()).isPresent();
    }

    /** Both turrets can only be crafted once their research is done. */
    @GameTest(template = "empty", batch = "turret_research")
    public static void newTurretsNeedResearch(GameTestHelper h) {
        var r = ResearchData.get(h.getLevel().getServer()).research;
        List<String> laser = List.of("battery", "advanced_circuit", "battery", "steel_plate", "circuit", "steel_plate", "steel_plate", "steel_plate", "steel_plate");
        List<String> flame = List.of("iron_gear", "pipe", "iron_gear", "steel_plate", "engine_unit", "steel_plate", "steel_plate", "pipe", "steel_plate");
        boolean laserBefore = r.isDone("ferroworks:laser_turrets"), flameBefore = r.isDone("ferroworks:flamethrower_turrets");
        if (!laserBefore) h.assertFalse(craftable(h, laser), "laser turret craftable before research");
        if (!flameBefore) h.assertFalse(craftable(h, flame), "flamethrower turret craftable before research");
        r.finish("ferroworks:laser_turrets");
        r.finish("ferroworks:flamethrower_turrets");
        h.assertTrue(craftable(h, laser), "laser turret recipe missing");
        h.assertTrue(craftable(h, flame), "flamethrower turret recipe missing");
        h.assertTrue(r.isDone("ferroworks:laser_turrets"), "research");
        h.succeed();
    }

    /** Turrets keep their charge and oil when they are saved and loaded. */
    @GameTest(template = "empty", batch = "turret_save", timeoutTicks = 100)
    public static void newTurretsSaveTheirState(GameTestHelper h) {
        LaserTurret laser = (LaserTurret) FactoryTests.put(h, "laser_turret", 1, 2, 1, Direction.NORTH);
        FlameTurret flame = (FlameTurret) FactoryTests.put(h, "flamethrower_turret", 3, 2, 1, Direction.NORTH);
        laser.charge(1_200_000);
        oil(h, flame, "light_oil", 30_000);
        Factory f = FactoryTests.factory(h);
        long charge = laser.charge();
        // Saving and loading the node itself, as the world does.
        Node again = f.create(laser.id, laser.proto, laser.pos, laser.dir, false);
        Node againFlame = f.create(flame.id, flame.proto, flame.pos, flame.dir, false);
        try {
            var bytes = new java.io.ByteArrayOutputStream();
            laser.save(f, new java.io.DataOutputStream(bytes));
            again.load(f, new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())), ferroworks.core.save.RegionStore.VERSION);
            bytes.reset();
            f.prepareSave();
            flame.save(f, new java.io.DataOutputStream(bytes));
            againFlame.load(f, new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())), ferroworks.core.save.RegionStore.VERSION);
        } catch (java.io.IOException e) {
            h.fail("could not save: " + e);
        }
        h.assertTrue(((LaserTurret) again).charge() == charge, "charge lost");
        h.assertTrue(flame.boxes()[0].lastFluid() == f.catalog.fluids.id("light_oil") || flame.fuel() == f.catalog.fluids.id("light_oil"), "oil lost");
        h.succeed();
    }

    /** The laser beam burns on every tick, damages through the invulnerability time, and stops when the enemy is gone. */
    @GameTest(template = "empty", batch = "laser_beam", timeoutTicks = 300)
    public static void laserBeamIsContinuous(GameTestHelper h) {
        floor(h);
        LaserTurret t = (LaserTurret) FactoryTests.put(h, "laser_turret", 1, 2, 2, Direction.EAST);
        Skitter s = enemy(h, 6, 2);
        s.setInvulnerable(false);
        int[] beaming = {0}, gaps = {0}, hurtTicks = {0};
        float[] last = {s.getHealth()};
        boolean[] started = {false}, killed = {false};
        h.onEachTick(() -> {
            FactoryTests.factory(h).feed(t, Math.max(0, t.demand - t.intake()));
            if (killed[0]) return;
            if (t.firing()) {
                started[0] = true;
                beaming[0]++;
            } else if (started[0] && s.isAlive()) gaps[0]++;
            if (s.isAlive() && s.getHealth() < last[0]) hurtTicks[0]++;
            if (s.isAlive()) last[0] = s.getHealth();
            // Keep it alive long enough to see many ticks of the beam.
            if (s.isAlive() && beaming[0] < 40) {
                s.setHealth(s.getMaxHealth());
                last[0] = s.getHealth();
            }
            if (beaming[0] >= 40 && !killed[0]) {
                h.assertTrue(gaps[0] == 0, "the beam blinked off on " + gaps[0] + " ticks");
                h.assertTrue(hurtTicks[0] >= 30, "damage landed on only " + hurtTicks[0] + " ticks");
                s.discard();
                killed[0] = true;
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(killed[0], "the beam did not start");
            h.assertFalse(t.firing(), "the beam is still on without an enemy");
        });
    }

    /** The flamethrower sprays on every tick while it has an enemy and oil. */
    @GameTest(template = "empty", batch = "flame_stream", timeoutTicks = 300)
    public static void flamethrowerStreamIsContinuous(GameTestHelper h) {
        floor(h);
        FlameTurret t = (FlameTurret) FactoryTests.put(h, "flamethrower_turret", 1, 2, 2, Direction.EAST);
        Skitter s = enemy(h, 5, 2);
        int[] spraying = {0}, gaps = {0};
        boolean[] started = {false}, done = {false};
        h.onEachTick(() -> {
            if (t.amount() < 20_000) oil(h, t, "crude_oil", 60_000);
            if (done[0]) return;
            if (t.spraying()) {
                started[0] = true;
                spraying[0]++;
            } else if (started[0] && s.isAlive()) gaps[0]++;
            if (s.isAlive() && spraying[0] < 40) s.setHealth(s.getMaxHealth());
            if (spraying[0] >= 40) {
                h.assertTrue(gaps[0] == 0, "the stream stopped on " + gaps[0] + " ticks");
                done[0] = true;
                s.discard();
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(done[0], "the stream did not start");
            h.assertFalse(t.spraying(), "the stream is still on without an enemy");
        });
    }
}
