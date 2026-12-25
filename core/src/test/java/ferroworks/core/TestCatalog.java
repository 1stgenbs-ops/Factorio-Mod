package ferroworks.core;

import ferroworks.core.node.Inserter;
import ferroworks.core.robot.LogisticChest;

import java.util.List;

/** A small set of content for tests. */
final class TestCatalog {
    private TestCatalog() {}

    static Catalog create() {
        Catalog c = new Catalog();
        c.add(Proto.belt("belt", 24));
        c.add(Proto.belt("fast_belt", 48));
        c.add(Proto.belt("express_belt", 72));
        c.add(Proto.underground("underground", 24, 4));
        c.add(Proto.splitter("splitter", 24));
        c.add(Proto.inserter("inserter", (int) (0.042 * Inserter.CYCLE), 1, 13_200, 400, false));
        c.add(Proto.inserter("burner_inserter", (int) (0.039 * Inserter.CYCLE), 1, 94_200, 0, true));
        c.add(Proto.chest("chest", 32));
        c.add(Proto.chest("steel_chest", 48));
        c.add(Proto.underground("fast_underground", 48, 6));
        c.add(Proto.furnace("stone_furnace", 1000, 90_000, true, 2000));
        c.add(Proto.furnace("steel_furnace", 2000, 90_000, true, 4000));
        c.add(Proto.furnace("electric_furnace", 2000, 180_000, false, 1000));
        c.add(Proto.crafter("assembler", 500, 75_000, false, "crafting", 4000));
        c.add(Proto.control("hall", "crafting"));
        c.add(Proto.frame("frame"));
        c.add(Proto.port("input", false));
        c.add(Proto.port("output", true));
        c.add(Proto.drill("burner_drill", 250, 1, 150_000, true, 12000));
        c.add(Proto.drill("electric_drill", 500, 2, 90_000, false, 10000));
        c.add(Proto.lab("lab", 1000, 60_000));
        c.packs = new int[]{c.items.id("red"), c.items.id("green")};
        c.add(Proto.pole("pole", 30, 5));
        c.add(Proto.combinator("constant", ""));
        c.add(Proto.railway("rail", Proto.Kind.RAIL));
        c.add(Proto.railway("train_stop", Proto.Kind.TRAIN_STOP));
        c.add(Proto.railway("rail_signal", Proto.Kind.RAIL_SIGNAL));
        c.add(Proto.rolling("locomotive", Proto.Kind.LOCOMOTIVE, 3));
        c.add(Proto.rolling("cargo_wagon", Proto.Kind.CARGO_WAGON, 40));
        c.add(Proto.rolling("fluid_wagon", Proto.Kind.FLUID_WAGON, 25));
        c.add(Proto.combinator("arithmetic", ferroworks.core.node.Combinator.ARITHMETIC));
        c.add(Proto.combinator("decider", ferroworks.core.node.Combinator.DECIDER));
        c.add(Proto.battery("accumulator", 300_000, 5_000));
        c.add(Proto.turret("turret", 2, 18));
        c.add(Proto.turret("laser_turret", 12, 24).category(ferroworks.core.node.Turret.LASER).power(800_000, 24_000).health(1000));
        c.add(Proto.turret("flamethrower_turret", 6, 12).category(ferroworks.core.node.Turret.FLAME).health(1400));
        c.add(Proto.wall("wall"));
        c.ammo(c.items.id("magazine"), 5);
        c.add(Proto.fluid("pipe", Proto.Kind.PIPE, 0, false, 0));
        c.add(Proto.fluid("pump", Proto.Kind.PUMP, 0, false, 0));
        c.add(Proto.fluid("boiler", Proto.Kind.BOILER, 1_800_000, true, 30000));
        c.add(Proto.fluid("engine", Proto.Kind.ENGINE, 900_000, false, 0));
        c.add(new Recipe("iron_plate", "smelting", 3200, s(c, "iron_ore", 1), s(c, "iron_plate", 1)));
        c.add(new Recipe("gear", "crafting", 500, s(c, "iron_plate", 2), s(c, "gear", 1)));
        c.add(Proto.crafter("kiln", 1000, 90_000, true, "alloying", 2000));
        c.add(new Recipe("bronze", "alloying", 6400,
                new Stack[]{new Stack(c.items.id("copper_plate"), 3), new Stack(c.items.id("tin_plate"), 1)}, s(c, "bronze", 4)));
        c.add(new Recipe("steel_plate", "smelting", 16000, s(c, "iron_plate", 5), s(c, "steel_plate", 1)));
        c.fuel(c.items.id("coal"), 4_000_000);
        c.oil = c.items.id("oil_seep");
        c.add(Proto.coupler("coupler", 10_000_000));
        c.add(Proto.tank("tank", 25_000));
        c.add(Proto.tunnel("tunnel", 10));
        c.add(Proto.pumpjack("pumpjack", 1000, 90_000, 10_000));
        c.add(Proto.crafter("refinery", 1000, 420_000, false, "oil", 6000)
                .ports(List.of(Dir.SOUTH, Dir.DOWN), List.of(Dir.EAST, Dir.NORTH, Dir.WEST)));
        c.add(Proto.crafter("chemical_plant", 1000, 210_000, false, "chemistry", 4000)
                .ports(List.of(Dir.SOUTH, Dir.DOWN), List.of(Dir.UP)));
        c.add(new Recipe("basic_oil", "oil", 5000, new Stack[0], new Stack[0], f(c, "crude_oil", 100), f(c, "gas", 45)));
        c.add(new Recipe("advanced_oil", "oil", 5000, new Stack[0], new Stack[0],
                f(c, "water", 50, "crude_oil", 100), f(c, "gas", 55, "light_oil", 45, "heavy_oil", 25)));
        c.add(new Recipe("plastic", "chemistry", 1000, s(c, "coal", 1), s(c, "plastic", 2), f(c, "gas", 20), new Stack[0]));
        c.add(new Recipe("cracking", "chemistry", 2000, new Stack[0], new Stack[0], f(c, "light_oil", 30, "water", 30), f(c, "gas", 20)));
        c.add(Proto.casing("casing", false));
        c.add(Proto.casing("steel_casing", false));
        c.add(Proto.casing("firebrick_casing", false));
        c.add(Proto.casing("glass", true));
        for (Shape.Cell cell : Shape.Cell.values()) if (cell.inner()) c.add(Proto.inner(cell.name().toLowerCase(), cell));
        c.add(Proto.furnace("furnace_control", 1000, 90_000, true, 2000).shape(Shape.JOINED));
        c.add(Proto.crafter("kiln_control", 1000, 90_000, true, "alloying", 2000).shape(Shape.JOINED));
        c.add(Proto.furnace("oven_control", 2000, 144_000, false, 1000).slots(2).shape(Shape.OVEN));
        c.add(Proto.crafter("mixer_control", 1000, 168_000, false, "chemistry", 4000).slots(3).shape(Shape.MIXER));
        c.add(Proto.lab("lab_control", 1000, 48_000).slots(2).shape(Shape.STUDY));
        c.add(Proto.drill("drill_control", 500, 2, 72_000, false, 10_000).slots(3).shape(Shape.MINE));
        c.add(Proto.pumpjack("pumpjack_control", 1000, 72_000, 10_000).slots(2).shape(Shape.WELL));
        c.add(Proto.pumpjack("giant_control", 1000, 72_000, 10_000).slots(2).shape(Shape.GIANT));
        c.add(Proto.outlet("outlet"));
        c.add(Proto.fluid("boiler_control", Proto.Kind.BOILER, 1_800_000, true, 30_000).shape(Shape.BOILER));
        c.add(Proto.fluid("exchanger_control", Proto.Kind.EXCHANGER, 10_000_000, false, 0).shape(Shape.EXCHANGER));
        c.add(Proto.fluid("engine_control", Proto.Kind.ENGINE, 900_000, false, 0).shape(Shape.ENGINE));
        c.add(Proto.furnace("blast_furnace", 2000, 144_000, false, 1000).slots(2).shape(Shape.FURNACE));
        c.add(Proto.crafter("tower", 1000, 336_000, false, "oil", 6000).slots(3).shape(Shape.TOWER));
        c.add(Proto.turbine("turbine", 1_800_000));
        c.add(Proto.vat("vat", 25_000));
        c.add(Proto.shield("shield"));
        c.add(Proto.reactor("reactor", 10_000_000));
        c.add(Proto.cooler("cooler", 60));
        c.add(Proto.fluid("heat_pipe", Proto.Kind.HEAT_PIPE, 0, false, 0));
        c.add(Proto.fluid("exchanger", Proto.Kind.EXCHANGER, 10_000_000, false, 0));
        c.uranium = c.items.id("uranium_ore");
        c.fuelCell = c.items.id("cell");
        c.usedCell = c.items.id("used_cell");
        c.add(new Recipe("uranium", "crafting", 500, s(c, "uranium_ore", 1), new Stack[]{new Stack(c.items.id("light"), 1), new Stack(c.items.id("heavy"), 1)},
                new Stack[0], new Stack[0], false, new int[]{100, 900}));
        c.add(Proto.crafter("assembler_2", 750, 150_000, false, "crafting", 3000).slots(2).ports(List.of(Dir.SOUTH), List.of()));
        c.add(new Recipe("electric_engine", "crafting", 10000, s(c, "engine", 1), s(c, "electric_engine", 1), f(c, "lubricant", 15), new Stack[0]));
        c.add(Proto.solar("solar", 60_000));
        c.add(Proto.battery("accumulator", 300_000, 5_000));
        c.add(Proto.battery("bank", 300_000, 5_000).shape(Shape.BANK));
        c.add(Proto.mover("mover", 1200, 30_000));
        c.add(Proto.crafter("vessel", 1000, 168_000, false, "chemistry", 4000).slots(3).shape(Shape.VESSEL));
        c.add(Proto.crafter("line", 750, 120_000, false, "crafting", 3000).slots(2).shape(Shape.LINE));
        c.add(Proto.inserter("bulk_inserter", (int) (0.115 * Inserter.CYCLE), 1, 46_700, 1000, false).hand(8));
        c.cards.put(c.items.id("speed_card"), new Card(20, 50, 0, 0));
        c.cards.put(c.items.id("efficiency_card"), new Card(0, -30, 0, 0));
        c.cards.put(c.items.id("productivity_card"), new Card(-5, 40, 5, 4));
        c.cards.put(c.items.id("speed_card_3"), new Card(50, 70, 0, 0));
        c.add(Proto.beacon("beacon", 1500, 3, 480_000).slots(2));
        c.add(Proto.crafter("assembler_3", 1250, 375_000, false, "crafting", 2000).slots(4).ports(List.of(Dir.SOUTH), List.of()));
        for (LogisticChest.Role r : LogisticChest.Role.values()) c.add(Proto.chest(r.category() + "_chest", 48, r));
        c.add(Proto.roboport("roboport", 25, 55, 2_100_000));
        c.logisticRobot = c.items.id("logistic_robot");
        c.constructionRobot = c.items.id("construction_robot");
        c.repairKit = c.items.id("repair_kit");
        c.stackSize(c.logisticRobot, 50);
        c.stackSize(c.constructionRobot, 50);
        c.stackSize(c.repairKit, 1);
        c.add(new Recipe("circuit", "crafting", 500, s(c, "iron_plate", 1), s(c, "circuit", 1), new Stack[0], new Stack[0], true));
        return c;
    }

    static Stack[] s(Catalog c, String item, int n) {
        return new Stack[]{new Stack(c.items.id(item), n)};
    }

    /** Fluids and their amounts in turn. */
    static Stack[] f(Catalog c, Object... parts) {
        Stack[] s = new Stack[parts.length / 2];
        for (int i = 0; i < s.length; i++) s[i] = new Stack(c.fluids.id((String) parts[i * 2]), (Integer) parts[i * 2 + 1]);
        return s;
    }
}
