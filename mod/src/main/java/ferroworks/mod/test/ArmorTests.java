package ferroworks.mod.test;

import com.mojang.authlib.GameProfile;
import ferroworks.core.Factory;
import ferroworks.core.node.Node;
import ferroworks.core.robot.Order;
import ferroworks.core.robot.Roboport;
import ferroworks.core.swarm.Species;
import ferroworks.mod.Content;
import ferroworks.mod.FactoryLevel;
import ferroworks.mod.Ferroworks;
import ferroworks.mod.armor.Armory;
import ferroworks.mod.armor.Charge;
import ferroworks.mod.armor.Gear;
import ferroworks.mod.armor.Grid;
import ferroworks.mod.armor.Suit;
import ferroworks.mod.armor.SuitItem;
import ferroworks.mod.armor.SuitMenu;
import ferroworks.mod.armor.Suits;
import ferroworks.mod.blueprint.Blueprint;
import ferroworks.mod.blueprint.BlueprintItem;
import ferroworks.mod.robot.Crew;
import ferroworks.mod.robot.PlannerItem;
import ferroworks.mod.robot.Robots;
import ferroworks.mod.swarm.Skitter;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.give;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** Armour and its equipment. Each test with a player is a batch of its own, because armour looks at everything around it. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class ArmorTests {
    private ArmorTests() {}

    private static final String ROOM = "large", NAME = "armor-test";

    /** A player who is really in the world, stands still in the air, and gets ticks. */
    private static ServerPlayer player(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MinecraftServer server = level.getServer();
        // One that a failed test has left behind.
        leave(server);
        for (Order o : List.copyOf(factory(h).fleet.orders())) factory(h).fleet.cancel(o.pos);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), NAME), false);
        ServerPlayer p = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        server.getPlayerList().placeNewPlayer(connection, p, cookie);
        p.setGameMode(GameType.SURVIVAL);
        p.getInventory().clearContent();
        p.setNoGravity(true);
        to(h, p, 7.5, 2, 7.5);
        h.onEachTick(() -> {
            if (!p.isRemoved()) p.doTick();
        });
        return p;
    }

    private static void to(GameTestHelper h, ServerPlayer p, double x, double y, double z) {
        Vec3 at = h.absoluteVec(new Vec3(x, y, z));
        p.moveTo(at.x, at.y, at.z, 0, 0);
    }

    private static void leave(MinecraftServer server) {
        for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) if (p.getGameProfile().getName().equals(NAME)) server.getPlayerList().remove(p);
    }

    private static void done(GameTestHelper h) {
        leave(h.getLevel().getServer());
        h.succeed();
    }

    /** An armour with these pieces in it and so much energy, in kilojoules. */
    private static ItemStack suit(Suit suit, int energy, Gear... gear) {
        ItemStack s = Armory.SUITS.get(suit).toStack();
        Grid g = Grid.EMPTY;
        for (Gear x : gear) {
            g = g.with(suit, x);
            if (g == null) throw new IllegalArgumentException("no room for " + x);
        }
        s.set(Armory.GRID.get(), g);
        s.set(Armory.CHARGE.get(), new Charge(energy, 0, false));
        return s;
    }

    private static ItemStack wear(ServerPlayer p, ItemStack s) {
        p.setItemSlot(EquipmentSlot.CHEST, s);
        return p.getItemBySlot(EquipmentSlot.CHEST);
    }

    private static void hurt(ServerPlayer p, net.minecraft.world.damagesource.DamageSource by, float amount) {
        p.invulnerableTime = 0;
        p.setHealth(p.getMaxHealth());
        p.hurt(by, amount);
    }

    private static void near(GameTestHelper h, double expected, double found, String what) {
        h.assertTrue(Math.abs(expected - found) < 0.02, what + ": " + found + " instead of " + expected);
    }

    // ---- Armour ----

    @GameTest(template = ROOM, batch = "armor_protects", timeoutTicks = 200)
    public static void armorProtects(GameTestHelper h) {
        ServerPlayer p = player(h);
        var sources = h.getLevel().damageSources();
        // Players who have just joined cannot be hurt.
        h.runAfterDelay(80, () -> {
            float last = 0;
            for (Suit s : Suit.values()) {
                wear(p, suit(s, 0));
                p.doTick();
                near(h, s.armor, p.getAttributeValue(Attributes.ARMOR), "armour of " + s.id());
                near(h, s.toughness, p.getAttributeValue(Attributes.ARMOR_TOUGHNESS), "toughness of " + s.id());
                // Burning ignores points of armour, so only the part against fire is left.
                hurt(p, sources.onFire(), 10);
                near(h, 20 - 10 * (100 - s.fire) / 100.0, p.getHealth(), "fire in " + s.id());
                hurt(p, sources.generic(), 10);
                near(h, 10, p.getHealth(), "what ignores armour in " + s.id());
                hurt(p, sources.mobAttack(h.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(1, 2, 1))), 10);
                h.assertTrue(p.getHealth() > last && p.getHealth() < 20, s.id() + " is better than the one before, " + p.getHealth());
                last = p.getHealth();
                h.assertTrue(!p.getItemBySlot(EquipmentSlot.CHEST).isDamageableItem(), "it does not wear out");
            }
            done(h);
        });
    }

    @GameTest(template = ROOM)
    public static void armorCanBeMade(GameTestHelper h) {
        var catalog = factory(h).catalog;
        for (var item : Armory.TAB) {
            String name = item.getId().toString();
            h.assertTrue(catalog.recipes.values().stream().anyMatch(r -> Arrays.stream(r.out()).anyMatch(o -> catalog.items.name(o.item()).equals(name))), "no recipe for " + name);
        }
        h.succeed();
    }

    // ---- The window ----

    private static int button(int action, int x, int y) {
        return action * 100 + y * 10 + x;
    }

    private static int all(ServerPlayer p, Gear g) {
        Item item = Armory.GEAR.get(g).get();
        ItemStack held = p.containerMenu.getCarried();
        int n = p.getInventory().countItem(item) + (held.is(item) ? held.getCount() : 0);
        for (Grid.Piece x : SuitItem.grid(Suits.worn(p)).pieces()) if (x.gear() == g) n++;
        return n;
    }

    /** Equipment goes in, comes out and changes places, and none of it is lost or doubled. */
    @GameTest(template = ROOM, batch = "armor_window")
    public static void gridTakesEquipment(GameTestHelper h) {
        ServerPlayer p = player(h);
        wear(p, suit(Suit.MODULAR_ARMOR, 0));
        p.getInventory().setItem(9, Armory.GEAR.get(Gear.PERSONAL_BATTERY).toStack(3));
        p.getInventory().setItem(10, Armory.GEAR.get(Gear.ENERGY_SHIELD).toStack(8));
        p.getInventory().setItem(11, Armory.GEAR.get(Gear.PORTABLE_FISSION_REACTOR).toStack(1));
        Suits.open(p);
        h.assertTrue(p.containerMenu instanceof SuitMenu, "the window is open");
        SuitMenu m = (SuitMenu) p.containerMenu;
        java.util.function.Supplier<Grid> grid = () -> SuitItem.grid(Suits.worn(p));

        m.setCarried(p.getInventory().removeItemNoUpdate(9));
        h.assertTrue(m.clickMenuButton(p, button(SuitMenu.PUT, 0, 0)) && m.getCarried().getCount() == 2, "one battery is in");
        h.assertFalse(m.clickMenuButton(p, button(SuitMenu.PUT, 0, 1)), "there is one already, and two are held");
        h.assertFalse(m.clickMenuButton(p, button(SuitMenu.PUT, 3, 4)), "it would stick out at the bottom");
        h.assertFalse(m.clickMenuButton(p, button(SuitMenu.PUT, 9, 0)), "outside");
        h.assertFalse(m.clickMenuButton(p, -1) || m.clickMenuButton(p, 990), "no such button");
        h.assertTrue(m.clickMenuButton(p, button(SuitMenu.PUT, 4, 3)) && m.getCarried().getCount() == 1, "in the last corner");
        h.assertTrue(grid.get().capacity() == 2 * Gear.PERSONAL_BATTERY.stores && all(p, Gear.PERSONAL_BATTERY) == 3, "three batteries");
        Suits.worn(p).set(Armory.CHARGE.get(), new Charge(40_000, 0, false));

        // What is held changes places with a single piece below it, not with two.
        ItemStack battery = m.getCarried();
        m.setCarried(p.getInventory().removeItemNoUpdate(11));
        h.assertFalse(m.clickMenuButton(p, button(SuitMenu.PUT, 2, 0)), "half outside");
        h.assertTrue(m.clickMenuButton(p, button(SuitMenu.PUT, 0, 0)), "the reactor takes the place of the battery");
        h.assertTrue(m.getCarried().is(Armory.GEAR.get(Gear.PERSONAL_BATTERY).get()) && all(p, Gear.PORTABLE_FISSION_REACTOR) == 1, "and the battery is held");
        h.assertTrue(SuitItem.charge(Suits.worn(p)).energy() == Gear.PERSONAL_BATTERY.stores, "one battery holds half");
        battery.grow(1);
        m.setCarried(ItemStack.EMPTY);
        p.getInventory().setItem(9, battery);
        h.assertTrue(m.clickMenuButton(p, button(SuitMenu.PUT, 2, 2)) && m.getCarried().is(Armory.GEAR.get(Gear.PORTABLE_FISSION_REACTOR).get()), "an empty hand takes a piece at any of its cells");
        m.setCarried(ItemStack.EMPTY);

        // With the shift key as many go in as there is room for: 5 by 5 cells with a battery in the corner hold four.
        int slot = -1;
        for (int i = 1; i < m.slots.size(); i++) if (m.getSlot(i).getItem().is(Armory.GEAR.get(Gear.ENERGY_SHIELD).get())) slot = i;
        m.clicked(slot, 0, ClickType.QUICK_MOVE, p);
        h.assertTrue(grid.get().count(Gear.ENERGY_SHIELD) == 4 && all(p, Gear.ENERGY_SHIELD) == 8, "four shields, " + grid.get().count(Gear.ENERGY_SHIELD));
        for (int x = 0; x < 5; x++) for (int y = 0; y < 5; y++) {
            int cx = x, cy = y;
            h.assertTrue(grid.get().pieces().stream().filter(o -> o.covers(cx, cy)).count() <= 1, "nothing overlaps");
        }
        m.setCarried(Armory.GEAR.get(Gear.PORTABLE_FISSION_REACTOR).toStack());
        h.assertFalse(m.clickMenuButton(p, button(SuitMenu.PUT, 0, 0)), "it cannot change places with four");
        m.setCarried(ItemStack.EMPTY);
        h.assertTrue(m.clickMenuButton(p, button(SuitMenu.SWITCH, 0, 0)) && grid.get().shield() == 150, "one is off");
        h.assertFalse(m.clickMenuButton(p, button(SuitMenu.SWITCH, 4, 3)), "batteries have no switch");
        h.assertTrue(m.clickMenuButton(p, button(SuitMenu.TAKE, 0, 0)) && grid.get().shield() == 150 && all(p, Gear.ENERGY_SHIELD) == 8, "back into the inventory");
        m.clicked(0, 0, ClickType.PICKUP, p);
        m.clicked(0, 0, ClickType.QUICK_MOVE, p);
        h.assertTrue(m.getCarried().isEmpty() && !Suits.worn(p).isEmpty(), "the armour stays on");

        ItemStack is = Suits.worn(p), saved = ItemStack.parseOptional(h.getLevel().registryAccess(), (CompoundTag) is.save(h.getLevel().registryAccess()));
        h.assertTrue(ItemStack.isSameItemSameComponents(is, saved), "it is saved with everything in it");
        p.closeContainer();
        done(h);
    }

    // ---- What the equipment does ----

    /** The reactor fills the battery and the shields, and the shields take the blow. */
    @GameTest(template = ROOM, batch = "armor_shield", timeoutTicks = 300)
    public static void shieldsTakeTheBlow(GameTestHelper h) {
        ServerPlayer p = player(h);
        wear(p, suit(Suit.POWER_ARMOR, 0, Gear.PORTABLE_FISSION_REACTOR, Gear.PERSONAL_BATTERY, Gear.ENERGY_SHIELD, Gear.ENERGY_SHIELD));
        h.runAfterDelay(120, () -> {
            Charge c = SuitItem.charge(Suits.worn(p));
            h.assertTrue(c.shield() == 100, "the shields are full, " + c);
            // 750 kW for about six seconds, less 100 points at 20 kJ.
            h.assertTrue(c.energy() > 2000 && c.energy() < 3000, "the rest is stored, " + c);
            hurt(p, h.getLevel().damageSources().generic(), 6);
            near(h, 20, p.getHealth(), "nothing comes through");
            near(h, 40, SuitItem.charge(Suits.worn(p)).shield(), "the shield is weaker");
            hurt(p, h.getLevel().damageSources().generic(), 6);
            near(h, 18, p.getHealth(), "the rest comes through");
            hurt(p, h.getLevel().damageSources().starve(), 3);
            near(h, 17, p.getHealth(), "hunger is no blow");
        });
        h.runAfterDelay(160, () -> {
            h.assertTrue(SuitItem.charge(Suits.worn(p)).shield() > 20, "it recovers");
            hurt(p, h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
            h.assertTrue(p.isDeadOrDying(), "nothing keeps off the command that kills");
            done(h);
        });
    }

    @GameTest(template = ROOM, batch = "armor_walk", timeoutTicks = 200)
    public static void equipmentHelpsToGetAround(GameTestHelper h) {
        ServerPlayer p = player(h);
        double slow = p.getAttributeValue(Attributes.MOVEMENT_SPEED);
        BlockPos belt = new BlockPos(3, 1, 3);
        put(h, "transport_belt", 3, 1, 3, Direction.EAST);
        Runnable step = () -> {
            p.setDeltaMovement(Vec3.ZERO);
            var state = h.getBlockState(belt);
            state.getBlock().stepOn(h.getLevel(), h.absolutePos(belt), state, p);
        };
        step.run();
        h.assertTrue(p.getDeltaMovement().horizontalDistance() > 0.01, "a belt carries players");
        wear(p, suit(Suit.POWER_ARMOR, 5000, Gear.PERSONAL_BATTERY, Gear.EXOSKELETON, Gear.EXOSKELETON, Gear.NIGHT_VISION, Gear.BELT_IMMUNITY));
        h.runAfterDelay(25, () -> {
            near(h, slow * 1.6, p.getAttributeValue(Attributes.MOVEMENT_SPEED), "speed with two");
            h.assertTrue(p.hasEffect(MobEffects.NIGHT_VISION), "sees at night");
            step.run();
            h.assertTrue(p.getDeltaMovement().horizontalDistance() == 0, "stands firm");
            Charge c = SuitItem.charge(Suits.worn(p));
            Suits.worn(p).set(Armory.CHARGE.get(), c.energy(0));
        });
        h.runAfterDelay(50, () -> {
            near(h, slow, p.getAttributeValue(Attributes.MOVEMENT_SPEED), "speed without energy");
            h.assertFalse(p.hasEffect(MobEffects.NIGHT_VISION), "dark again");
            step.run();
            h.assertTrue(p.getDeltaMovement().horizontalDistance() > 0.01, "the belt carries again");
            Suits.worn(p).set(Armory.CHARGE.get(), new Charge(5000, 0, false));
        });
        h.runAfterDelay(75, () -> {
            near(h, slow * 1.6, p.getAttributeValue(Attributes.MOVEMENT_SPEED), "speed with new energy");
            wear(p, ItemStack.EMPTY);
        });
        h.runAfterDelay(80, () -> {
            near(h, slow, p.getAttributeValue(Attributes.MOVEMENT_SPEED), "speed without armour");
            h.assertFalse(p.hasEffect(MobEffects.NIGHT_VISION), "dark without armour");
            done(h);
        });
    }

    private static Skitter enemy(GameTestHelper h, Species kind, int x, int z) {
        Skitter s = h.spawn(Content.SKITTERS.get(kind).get(), new BlockPos(x, 2, z));
        s.setNoAi(true);
        s.setNoGravity(true);
        s.setHealth(s.getMaxHealth());
        return s;
    }

    @GameTest(template = ROOM, batch = "armor_laser", timeoutTicks = 300)
    public static void lasersShootWhatTheySee(GameTestHelper h) {
        ServerPlayer p = player(h);
        Skitter seen = enemy(h, Species.SMALL, 11, 7), hidden = enemy(h, Species.SMALL, 7, 12);
        for (int x = 4; x < 12; x++) for (int y = 1; y < 7; y++) h.setBlock(x, y, 10, Blocks.STONE);
        var pig = h.spawn(net.minecraft.world.entity.EntityType.PIG, new BlockPos(5, 2, 7));
        wear(p, suit(Suit.POWER_ARMOR, 10_000, Gear.PERSONAL_BATTERY, Gear.PERSONAL_LASER_DEFENSE, Gear.PERSONAL_LASER_DEFENSE));
        h.runAfterDelay(120, () -> {
            h.assertFalse(seen.isAlive(), "the enemy in the open is dead");
            h.assertTrue(hidden.isAlive() && hidden.getHealth() == hidden.getMaxHealth(), "the one behind the wall is not");
            h.assertTrue(pig.isAlive() && pig.getHealth() == pig.getMaxHealth(), "animals are left alone");
            int used = 10_000 - SuitItem.charge(Suits.worn(p)).energy();
            h.assertTrue(used > 0 && used % Gear.SHOT == 0 && used < 1000, "energy for a few shots, " + used);
            done(h);
        });
    }

    @GameTest(template = ROOM, batch = "armor_discharge", timeoutTicks = 200)
    public static void dischargeHitsEverythingNear(GameTestHelper h) {
        ServerPlayer p = player(h);
        Skitter small = enemy(h, Species.SMALL, 9, 9), big = enemy(h, Species.BIG, 5, 5);
        wear(p, suit(Suit.POWER_ARMOR, 5000, Gear.PERSONAL_BATTERY, Gear.DISCHARGE_DEFENSE));
        float before = big.getHealth();
        Suits.discharge(p);
        int left = SuitItem.charge(Suits.worn(p)).energy();
        h.assertTrue(left == 5000 - Gear.DISCHARGE, "it takes its energy, " + left);
        h.assertTrue(small.isDeadOrDying() && big.getHealth() < before, "both are hit");
        float after = big.getHealth();
        Suits.worn(p).set(Armory.CHARGE.get(), new Charge(20_000, 0, false));
        Suits.discharge(p);
        h.assertTrue(big.getHealth() == after, "not twice at once");
        h.runAfterDelay(60, () -> {
            Suits.worn(p).set(Armory.CHARGE.get(), new Charge(100, 0, false));
            Suits.discharge(p);
            h.assertTrue(big.getHealth() == after && SuitItem.charge(Suits.worn(p)).energy() == 100, "not without energy");
            big.discard();
            Suits.worn(p).set(Armory.CHARGE.get(), new Charge(20_000, 0, false));
            Suits.discharge(p);
            h.assertTrue(SuitItem.charge(Suits.worn(p)).energy() == 20_000, "nothing is wasted when nobody is there");
            done(h);
        });
    }

    /** Ten units of other mods are a kilojoule, as at machines. */
    @GameTest(template = ROOM)
    public static void otherModsCanChargeArmor(GameTestHelper h) {
        ItemStack s = suit(Suit.MODULAR_ARMOR, 0, Gear.PERSONAL_BATTERY);
        var store = s.getCapability(Capabilities.EnergyStorage.ITEM);
        h.assertTrue(store != null && store.canReceive() && !store.canExtract(), "it can be charged");
        h.assertTrue(store.getMaxEnergyStored() == 200_000 && store.receiveEnergy(1005, true) == 1000 && store.getEnergyStored() == 0, "only asked");
        h.assertTrue(store.receiveEnergy(1005, false) == 1000 && SuitItem.charge(s).energy() == 100, "charged");
        h.assertTrue(store.receiveEnergy(1_000_000, false) == 199_000 && store.receiveEnergy(100, false) == 0, "full");
        h.assertTrue(Armory.SUITS.get(Suit.HEAVY_ARMOR).toStack().getCapability(Capabilities.EnergyStorage.ITEM) == null, "no grid, no energy");
        h.succeed();
    }

    // ---- Personal robots ----

    private static ServerPlayer builder(GameTestHelper h, int robots) {
        for (Roboport old : List.copyOf(factory(h).fleet.ports())) h.getLevel().removeBlock(BlockPos.of(old.pos), false);
        ServerPlayer p = player(h);
        wear(p, suit(Suit.POWER_ARMOR, 60_000, Gear.PERSONAL_ROBOPORT, Gear.PERSONAL_BATTERY, Gear.PERSONAL_BATTERY));
        p.getInventory().add(new ItemStack(Robots.CONSTRUCTION.get(), robots));
        // Orders are only taken where some robot can come, and the armour knows its reach after a tick.
        p.doTick();
        return p;
    }

    private static int has(ServerPlayer p, Item item) {
        return p.getInventory().countItem(item);
    }

    /** They take a chest away with what is in it, and build it again somewhere else out of the inventory. */
    @GameTest(template = ROOM, batch = "armor_robots", timeoutTicks = 1200)
    public static void personalRobotsTakeAwayAndBuild(GameTestHelper h) {
        Factory f = factory(h);
        ServerPlayer p = builder(h, 3);
        give(h, put(h, "iron_chest", 3, 1, 3, Direction.NORTH), Items.COAL, 9);
        h.setBlock(4, 1, 3, Blocks.STONE_BRICKS);
        Blueprint b = Blueprint.copy(h.getLevel(), f, h.absolutePos(new BlockPos(3, 1, 3)), h.absolutePos(new BlockPos(4, 1, 3)));
        PlannerItem.mark(h.getLevel(), p, PlannerItem.Mode.MACHINES, h.absolutePos(new BlockPos(3, 1, 3)), h.absolutePos(new BlockPos(3, 1, 3)));
        BlockPos at = h.absolutePos(new BlockPos(11, 1, 11)), origin = b.origin(at);
        boolean[] flew = {false};
        h.startSequence().thenWaitUntil(() -> {
            flew[0] |= Crew.of(p).flying() > 0;
            h.assertTrue(has(p, ours("iron_chest")) == 1 && has(p, Items.COAL) == 9 && has(p, Robots.CONSTRUCTION.get()) == 3, "the chest is in the inventory with everything in it");
        }).thenExecute(() -> {
            h.assertTrue(flew[0] && f.fleet.orders().isEmpty(), "a robot has brought it");
            BlueprintItem.paste(h.getLevel(), p, b, at);
            p.getInventory().add(new ItemStack(Items.STONE_BRICKS, 5));
        }).thenWaitUntil(() -> {
            h.assertTrue(f.at(origin.asLong()) != null && h.getLevel().getBlockState(origin.east()).is(Blocks.STONE_BRICKS), "both are built");
            h.assertTrue(has(p, Robots.CONSTRUCTION.get()) == 3 && Crew.of(p).flying() == 0, "all robots are back");
        }).thenExecute(() -> {
            h.assertTrue(has(p, ours("iron_chest")) == 0 && has(p, Items.STONE_BRICKS) == 4 && f.fleet.orders().isEmpty(), "what was used is gone");
            h.assertTrue(SuitItem.charge(Suits.worn(p)).energy() < 60_000, "it took energy");
            leave(h.getLevel().getServer());
        }).thenSucceed();
    }

    @GameTest(template = ROOM, batch = "armor_mend", timeoutTicks = 900)
    public static void personalRobotsRepair(GameTestHelper h) {
        ServerPlayer p = builder(h, 1);
        Node wall = put(h, "wall", 3, 1, 3, Direction.NORTH);
        FactoryLevel.get(h.getLevel()).hurt(wall, 150);
        ItemStack kit = new ItemStack(ours("repair_kit"));
        p.getInventory().add(kit);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(wall.damage == 0 && has(p, Robots.CONSTRUCTION.get()) == 1, "damage " + wall.damage)).thenExecute(() -> {
            h.assertTrue(p.getInventory().items.stream().anyMatch(s -> s.is(ours("repair_kit")) && s.getDamageValue() > 0), "the kit is used up a little");
            leave(h.getLevel().getServer());
        }).thenSucceed();
    }

    /** A robot in the air comes home with its cargo when the player leaves or dies, and a save knows it. */
    @GameTest(template = ROOM, batch = "armor_leave", timeoutTicks = 300)
    public static void robotsInTheAirAreNotLost(GameTestHelper h) {
        Factory f = factory(h);
        ServerPlayer p = builder(h, 1);
        h.setBlock(4, 1, 3, Blocks.STONE_BRICKS);
        Blueprint b = Blueprint.copy(h.getLevel(), f, h.absolutePos(new BlockPos(4, 1, 3)), h.absolutePos(new BlockPos(4, 1, 3)));
        BlueprintItem.paste(h.getLevel(), p, b, h.absolutePos(new BlockPos(13, 1, 13)));
        p.getInventory().add(new ItemStack(Items.STONE_BRICKS, 1));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(Crew.of(p).flying() == 1, "it flies")).thenExecute(() -> {
            h.assertTrue(has(p, Items.STONE_BRICKS) == 0 && has(p, Robots.CONSTRUCTION.get()) == 0, "with the block");
            var registries = h.getLevel().registryAccess();
            var saved = Crew.SAVED.write(Crew.of(p), registries);
            h.assertTrue(saved != null && saved.size() == 2, "both are in the save");
            Crew read = Crew.SAVED.read(p, saved, registries);
            h.assertTrue(Crew.SAVED.write(read, registries).equals(saved), "and in the next one");
            Crew.of(p).home(p);
            h.assertTrue(has(p, Items.STONE_BRICKS) == 1 && has(p, Robots.CONSTRUCTION.get()) == 1 && Crew.of(p).flying() == 0, "back at once");
            h.assertTrue(Crew.SAVED.write(Crew.of(p), registries) == null, "nothing is saved twice");
            for (Order o : List.copyOf(f.fleet.orders())) f.fleet.cancel(o.pos);
            leave(h.getLevel().getServer());
        }).thenSucceed();
    }
}
