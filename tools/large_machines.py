"""The part of assets.py that belongs to the larger machines in the sizes of two and three blocks: joined furnaces, cubes with one core and the
large steam engine, and the wrench that joins the blocks of all larger machines.

The data on top is merged into the tables of assets.py. The functions get that module as `a`, because it cannot be imported from here.
"""
import math

from PIL import Image, ImageDraw

# Whatever is made of small machines: control block, title, core, title.
_CUBES = {
    "large_electric_furnace": ("Large Electric Furnace", "heating_core", "Heating Core"),
    "large_electric_drill": ("Large Electric Drill", "drill_head", "Drill Head"),
    "large_lab": ("Large Lab", "research_lens", "Research Lens"),
    "large_pumpjack": ("Large Pumpjack", "pump_plunger", "Pump Plunger"),
    "large_chemical_plant": ("Large Chemical Plant", None, None),
    "large_centrifuge": ("Large Centrifuge", "centrifuge_rotor", "Centrifuge Rotor"),
    "large_boiler": ("Large Boiler", "firebox", "Firebox"),
    "large_steam_engine": ("Large Steam Engine", "crankshaft", "Crankshaft"),
    "large_heat_exchanger": ("Large Heat Exchanger", "tube_bundle", "Tube Bundle"),
}
CORES = [core for _, core, _ in _CUBES.values() if core]
MACHINES = {"furnace_bank": "Furnace Bank Control", "kiln_bank": "Kiln Bank Control"}
for _name, (_title, _core, _core_title) in _CUBES.items():
    MACHINES[_name] = f"{_title} Control"
    if _core:
        MACHINES[_core] = _core_title
ITEMS = {"joining_wrench": "Multiblock Inspector"}
# The same columns as in assets.py.
TECHNOLOGIES = {
    "large_steam_power": ("Large Steam Power", ["big_machines"], 1, 1, 150, 30, ["large_steam_engine", "crankshaft", "large_boiler", "firebox", "firebrick_casing"], 0),
    "large_drills": ("Large Drills", ["big_machines", "electric_mining"], 1, 1, 150, 30, ["large_electric_drill", "drill_head"], 0),
    "large_labs": ("Large Labs", ["big_machines"], 1, 1, 150, 30, ["large_lab", "research_lens"], 0),
    "large_pumpjacks": ("Large Pumpjacks", ["big_machines", "oil_gathering"], 1, 1, 150, 30, ["large_pumpjack", "pump_plunger"], 0),
    "large_chemical_plants": ("Large Chemical Plants", ["big_machines", "oil_processing"], 1, 1, 150, 30, ["large_chemical_plant", "stirrer"], 0),
    "large_electric_furnaces": ("Large Electric Furnaces", ["big_machines", "electric_smelting"], 1, 1, 150, 30,
                                ["large_electric_furnace", "heating_core", "firebrick_casing"], 0, 1),
    "large_centrifuges": ("Large Centrifuges", ["big_machines", "uranium_processing"], 1, 1, 250, 30, ["large_centrifuge", "centrifuge_rotor"], 0, 1),
    "large_heat_exchangers": ("Large Heat Exchangers", ["big_machines", "nuclear_power"], 1, 1, 500, 30, ["large_heat_exchanger", "tube_bundle"], 0, 1),
}
# Recipes of assemblers: output, count, seconds, ingredients
MADE = [
    ("large_electric_furnace", 1, 10, {"blueprint": 1, "advanced_circuit": 5, "steel_plate": 10, "stone_brick": 10}),
    ("heating_core", 1, 8, {"electric_furnace": 2, "steel_plate": 10, "advanced_circuit": 5, "copper_cable": 20}),
    ("large_electric_drill", 1, 10, {"blueprint": 1, "circuit": 5, "steel_plate": 10, "iron_gear": 10}),
    ("drill_head", 1, 8, {"electric_drill": 2, "engine_unit": 2, "steel_plate": 10, "iron_gear": 10}),
    ("large_lab", 1, 10, {"blueprint": 1, "circuit": 10, "steel_plate": 10, "copper_cable": 20}),
    ("research_lens", 1, 8, {"lab": 2, "circuit": 10, "steel_plate": 5, "minecraft:glass": 8}),
    ("large_pumpjack", 1, 10, {"blueprint": 1, "circuit": 5, "steel_plate": 10, "pipe": 10, "iron_gear": 10}),
    ("pump_plunger", 1, 8, {"pumpjack": 2, "engine_unit": 2, "steel_plate": 10, "pipe": 10}),
    ("large_chemical_plant", 1, 10, {"blueprint": 1, "circuit": 5, "steel_plate": 10, "pipe": 20}),
    ("large_centrifuge", 1, 10, {"blueprint": 1, "advanced_circuit": 10, "steel_plate": 20, "concrete": 20}),
    ("centrifuge_rotor", 1, 8, {"centrifuge": 2, "engine_unit": 10, "steel_plate": 20, "advanced_circuit": 10}),
    ("large_boiler", 1, 10, {"blueprint": 1, "circuit": 5, "steel_plate": 10, "stone_brick": 10}),
    ("firebox", 1, 8, {"boiler": 2, "steel_plate": 10, "stone_brick": 20, "pipe": 10}),
    ("large_steam_engine", 1, 10, {"blueprint": 1, "circuit": 5, "steel_plate": 10, "iron_gear": 20}),
    ("crankshaft", 1, 8, {"steam_engine": 2, "steel_plate": 10, "iron_gear": 10}),
    ("large_heat_exchanger", 1, 10, {"blueprint": 1, "advanced_circuit": 5, "steel_plate": 20, "copper_plate": 20}),
    ("tube_bundle", 1, 8, {"heat_exchanger": 2, "steel_plate": 10, "copper_plate": 50, "pipe": 20}),
]
# The seconds that an assembler takes for what players can make by hand.
SECONDS = {"joining_wrench": 0.5, "input_block": 1, "output_block": 1, "furnace_bank": 2, "kiln_bank": 2}
GUIDE = {
    "joined": ("Stronger Together", "Put five stone furnaces, a furnace bank control, an input and an output block into a cube of 2 × 2 × 2 and it forms by itself",
               "joining_wrench", "inserter"),
}
_HOW = "Place it, click it with an empty blueprint to add the rest. It forms by itself when the last block is in place"


