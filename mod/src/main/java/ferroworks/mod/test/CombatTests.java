package ferroworks.mod.test;

import ferroworks.core.node.Node;
import ferroworks.core.swarm.Hive;
import ferroworks.core.swarm.Species;
import ferroworks.core.swarm.Worm;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.combat.Arsenal;
import ferroworks.mod.combat.Gun;
import ferroworks.mod.combat.GunItem;
import ferroworks.mod.combat.PoisonCloud;
import ferroworks.mod.combat.Thrown;
import ferroworks.mod.combat.ThrownItem;
import ferroworks.mod.swarm.Skitter;
import ferroworks.mod.swarm.WormMob;
import ferroworks.mod.worldgen.WorldRules;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Guns, grenades, spitters and worms. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class CombatTests {
    private static void floor(GameTestHelper h, int width, int depth) {
        for (int x = 0; x < width; x++) for (int z = 0; z < depth; z++) h.setBlock(x, 1, z, Blocks.STONE);
    }

    private static Player shooter(GameTestHelper h, int x, int y, int z, Gun gun, String ammo, int count) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.moveTo(h.absoluteVec(new Vec3(x + 0.5, y, z + 0.5)));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Arsenal.GUNS.get(gun).get()));
        if (count > 0) p.getInventory().add(new ItemStack(FactoryTests.ours(ammo), count));
        return p;
    }

    /** One tick with the button held down. */
    private static void pull(GameTestHelper h, Player p, Vec3 at) {
        p.lookAt(EntityAnchorArgument.Anchor.EYES, at);
        ItemStack gun = p.getMainHandItem();
        gun.onUseTick(h.getLevel(), p, 100);
    }

    /** Ten shots in a magazine, five points each, and two ticks between them. */
    @GameTest(template = "empty", batch = "combat", timeoutTicks = 100)
    public static void gunShootsUntilItIsEmpty(GameTestHelper h) {
        floor(h, 10, 6);
        var wall = h.spawn(net.minecraft.world.entity.EntityType.IRON_GOLEM, new BlockPos(7, 2, 3));
        wall.setNoAi(true);
        Player p = shooter(h, 1, 2, 3, Gun.SUBMACHINE_GUN, "magazine", 2);
        h.onEachTick(() -> pull(h, p, wall.getBoundingBox().getCenter()));
        h.runAtTickTime(20, () -> h.assertTrue(GunItem.loaded(p.getMainHandItem()).rounds() < 10 && p.getInventory().countItem(FactoryTests.ours("magazine")) <= 1, "it shoots"));
        h.runAtTickTime(70, () -> {
            h.assertTrue(GunItem.loaded(p.getMainHandItem()).rounds() == 0 && p.getInventory().countItem(FactoryTests.ours("magazine")) == 0, "all is used up");
            h.assertTrue(Math.abs(wall.getMaxHealth() - wall.getHealth() - 20) < 0.01, "20 shots took " + (wall.getMaxHealth() - wall.getHealth()));
            h.succeed();
        });
    }

    /** Shells hurt a nest and call its guards. */
    @GameTest(template = "empty", batch = "combat_nest", timeoutTicks = 200)
    public static void shotgunDestroysANest(GameTestHelper h) {
        floor(h, 10, 6);
        BlockPos nest = new BlockPos(6, 2, 3);
        h.setBlock(nest, Content.NEST.get());
        Skitter guard = h.spawn(Content.SKITTERS.get(Species.SMALL).get(), new BlockPos(8, 2, 1));
        Player p = shooter(h, 2, 2, 3, Gun.SHOTGUN, "shotgun_shells", 3);
        boolean[] angry = {false};
        h.onEachTick(() -> {
            pull(h, p, h.absoluteVec(Vec3.atCenterOf(nest)));
            angry[0] |= guard.getTarget() == p;
        });
        h.succeedWhen(() -> {
            h.assertTrue(angry[0], "the guard did not notice");
            h.assertBlockNotPresent(Content.NEST.get(), nest);
        });
    }

    /** Explosions kill enemies and tear holes, but leave the factory and its ore alone. */
    @GameTest(template = "empty", batch = "combat_rocket", timeoutTicks = 200)
    public static void rocketLeavesACrater(GameTestHelper h) {
        floor(h, 10, 6);
        Node chest = FactoryTests.put(h, "iron_chest", 8, 2, 4, Direction.NORTH);
        h.setBlock(8, 1, 3, Block.byItem(FactoryTests.ours("iron_deposit")));
        h.setBlock(7, 2, 4, Blocks.CHEST);
        h.setBlock(6, 2, 4, Blocks.OAK_PLANKS);
        Skitter s = h.spawn(Content.SKITTERS.get(Species.MEDIUM).get(), new BlockPos(8, 2, 2));
        s.setNoAi(true);
        Player p = shooter(h, 1, 2, 2, Gun.ROCKET_LAUNCHER, "explosive_rocket", 1);
        pull(h, p, s.getBoundingBox().getCenter());
        h.succeedWhen(() -> {
            h.assertFalse(s.isAlive(), "the enemy still lives");
            h.assertTrue(chest.damage == 0 && FactoryTests.node(h, new BlockPos(8, 2, 4)) == chest, "the chest is whole");
            h.assertBlockPresent(Block.byItem(FactoryTests.ours("iron_deposit")), new BlockPos(8, 1, 3));
            h.assertBlockPresent(Blocks.CHEST, new BlockPos(7, 2, 4));
            h.assertBlockPresent(Blocks.AIR, new BlockPos(8, 1, 2));
            h.assertBlockPresent(Blocks.AIR, new BlockPos(6, 2, 4));
        });
    }

    /** One world where weapons break machines, one where they break nothing. */
    @GameTest(template = "empty", batch = "combat_rules", timeoutTicks = 100)
    public static void rulesDecideWhatWeaponsBreak(GameTestHelper h) {
        floor(h, 10, 6);
        GameRules rules = h.getLevel().getGameRules();
        var server = h.getLevel().getServer();
        rules.getRule(WorldRules.WEAPONS).set(false, server);
        h.setBlock(5, 2, 1, Blocks.GLASS);
        Node chest = FactoryTests.put(h, "iron_chest", 5, 2, 4, Direction.NORTH);
        Player p = shooter(h, 1, 2, 1, Gun.SUBMACHINE_GUN, "magazine", 5), q = shooter(h, 1, 2, 4, Gun.SUBMACHINE_GUN, "magazine", 5);
        toss(h, ThrownItem.Kind.GRENADE, new BlockPos(8, 3, 2));
        h.onEachTick(() -> {
            pull(h, p, h.absoluteVec(new Vec3(5.5, 2.5, 1.5)));
            pull(h, q, h.absoluteVec(new Vec3(5.5, 2.5, 4.5)));
        });
        h.runAtTickTime(20, () -> {
            try {
                h.assertBlockPresent(Blocks.GLASS, new BlockPos(5, 2, 1));
                h.assertBlockPresent(Blocks.STONE, new BlockPos(8, 1, 2));
                h.assertTrue(chest.damage == 0, "the chest was hit");
            } finally {
                rules.getRule(WorldRules.WEAPONS).set(true, server);
            }
            rules.getRule(WorldRules.WEAPONS_MACHINES).set(true, server);
        });
        h.runAtTickTime(50, () -> {
            rules.getRule(WorldRules.WEAPONS_MACHINES).set(false, server);
            h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 2, 1));
            h.assertTrue(chest.damage > 0 || FactoryTests.node(h, new BlockPos(5, 2, 4)) == null, "the chest is whole");
            h.succeed();
        });
    }

    /** A giant machine has many blocks, but one explosion hurts it only once, and only where the world allows it. */
    @GameTest(template = "large", batch = "combat_giant", timeoutTicks = 100)
    public static void explosionHurtsAGiantOnce(GameTestHelper h) {
        Node giant = GiantTests.giant(h);
        GameRules rules = h.getLevel().getGameRules();
        var server = h.getLevel().getServer();
        toss(h, ThrownItem.Kind.GRENADE, new BlockPos(5, 3, 4));
        h.runAtTickTime(30, () -> {
            h.assertTrue(giant.damage == 0, "it was hit for " + giant.damage);
            rules.getRule(WorldRules.WEAPONS_MACHINES).set(true, server);
            // On the other side, because there is a hole on this one.
            toss(h, ThrownItem.Kind.GRENADE, new BlockPos(9, 3, 4));
        });
        h.runAtTickTime(60, () -> {
            rules.getRule(WorldRules.WEAPONS_MACHINES).set(false, server);
            h.assertTrue(giant.damage == 35, "one grenade took " + giant.damage);
            h.succeed();
        });
    }

    /** Bullets go through two panes at once and need a while for wood. Machines behind it stay whole. */
    @GameTest(template = "empty", batch = "combat_glass", timeoutTicks = 200)
    public static void bulletsBreakGlassAndWood(GameTestHelper h) {
        floor(h, 10, 6);
        h.setBlock(3, 2, 2, Blocks.GLASS);
        h.setBlock(4, 2, 2, Blocks.OAK_LEAVES);
        h.setBlock(5, 2, 2, Blocks.OAK_PLANKS);
        Node chest = FactoryTests.put(h, "iron_chest", 6, 2, 2, Direction.NORTH);
        Player p = shooter(h, 1, 2, 2, Gun.SUBMACHINE_GUN, "magazine", 5);
        Vec3 at = h.absoluteVec(new Vec3(5.5, 2.5, 2.5));
        h.onEachTick(() -> {
            if (h.getTick() == 5 || h.getTick() > 10) pull(h, p, at);
        });
        h.runAtTickTime(8, () -> {
            h.assertBlockPresent(Blocks.AIR, new BlockPos(3, 2, 2));
            h.assertBlockPresent(Blocks.AIR, new BlockPos(4, 2, 2));
            h.assertBlockPresent(Blocks.OAK_PLANKS, new BlockPos(5, 2, 2));
        });
        h.runAtTickTime(100, () -> {
            h.assertBlockPresent(Blocks.AIR, new BlockPos(5, 2, 2));
            h.assertTrue(chest.damage == 0, "the chest was hit");
            h.succeed();
        });
    }

    /** Wood burns, snow melts, and the capsule that slows also puts the fire out. Each shot has only a chance, so it goes on until it works. */
    @GameTest(template = "empty", batch = "combat_burn", timeoutTicks = 500)
    public static void flamesBurnWood(GameTestHelper h) {
        floor(h, 10, 6);
        for (int z = 0; z < 6; z++) for (int y = 2; y < 4; y++) h.setBlock(6, y, z, z < 3 ? Blocks.OAK_PLANKS : Blocks.SNOW_BLOCK);
        Node chest = FactoryTests.put(h, "iron_chest", 5, 2, 0, Direction.NORTH);
        GameRules rules = h.getLevel().getGameRules();
        var server = h.getLevel().getServer();
        boolean spread = rules.getBoolean(GameRules.RULE_DOFIRETICK);
        rules.getRule(GameRules.RULE_DOFIRETICK).set(true, server);
        Player p = shooter(h, 1, 2, 2, Gun.FLAMETHROWER, "flame_fuel", 4);
        int[] fires = {0};
        long[] doused = {0};
        h.onEachTick(() -> {
            fires[0] = Math.max(fires[0], count(h, Blocks.FIRE));
            boolean wood = count(h, Blocks.OAK_PLANKS) == 6, snow = count(h, Blocks.SNOW_BLOCK) == 6;
            if (wood || snow) {
                pull(h, p, h.absoluteVec(new Vec3(6, 2.5 + h.getTick() % 2, wood ? 1.5 : 4.5)));
            } else if (doused[0] == 0) {
                doused[0] = h.getTick();
                h.setBlock(3, 2, 4, Blocks.FIRE);
                toss(h, ThrownItem.Kind.SLOWDOWN_CAPSULE, new BlockPos(4, 3, 2));
            }
        });
        h.succeedWhen(() -> {
            h.assertTrue(doused[0] > 0, "the wood or the snow is whole");
            h.assertTrue(h.getTick() > doused[0] && count(h, Blocks.FIRE) == 0, "it still burns");
            h.assertTrue(fires[0] > 0, "there was no fire");
            h.assertTrue(chest.damage == 0, "the chest was hit");
            rules.getRule(GameRules.RULE_DOFIRETICK).set(spread, server);
        });
    }

    /** The cloud lasts for 400 ticks and picks its places at random, so some plants may live. */
    @GameTest(template = "empty", batch = "combat_plants", timeoutTicks = 500)
    public static void poisonKillsPlants(GameTestHelper h) {
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) h.setBlock(x, 1, z, Blocks.GRASS_BLOCK);
        for (int x = 1; x < 8; x++) for (int z = 4; z < 7; z++) h.setBlock(x, 2, z, Blocks.POPPY);
        h.setBlock(5, 2, 2, Blocks.OAK_LOG);
        toss(h, ThrownItem.Kind.POISON_CAPSULE, new BlockPos(4, 4, 3));
        h.succeedWhen(() -> {
            h.assertTrue(count(h, Blocks.GRASS_BLOCK) < 50, count(h, Blocks.GRASS_BLOCK) + " of 81 blocks are still green");
            h.assertTrue(count(h, Blocks.POPPY) < 14, count(h, Blocks.POPPY) + " of 21 flowers are alive");
            h.assertBlockPresent(Blocks.OAK_LOG, new BlockPos(5, 2, 2));
        });
    }

    private static int count(GameTestHelper h, Block b) {
        return (int) BlockPos.betweenClosedStream(h.getBounds().deflate(0.5)).filter(p -> h.getLevel().getBlockState(p).is(b)).count();
    }

    @GameTest(template = "empty", batch = "combat_flame", timeoutTicks = 100)
    public static void flamesGoThroughArmour(GameTestHelper h) {
        floor(h, 10, 6);
        Skitter s = h.spawn(Content.SKITTERS.get(Species.BIG).get(), new BlockPos(5, 2, 2));
        s.setNoAi(true);
        Player p = shooter(h, 1, 2, 2, Gun.FLAMETHROWER, "flame_fuel", 1);
        h.onEachTick(() -> {
            if (s.isAlive()) pull(h, p, s.getBoundingBox().getCenter());
        });
        // 375 points at 120 a second.
        h.runAtTickTime(40, () -> h.assertTrue(s.isAlive() && s.isOnFire(), "it burns"));
        h.succeedWhen(() -> h.assertFalse(s.isAlive(), "it still lives"));
    }

    private static Thrown toss(GameTestHelper h, ThrownItem.Kind kind, BlockPos at) {
        Thrown t = Arsenal.THROWN_ENTITY.get().create(h.getLevel());
        t.setItem(new ItemStack(Arsenal.THROWN.get(kind).get()));
        t.setPos(h.absoluteVec(Vec3.atCenterOf(at)));
        t.setDeltaMovement(0, -0.2, 0);
        h.getLevel().addFreshEntity(t);
        return t;
    }

    /** One capsule holds 320 points, and a small worm has 200. */
    @GameTest(template = "empty", batch = "combat_poison", timeoutTicks = 500)
    public static void poisonKillsAWorm(GameTestHelper h) {
        floor(h, 10, 6);
        WormMob w = h.spawn(Content.WORMS.get(Worm.SMALL).get(), new BlockPos(4, 2, 3));
        Skitter s = h.spawn(Content.SKITTERS.get(Species.GIANT).get(), new BlockPos(7, 2, 3));
        s.setNoAi(true);
        toss(h, ThrownItem.Kind.SLOWDOWN_CAPSULE, new BlockPos(6, 4, 1));
        toss(h, ThrownItem.Kind.POISON_CAPSULE, new BlockPos(6, 4, 4));
        h.succeedWhen(() -> {
            h.assertTrue(s.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "slowed down");
            h.assertFalse(w.isAlive(), "the worm still lives");
            h.killAllEntitiesOfClass(PoisonCloud.class);
        });
    }

    /** A worm hits a building from far away, over a wall, and stays where it is. */
    @GameTest(template = "large", batch = "combat_worm", timeoutTicks = 400)
    public static void wormSpitsAtBuildings(GameTestHelper h) {
        for (Node n : java.util.List.copyOf(FactoryTests.factory(h).nodes())) h.getLevel().removeBlock(BlockPos.of(n.pos), false);
        floor(h, 15, 15);
        WormMob w = h.spawn(Content.WORMS.get(Worm.SMALL).get(), new BlockPos(1, 2, 7));
        Vec3 home = w.position();
        Node turret = FactoryTests.put(h, "gun_turret", 13, 2, 7, Direction.WEST);
        h.succeedWhen(() -> {
            h.assertTrue(turret.damage >= 2 * Worm.SMALL.damage, "hit for " + turret.damage);
            h.assertTrue(w.position().distanceToSqr(home) < 0.01, "it moved");
        });
    }

    /** Spitters of a group stop before a turret and spit at it. */
    @GameTest(template = "large", batch = "combat_spitter", timeoutTicks = 1200, skyAccess = true)
    public static void spittersKeepTheirDistance(GameTestHelper h) {
        for (Node n : java.util.List.copyOf(FactoryTests.factory(h).nodes())) h.getLevel().removeBlock(BlockPos.of(n.pos), false);
        floor(h, 15, 15);
        Node turret = FactoryTests.put(h, "gun_turret", 13, 2, 7, Direction.WEST);
        BlockPos from = h.absolutePos(new BlockPos(1, 2, 7)), to = h.absolutePos(new BlockPos(13, 2, 7));
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(h.getLevel());
        h.getLevel().players().add(player);
        player.moveTo(to.getX(), to.getY() + 40, to.getZ());
        long target = ferroworks.core.swarm.Cell.at(to.getX(), to.getZ());
        for (int x = -1; x < 3; x++) for (int z = -1; z < 3; z++) h.getLevel().setChunkForced(ferroworks.core.swarm.Cell.x(target) * 2 + x, ferroworks.core.swarm.Cell.z(target) * 2 + z, true);
        var swarm = FactoryLevel.get(h.getLevel()).swarm;
        Hive.Group[] group = {null};
        // How far the spitters are from the turret, on average. One that appears close to it takes a moment to notice it.
        double[] away = {0};
        h.onEachTick(() -> {
            // A group that finds no way at once gives up. Nests would send the next one.
            if (!swarm.hive.groups().contains(group[0])) group[0] = swarm.hive.muster(from.getX(), from.getZ(), target, Species.MEDIUM_SPITTER, 3);
            away[0] = h.getLevel().getEntities(Content.SKITTERS.get(Species.MEDIUM_SPITTER).get(), h.getBounds(), s -> true).stream()
                    .mapToDouble(s -> Math.sqrt(s.distanceToSqr(Vec3.atCenterOf(to)))).average().orElse(away[0]);
        });
        h.succeedWhen(() -> {
            h.assertTrue(FactoryTests.node(h, new BlockPos(13, 2, 7)) == null, "the turret still stands, damage " + turret.damage);
            h.assertTrue(away[0] > 4, "they are only " + away[0] + " blocks away");
            swarm.hive.disband(group[0]);
            h.killAllEntitiesOfClass(Skitter.class);
            h.getLevel().players().remove(player);
        });
    }

    /** Every new item can be made, and turrets take uranium rounds. */
    @GameTest(template = "empty")
    public static void arsenalCanBeMade(GameTestHelper h) {
        var recipes = FactoryTests.factory(h).catalog.recipes;
        for (var item : Arsenal.TAB) {
            String name = item.getId().toString();
            h.assertTrue(recipes.values().stream().anyMatch(r -> java.util.Arrays.stream(r.out()).anyMatch(o -> FactoryTests.factory(h).catalog.items.name(o.item()).equals(name))), "no recipe for " + name);
        }
        Node turret = FactoryTests.put(h, "gun_turret", 2, 2, 2, Direction.NORTH);
        h.assertTrue(turret.accepts(FactoryTests.id(h, FactoryTests.ours("uranium_magazine"))) > 0, "turrets take uranium rounds");
        h.succeed();
    }
}
