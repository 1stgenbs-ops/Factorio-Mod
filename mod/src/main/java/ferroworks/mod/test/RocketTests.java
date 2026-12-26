package ferroworks.mod.test;

import ferroworks.core.Shape;
import ferroworks.core.node.Body;
import ferroworks.core.node.RocketSilo;
import ferroworks.mod.Ferroworks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import ferroworks.mod.menu.NodeMenu;
import net.minecraft.world.entity.player.Player;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static ferroworks.mod.test.BigTests.body;
import static ferroworks.mod.test.BigTests.build;
import static ferroworks.mod.test.FactoryTests.factory;
import static ferroworks.mod.test.FactoryTests.id;
import static ferroworks.mod.test.FactoryTests.ours;
import static ferroworks.mod.test.FactoryTests.put;

/** The rocket silo and space science in the world. */
@GameTestHolder(Ferroworks.ID)
@PrefixGameTestTemplate(false)
public final class RocketTests {
    private static RocketSilo silo(GameTestHelper h) {
        return (RocketSilo) put(h, "rocket_silo", 6, 1, 2, Direction.NORTH);
    }

    private static void power(GameTestHelper h, RocketSilo s) {
        IEnergyStorage wall = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, BlockPos.of(s.pos), Direction.NORTH);
        h.assertTrue(wall != null, "the silo takes power");
        h.onEachTick(() -> wall.receiveEnergy(1_000_000, false));
    }

    private static void fill(GameTestHelper h, RocketSilo s, int n) {
        for (String item : new String[]{"light_structure", "rocket_fuel", "rocket_control_unit"}) {
            int id = id(h, ours(item));
            h.assertTrue(s.accepts(id) >= n, "takes " + item);
            s.insert(id, n);
        }
    }

    @GameTest(template = "huge")
    public static void rocketSiloIsFiveByFourByFiveAndFormsByItself(GameTestHelper h) {
        RocketSilo s = silo(h);
        Body b = body(s);
        h.assertTrue(b.size().equals(new Shape.Size(5, 4, 5)), "5 x 4 x 5, not " + b.size());
        h.assertFalse(b.complete(), "not whole yet");
        h.assertFalse(b.gaps(factory(h)).isEmpty(), "the hologram shows the missing walls");
        build(h, s);
        h.assertTrue(b.complete(), "formed by itself: " + b.fault());
        h.assertTrue(b.gaps(factory(h)).isEmpty(), "no gaps once formed");
        h.assertTrue(b.ports().size() == 2, "input and output blocks from the blueprint: " + b.ports().size());
        h.assertTrue(b.shape.cell(b.size(), 2, 3, 2) == Shape.Cell.OPEN, "open launch bay");
        h.succeed();
    }

    @GameTest(template = "huge", timeoutTicks = 3000)
    public static void rocketSiloBuildsAndLaunchesARocketWithASatellite(GameTestHelper h) {
        RocketSilo s = silo(h);
        build(h, s);
        power(h, s);
        fill(h, s, 100);
        s.insert(id(h, ours("satellite")), 1);
        h.onEachTick(() -> {
            if (s.ready()) s.launch();
        });
        h.succeedWhen(() -> {
            h.assertTrue(s.launched() == 1, "not launched yet: parts " + s.parts() + ", status " + s.status);
            h.assertTrue(s.count(RocketSilo.OUTPUT) == RocketSilo.SCIENCE, "space science: " + s.count(RocketSilo.OUTPUT));
            h.assertTrue(factory(h).rocketsLaunched() >= 1, "factory counter");
        });
    }

    @GameTest(template = "huge", timeoutTicks = 3000)
    public static void autoLaunchWaitsForASatelliteAndALaunchWithoutOneGivesNoScience(GameTestHelper h) {
        RocketSilo s = silo(h);
        build(h, s);
        power(h, s);
        fill(h, s, 100);
        s.setAutoLaunch(true);
        h.runAfterDelay(2300, () -> {
            h.assertTrue(s.ready(), "ready and waiting: " + s.parts() + " " + s.status);
            h.assertTrue(s.launch(), "manual launch without a satellite");
        });
        h.succeedWhen(() -> {
            h.assertTrue(s.launched() == 1, "not launched");
            h.assertTrue(s.count(RocketSilo.OUTPUT) == 0, "no space science without a satellite");
        });
    }

    @GameTest(template = "large")
    public static void researchUnlocksTheRocketSiloAndSpaceScienceIsAPack(GameTestHelper h) {
        var r = ferroworks.mod.research.ResearchData.get(h.getLevel().getServer()).research;
        h.assertTrue(r.tech("ferroworks:rocket_silo") != null, "rocket silo technology");
        h.assertTrue(!r.unlocked("ferroworks:rocket_silo") || r.isDone("ferroworks:rocket_silo"), "the silo waits for its research");
        var space = r.tech("ferroworks:mining_productivity_space");
        int pack = factory(h).catalog.items.id("ferroworks:space_science_pack");
        int slot = -1;
        int[] packs = factory(h).catalog.packs;
        for (int i = 0; i < packs.length; i++) if (packs[i] == pack) slot = i;
        h.assertTrue(slot == packs.length - 1 && packs.length == 6, "space science is the sixth pack");
        h.assertTrue(space != null && space.endless() && space.packs()[slot] > 0, "endless research needs space science");
        h.assertTrue(r.tech("ferroworks:worker_robot_speed_space").endless() && r.tech("ferroworks:laser_weapons_damage_space").endless(), "three endless space technologies");
        h.assertTrue(factory(h).catalog.fuel(id(h, ours("rocket_fuel"))) == 100_000_000, "rocket fuel is still a fuel");
        h.succeed();
    }

    @GameTest(template = "huge")
    public static void savingAndLoadingKeepsTheRocketSilo(GameTestHelper h) {
        RocketSilo s = silo(h);
        build(h, s);
        fill(h, s, 7);
        s.insert(id(h, ours("satellite")), 1);
        s.setAutoLaunch(true);
        try {
            java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("ferroworks-rocket");
            ferroworks.core.save.RegionStore store = new ferroworks.core.save.RegionStore(dir);
            store.save(factory(h));
            ferroworks.core.Factory g = new ferroworks.core.Factory(factory(h).catalog);
            h.assertTrue(new ferroworks.core.save.RegionStore(dir).load(g).problems().isEmpty(), "loaded without problems");
            RocketSilo again = (RocketSilo) g.at(s.pos);
            h.assertTrue(again != null && again.count(RocketSilo.LIGHT_STRUCTURE) == 7 && again.count(RocketSilo.PAYLOAD) == 1 && again.autoLaunch(), "silo loaded");
            h.assertTrue(ferroworks.core.save.RegionStore.VERSION == 14, "save format 14");
        } catch (java.io.IOException e) {
            h.fail("save failed " + e);
        }
        h.succeed();
    }

    @GameTest(template = "huge")
    public static void rocketSiloWindowHasRoomForItsSlotsAndButtons(GameTestHelper h) {
        RocketSilo s = silo(h);
        Player p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        NodeMenu menu = new NodeMenu(1, p.getInventory(), factory(h), s);
        h.assertTrue(menu.width == NodeMenu.SILO_WIDTH && menu.top == NodeMenu.SILO_TOP, "silo window size " + menu.width + " x " + menu.top);
        // Each slot has its own label above it, and neighbouring slots are far enough apart for "Payload".
        for (int i = 0; i < 5; i++) {
            var slot = menu.slots.get(i);
            h.assertTrue(slot.x == NodeMenu.siloSlotX(i) && slot.y == NodeMenu.SILO_SLOT_Y, "slot " + i + " at " + slot.x + "," + slot.y);
            if (i > 0) h.assertTrue(slot.x - menu.slots.get(i - 1).x >= 44, "slots " + (i - 1) + " and " + i + " are too close");
        }
        // The player's inventory is centred and below the build guide.
        int left = menu.slots.get(5).x;
        h.assertTrue(left == (menu.width - 9 * 18) / 2 + 1, "inventory centred: " + left);
        h.assertTrue(menu.slots.get(5).y == menu.top && menu.top - 12 > 140, "inventory below the guide");
        h.assertTrue(menu.top + 82 <= 240, "fits on the smallest screen: " + (menu.top + 82));
        // Before it is built the silo is incomplete, and the window knows it.
        h.assertTrue(menu.fault() != Body.Fault.NONE, "incomplete silo is reported as not formed: " + menu.fault());
        build(h, s);
        h.assertTrue(body(s).complete(), "formed");
        s.setAutoLaunch(true);
        int flags = menu.data.get(NodeMenu.LIMIT);
        h.assertTrue((flags & 1) != 0, "auto-launch flag");
        h.assertTrue((flags & 16) != 0 && (flags & 32) != 0, "input and output blocks are reported: " + flags);
        h.assertTrue(menu.clickMenuButton(p, NodeMenu.AUTO_LAUNCH_BUTTON), "auto-launch button is handled");
        h.assertTrue(!s.autoLaunch(), "auto-launch button switches it off");
        h.assertTrue(!menu.clickMenuButton(p, NodeMenu.LAUNCH_BUTTON) || !s.launching(), "launch does nothing before the rocket is built");
        h.succeed();
    }
}