def by_hand(a):
    """What a player needs for machines of two blocks. It is there as early as the first belts."""
    p, g, c = "iron_plate", "iron_gear", "circuit"
    a.table_recipe("joining_wrench", 1, ["P P", " G ", " S "], P=p, G=g, S="iron_stick")
    a.table_recipe("input_block", 1, ["PGP", " C "], P=p, G=g, C="iron_chest")
    a.table_recipe("output_block", 1, [" C ", "PGP"], P=p, G=g, C="iron_chest")
    a.table_recipe("furnace_bank", 1, ["PCP", "GFG", "PCP"], P=p, C=c, G=g, F="stone_furnace")
    a.table_recipe("kiln_bank", 1, ["PCP", "GFG", "PCP"], P=p, C=c, G=g, F="alloy_kiln")


def language(id):
    small = "with a fifth less power, in a cube of 3 × 3 × 3 blocks"
    t = {f"message.{id}.{k}": v for k, v in {
        "help.joining_wrench": "Optional inspector. Right-click a larger machine to show or hide its hologram and hear what is missing. Larger machines form by themselves",
        "help.furnace_bank": "A 2 × 2 × 2 furnace bank, the footprint of a stone or steel furnace. This control block sits at the bottom right of the front. The other seven blocks are firebrick or steel casing, glass or ports, and ports may go on any of them. Steel casing makes it work like steel furnaces. It forms by itself",
        "help.kiln_bank": "A 2 × 2 × 2 kiln bank. This control block sits at the bottom right of the front. The other seven blocks are casing, glass or ports, and ports may go on any of them. It forms by itself",
        "help.large_electric_furnace": f"Smelts like 4 electric furnaces {small}. {_HOW}",
        "help.large_electric_drill": f"Mines like 4 electric drills {small}. It mines ore up to 15 blocks below its middle, the farthest first, and output blocks put the ore on belts by themselves. "
                                     f"Acid for uranium goes in through an input block. {_HOW}",
        "help.large_lab": f"Researches like 4 labs {small}. Science packs go in through input blocks. {_HOW}",
        "help.large_pumpjack": f"Pumps like 4 pumpjacks {small}. Its middle has to be above an oil seep. {_HOW}",
        "help.large_chemical_plant": f"Does the work of 4 chemical plants {small}, with a block for each fluid. {_HOW}",
        "help.large_centrifuge": f"Does the work of 4 centrifuges {small}. {_HOW}",
        "help.large_boiler": f"Makes as much steam as 4 boilers, in a cube of 3 × 3 × 3 blocks. Fuel and water go in through input blocks. {_HOW}",
        "help.large_steam_engine": f"Makes as much power as 8 steam engines. It is 3 blocks wide and high and 5 long, with a crankshaft inside. {_HOW}",
        "help.large_heat_exchanger": f"Makes as much superheated steam as 4 heat exchangers, in a cube of 3 × 3 × 3 blocks. Heat pipes and water pipes each end at an input block of their own. {_HOW}",
        "help.heating_core": "Goes in the middle of a large electric furnace",
        "help.drill_head": "Goes in the middle of a large electric drill",
        "help.research_lens": "Goes in the middle of a large lab",
        "help.pump_plunger": "Goes in the middle of a large pumpjack",
        "help.centrifuge_rotor": "Goes in the middle of a large centrifuge",
        "help.firebox": "Goes in the middle of a large boiler",
        "help.crankshaft": "Three of them in a line from the front to the back fill a large steam engine",
        "help.tube_bundle": "Goes in the middle of a large heat exchanger",
        "power.passes": "Turns up to %s of heat into steam",
        "cell.rotor": "centrifuge rotor", "cell.heater": "heating core", "cell.lens": "research lens", "cell.bit": "drill head", "cell.plunger": "pump plunger",
        "cell.firebox": "firebox", "cell.tubes": "tube bundle", "cell.crank": "crankshaft", "cell.member": "furnace or kiln",
        "cell.member.furnace": "stone or steel furnace", "cell.member.alloying": "alloy kiln",
    }.items()}
    return t | {f"message.{id}.big.{k}": v for k, v in {
        "apart": "Everything is in place. Right-click it with a joining wrench",
        "join.none": "No control block of a larger machine is near", "join.done": "Joined. %s", "join.already": "Formed. %s",
        "joined.missing": "Missing: %s at %s", "joined.missing_more": "%1$s machines are missing, the first at %3$s: %2$s",
        "joined.wrong": "Wrong block at %s. This belongs there: %s",
        "joined.no_input": "Needs an input block, for example at %s", "joined.no_output": "Needs an output block, for example at %s",
        "joined.no_input_room": "Needs an input block in the place of one %s", "joined.no_output_room": "Needs an output block in the place of one %s",
        "joined.ports": "One input block and one output block are enough. Put a machine at %s", "joined.mixed": "All five have to be of the same kind. The one at %s is not",
        "hall.machines": "%s assemblers are missing, the first at %s", "hall.frames": "%s alloy frames, input or output blocks are missing, the first at %s",
        "hall.both": "%s frames and %s assemblers are missing, the first at %s",
        "worth.hall": "As good as %s assemblers", "worth.joined": "As good as %s %s", "worth.centrifuge": "As good as %s centrifuges", "worth.oven": "As good as %s electric furnaces",
        "worth.mixer": "As good as %s chemical plants", "worth.study": "As good as %s labs", "worth.mine": "As good as %s electric drills", "worth.well": "As good as %s pumpjacks",
        "worth.boiler": "As good as %s boilers", "worth.exchanger": "As good as %s heat exchangers", "worth.engine": "As good as %s steam engines"}.items()}


# ---- Pictures ----

def wrench(a):
    """An open jaw at the upper right end of a handle with a grip."""
    img = Image.new("RGBA", (16, 16))
    steel, grip = (150, 160, 174), (58, 124, 190)
    rows = ["..........##....",
            ".........##...#.",
            ".........##..###",
            ".........######.",
            "........######..",
            ".......###......",
            "......###.......",
            ".....###........",
            "....###.........",
            "...ggg..........",
            "..ggg...........",
            ".ggg............",
            "ggg.............",
            "gg.............."]
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c == ".":
                continue
            # Lit along the upper left edge.
            up, down = x == 0 or row[x - 1] == ".", x + 1 >= len(row) or row[x + 1] == "."
            img.putpixel((x, y + 1), a.shade(grip if c == "g" else steel, 1.3 if up else 0.62 if down else 1) + (255,))
    return img


def bank_walls(a):
    """Bricks in a frame of iron, for the control blocks of joined furnaces and kilns."""
    for name, color, seed in (("furnace_bank_wall", (136, 130, 122), 500), ("kiln_bank_wall", (150, 78, 56), 501)):
        img = a.bricks(color, seed)
        d = ImageDraw.Draw(img)
        iron = (128, 136, 148)
        d.rectangle((0, 0, 15, 15), None, iron)
        d.rectangle((1, 1, 14, 14), None, a.shade(iron, 0.62))
        d.line([(0, 0), (15, 0)], a.shade(iron, 1.25))
        d.line([(0, 0), (0, 15)], a.shade(iron, 1.15))
        d.line([(0, 15), (15, 15)], a.shade(iron, 0.6))
        d.line([(15, 1), (15, 15)], a.shade(iron, 0.7))
        a.save(img, f"block/{name}")


def controls(a):
    shade, grey, light = a.shade, (150, 158, 170), (206, 214, 224)
    hot, warm, dim = (244, 128, 36), (255, 220, 110), (112, 74, 50)

    def grid(on, off):
        """Four of the eight blocks, seen from the front."""
        def draw(img, d, lit):
            for x in (4, 8):
                for y in (4, 8):
                    d.rectangle((x, y, x + 3, y + 3), shade(grey, 0.62), shade(grey, 0.42))
                    d.rectangle((x + 1, y + 1, x + 2, y + 2), on if lit else off)
                    if lit:
                        d.point((x + 1, y + 2), warm)
        return draw

    def coil(img, d, lit):
        for y in (5, 8, 11):
            d.line([(4, y), (11, y)], hot if lit else dim)
            if lit:
                d.line([(6, y), (9, y)], warm)
        d.line([(4, 6), (4, 7)], grey)
        d.line([(11, 9), (11, 10)], grey)

    def bit(img, d, lit):
        c = light if lit else shade(grey, 0.8)
        d.rectangle((7, 4, 8, 4), shade(c, 0.7))
        d.rectangle((4, 5, 11, 5), c)
        # Slanted cuts across a cone.
        for y in range(6, 12):
            half = (12 - y + 1) // 2 + (1 if y < 7 else 0)
            for x in range(8 - half, 8 + half):
                d.point((x, y), ((226, 164, 52) if lit else shade(c, 0.5)) if (x + y) % 3 == 0 else c)

    def atom(img, d, lit):
        c = (110, 220, 255) if lit else (66, 104, 122)
        d.ellipse((4, 6, 11, 9), None, c)
        d.ellipse((6, 4, 9, 11), None, shade(c, 0.8))
        d.rectangle((7, 7, 8, 8), (240, 252, 255) if lit else (130, 160, 172))

    def jack(img, d, lit):
        c = (232, 158, 44) if lit else (140, 104, 52)
        d.line([(7, 10), (8, 6)], grey)
        d.line([(9, 10), (8, 6)], grey)
        d.line([(4, 7), (11, 5)] if lit else [(4, 5), (11, 7)], c)
        d.line([(4, 7 if lit else 5), (4, 11)], shade(grey, 0.8))
        d.line([(4, 11), (11, 11)], shade(grey, 0.6))
        d.rectangle((10, 5, 11, 7), c)

    def molecule(img, d, lit):
        a_, b = ((206, 120, 240), (120, 226, 140)) if lit else ((106, 74, 122), (72, 112, 80))
        d.line([(5, 9), (8, 6)], grey)
        d.line([(8, 6), (10, 9)], grey)
        d.rectangle((4, 9, 6, 11), a_)
        d.rectangle((7, 4, 9, 6), b)
        d.rectangle((9, 9, 11, 11), a_)
        for x, y in ((4, 9), (7, 4), (9, 9)):
            d.point((x, y), light)

    def rotor(img, d, lit):
        d.ellipse((4, 4, 11, 11), None, grey)
        for i in range(3):
            t = 2 * math.pi * i / 3 + (0.7 if lit else 0.1)
            x, y = round(7.5 + 2.2 * math.cos(t)), round(7.5 + 2.2 * math.sin(t))
            d.rectangle((x, y, x + 1, y + 1) if x < 8 else (x - 1, y - 1, x, y), (134, 240, 88) if lit else (70, 108, 58))

    def kettle(img, d, lit):
        d.rectangle((5, 6, 10, 8), (84, 160, 226), (150, 158, 170))
        for x, y in ((5, 11), (7, 10), (8, 11), (10, 10)):
            d.line([(x, y), (x, 11)], (hot if x % 2 else warm) if lit else dim)
        for x in (6, 9):
            d.line([(x, 4), (x, 5)], light if lit else shade(grey, 0.5))

    def wheel(img, d, lit):
        c = light if lit else shade(grey, 0.8)
        d.ellipse((4, 4, 10, 10), None, c)
        t = 0.8 if lit else -0.6
        x, y = round(7 + 2 * math.cos(t)), round(7 + 2 * math.sin(t))
        d.point((7, 7), c)
        d.line([(x, y), (11, 11)], (232, 158, 44) if lit else (140, 104, 52))
        d.point((x, y), warm if lit else grey)

    def waves(img, d, lit):
        for y, c in ((5, hot if lit else dim), (8, (246, 251, 255) if lit else (120, 126, 134)), (11, (84, 160, 226) if lit else (52, 84, 112))):
            for x in range(4, 12):
                d.point((x, y - (1 if x % 4 in (1, 2) else 0)), c)

    bronze = a.METAL["bronze"]
    a.control("furnace_bank", "furnace_bank_wall", (128, 136, 148), grid(hot, dim))
    a.control("kiln_bank", "kiln_bank_wall", (128, 136, 148), grid((226, 164, 62), (112, 88, 50)))
    for name, wall, draw in (("large_electric_furnace", "firebrick_casing", coil), ("large_electric_drill", "steel_casing", bit), ("large_lab", "steel_casing", atom),
                             ("large_pumpjack", "steel_casing", jack), ("large_chemical_plant", "steel_casing", molecule), ("large_centrifuge", "steel_casing", rotor),
                             ("large_boiler", "firebrick_casing", kettle), ("large_steam_engine", "steel_casing", wheel), ("large_heat_exchanger", "steel_casing", waves)):
        a.control(name, wall, bronze, draw)


def cores(a):
    """The middles of the cubes. Those that move are drawn by the game once the machine is complete, see BigRenderer.java."""
    box, shade, noise = a.box, a.shade, a.noise
    dark = (74, 80, 90)
    a.save(a.panel(dark, 510), "block/core_plate")
    plates = [box((0, 0, 0), (16, 2, 16), "plate"), box((0, 14, 0), (16, 16, 16), "plate")]

    # Four bars with windings around a pot.
    pot = noise(16, (96, 66, 54), 0.08, 511)
    d = ImageDraw.Draw(pot)
    for y in (3, 12):
        d.line([(0, y), (15, y)], (58, 40, 36))
    a.save(pot, "block/heating_core_pot")
    bars = [box((x, 2, z), (x + 4, 14, z + 4), "bar") for x in (1, 11) for z in (1, 11)]
    a.model("block/heating_core", {"plate": "core_plate", "bar": "heating_coil", "pot": "heating_core_pot"}, [*plates, *bars, box((5, 3, 5), (11, 13, 11), "pot")])

    # Slanted cutting edges. The picture goes around the bit, so the edges meet at its ends.
    img = noise(16, (126, 132, 142), 0.05, 512)
    for y in range(16):
        for x in range(16):
            v = (x + y) % 8
            img.putpixel((x, y), shade(img.getpixel((x, y)), 1.4 if v < 2 else 0.45 if v in (6, 7) else 0.95) + (255,))
    a.save(img, "block/drill_head")
    a.model("block/drill_head", {"bit": "drill_head", "rod": "turbine_shaft"}, [
        box((6, 13, 6), (10, 16, 10), "rod"), box((2, 9.5, 2), (14, 13, 14), "rod"), box((3, 6.5, 3), (13, 9.5, 13), "bit"),
        box((4.5, 3.5, 4.5), (11.5, 6.5, 11.5), "bit"), box((6, 1, 6), (10, 3.5, 10), "bit"), box((7, 0, 7), (9, 1, 9), "bit")])

    # A ring that stands across another one, with a light in the middle.
    brass = (206, 172, 92)
    a.save(noise(16, brass, 0.05, 513), "block/research_lens")
    ring = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            if 5.6 < r < 7.6:
                ring.putpixel((x, y), shade(brass, 1.2 if x + y < 15 else 0.75) + (255,))
    a.save(ring, "block/research_lens_ring")
    a.save(noise(16, (150, 226, 246), 0.06, 514), "block/research_lens_light")
    a.model("block/research_lens", {"brass": "research_lens", "ring": "research_lens_ring", "light": "research_lens_light"}, [
        box((6, 0, 6), (10, 1.3, 10), "brass"), box((0, 0, 7.5), (16, 16, 8.5), "ring", ("north", "south")), box((7.5, 0, 0), (8.5, 16, 16), "ring", ("east", "west")),
        box((6, 6, 6), (10, 10, 10), "light")])

    # A cylinder with a rod in it.
    c = (168, 118, 58)
    img = noise(16, c, 0.05, 515)
    d = ImageDraw.Draw(img)
    for x in (0, 4, 8, 12):
        d.line([(x, 0), (x, 15)], shade(c, 1.2))
        d.line([(x + 3, 0), (x + 3, 15)], shade(c, 0.7))
    a.save(img, "block/pump_plunger")
    a.model("block/pump_plunger", {"pump": "pump_plunger", "rod": "turbine_shaft"}, [
        box((2.5, 0, 2.5), (13.5, 7, 13.5), "pump"), box((4.5, 8.5, 4.5), (11.5, 10, 11.5), "pump"), box((7, 7, 7), (9, 16, 9), "rod")])

    # Tubes that lean away from an axis.
    c = (150, 162, 158)
    img = noise(16, c, 0.05, 516)
    d = ImageDraw.Draw(img)
    for x in (0, 4, 8, 12):
        d.line([(x, 0), (x, 15)], shade(c, 1.2))
        d.line([(x + 3, 0), (x + 3, 15)], shade(c, 0.6))
    a.save(img, "block/centrifuge_rotor")
    a.save(noise(16, (134, 226, 96), 0.06, 517), "block/centrifuge_rotor_cap")
    tubes = [part for x, z in ((1, 6.8), (12.6, 6.8), (6.8, 1), (6.8, 12.6))
             for part in (box((x, 4, z), (x + 2.4, 12, z + 2.4), "tube"), box((x + 0.4, 12, z + 0.4), (x + 2, 13, z + 2), "cap"))]
    a.model("block/centrifuge_rotor", {"tube": "centrifuge_rotor", "cap": "centrifuge_rotor_cap"}, [
        box((3.5, 0, 3.5), (12.5, 2, 12.5), "tube"), box((6.5, 2, 6.5), (9.5, 15, 9.5), "tube"), box((2, 8, 7.3), (14, 9, 8.7), "tube"), box((7.3, 8, 2), (8.7, 9, 14), "tube"), *tubes])

    # Bars around a bed of ash, on which the game draws the fire.
    a.save(noise(16, (54, 48, 46), 0.14, 518), "block/firebox_ash")
    a.save(noise(16, (62, 60, 64), 0.08, 519), "block/firebox_bar")
    grate = []
    for i in (0, 5, 10, 14.5):
        grate += [box((i, 2, 0), (i + 1.5, 14, 1.5), "bar"), box((i, 2, 14.5), (i + 1.5, 14, 16), "bar")]
        if 0 < i < 14:
            grate += [box((0, 2, i), (1.5, 14, i + 1.5), "bar"), box((14.5, 2, i), (16, 14, i + 1.5), "bar")]
    a.model("block/firebox", {"plate": "core_plate", "bar": "firebox_bar", "ash": "firebox_ash"}, [*plates, *grate, box((3, 2, 3), (13, 4, 13), "ash")])

    # Nine tubes between two plates.
    c = (184, 110, 74)
    a.model("block/tube_bundle", {"plate": "core_plate", "tube": "tube_bundle"}, [*plates, *(box((x, 2, z), (x + 4, 14, z + 4), "tube") for x in (1, 6, 11) for z in (1, 6, 11))])
    img = noise(16, c, 0.05, 520)
    d = ImageDraw.Draw(img)
    for x in (1, 6, 11):
        d.line([(x, 0), (x, 15)], shade(c, 1.25))
        d.line([(x + 3, 0), (x + 3, 15)], shade(c, 0.65))
    for y in (2, 13):
        d.line([(0, y), (15, y)], shade(c, 0.5))
    a.save(img, "block/tube_bundle")

    # A shaft with one crank on it.
    c = (156, 94, 58)
    a.save(noise(16, c, 0.05, 521), "block/crankshaft")
    a.model("block/crankshaft", {"web": "crankshaft", "rod": "turbine_shaft"}, [
        box((6.5, 4, 0), (9.5, 7, 4), "rod"), box((6.5, 4, 12), (9.5, 7, 16), "rod"), box((5.5, 1.5, 4), (10.5, 11, 6), "web"), box((5.5, 1.5, 10), (10.5, 11, 12), "web"),
        box((7, 7.5, 6), (9, 9.5, 10), "rod"), box((7.3, 9, 7.3), (8.7, 13, 8.7), "rod"), box((5, 12, 5), (11, 15, 11), "web")])

    for name in CORES:
        a.variants(name, {"": name})
        a.item_model(name, name)


def write_all(a):
    a.save(wrench(a), "item/joining_wrench")
    a.write(a.ASSETS / "models/item/joining_wrench.json", {"parent": "minecraft:item/handheld", "textures": {"layer0": f"{a.ID}:item/joining_wrench"}})
    bank_walls(a)
    controls(a)
    cores(a)
