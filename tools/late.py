"""The part of assets.py that belongs to the late game: purple and yellow science, better upgrade cards, the beacon and the third assembler.

The data on top is merged into the tables of assets.py. The functions get that module as `a`, because it cannot be imported from here.
"""
from PIL import Image, ImageDraw

import small_machines

KINDS = ("speed", "efficiency", "productivity")
_TITLES = {"speed": "Speed", "efficiency": "Efficiency", "productivity": "Productivity"}
# The same columns as in assets.py. The last two are purple and yellow packs.
TECHNOLOGIES = {
    "train_rails": ("Train Rails", ["logistics_2", "engines"], 1, 1, 75, 30, ["train_rail"], 0),
    "railway": ("Railway", ["train_rails", "steel_processing", "logistics_2"], 1, 1, 100, 30,
                 ["rail", "train_stop", "locomotive", "cargo_wagon", "fluid_wagon"], 0, 1),
    "automated_rail_transportation": ("Automated Rail Transportation", ["railway", "circuit_network"], 1, 1, 150, 30, ["rail_signal"], 0, 1),
    "light_structures": ("Light Structures", ["steel_furnaces", "blue_science"], 1, 1, 300, 45, ["light_structure"], 0, 1),
    "rocket_fuel": ("Rocket Fuel", ["advanced_oil"], 1, 1, 300, 45, ["rocket_fuel"], 0, 1),
    "purple_science": ("Purple Science", ["productivity_cards", "electric_smelting", "train_rails"], 1, 1, 100, 30, ["purple_science"], 0, 1),
    "yellow_science": ("Yellow Science", ["robotics", "processing_units", "light_structures"], 1, 1, 100, 30, ["yellow_science"], 0, 1),
    **{f"{k}_cards_2": (f"{_TITLES[k]} Cards 2", [f"{k}_cards", "processing_units"], 1, 1, 75, 30, [f"{k}_card_2"], 0, 1) for k in KINDS},
    **{f"{k}_cards_3": (f"{_TITLES[k]} Cards 3", [f"{k}_cards_2", "purple_science"], 1, 1, 300, 60, [f"{k}_card_3"], 0, 1, [], 1) for k in KINDS},
    "beacons": ("Beacons", ["processing_units", "purple_science"], 1, 1, 75, 30, ["beacon"], 0, 1, [], 1),
    "automation_3": ("Automation 3", ["automation_2", "speed_cards", "electric_engines", "purple_science"], 1, 1, 150, 60, ["assembler_3"], 0, 1, [], 1),
    "lab_speed_3": ("Lab Speed 3", ["lab_speed_2"], 1, 1, 250, 30, [], 40, 1),
    "lab_speed_4": ("Lab Speed 4", ["lab_speed_3"], 1, 1, 500, 30, [], 50, 1),
    "lab_speed_5": ("Lab Speed 5", ["lab_speed_4", "purple_science"], 1, 1, 500, 30, [], 50, 1, [], 1),
    "lab_speed_6": ("Lab Speed 6", ["lab_speed_5", "yellow_science"], 1, 1, 500, 30, [], 60, 1, [], 1, 1),
    "mining_productivity_1": ("Mining Productivity 1", ["advanced_circuits"], 1, 1, 250, 60, [], 0),
    "mining_productivity_2": ("Mining Productivity 2", ["mining_productivity_1", "blue_science"], 1, 1, 500, 60, [], 0, 1),
    "richer_mines": ("Richer Mines", ["mining_productivity_2", "purple_science", "yellow_science"], 1, 1, 1000, 60, [], 0, 1, [], 1, 1),
}
# How much more comes out of the ground, in percent. The last one never ends.
MINING = {"mining_productivity_1": 10, "mining_productivity_2": 10, "richer_mines": 10}
ICONS = {k: "electric_drill" for k in MINING}
MACHINES = {"assembler_3": "Assembler Mk 3", "beacon": "Beacon"}
ITEMS = {
    "purple_science": "Purple Science Pack", "yellow_science": "Yellow Science Pack", "light_structure": "Light Structure", "train_rail": "Train Rail", "rocket_fuel": "Rocket Fuel",
    **{f"{k}_card_{i}": f"{_TITLES[k]} Card {i}" for k in KINDS for i in (2, 3)},
}
# What productivity cards help with.
PARTS = {"light_structure", "rocket_fuel", "purple_science", "yellow_science"}
# Recipes of assemblers: output, count, seconds, ingredients
MADE = [
    ("train_rail", 2, 0.5, {"minecraft:cobblestone": 1, "steel_plate": 1, "iron_stick": 1}),
    ("light_structure", 1, 15, {"steel_plate": 2, "copper_plate": 20, "plastic": 5}),
    ("purple_science", 3, 21, {"train_rail": 30, "electric_furnace": 1, "productivity_card": 1}),
    ("yellow_science", 3, 21, {"light_structure": 3, "processing_unit": 2, "flying_robot_frame": 1}),
    *((f"{k}_card_2", 1, 30, {f"{k}_card": 4, "advanced_circuit": 5, "processing_unit": 5}) for k in KINDS),
    *((f"{k}_card_3", 1, 60, {f"{k}_card_2": 4, "advanced_circuit": 5, "processing_unit": 5}) for k in KINDS),
    ("beacon", 1, 15, {"circuit": 20, "advanced_circuit": 20, "steel_plate": 10, "copper_cable": 10}),
    ("assembler_3", 1, 0.5, {"assembler_2": 2, "speed_card": 4}),
]


# The same columns as in assets.py.
GUIDE = {
    "purple_science": ("Heavy Industry", "Research Purple Science and make the pack out of rails, an electric furnace and a productivity card", "purple_science", "blue_science",
                       "have", "purple_science"),
    "beacon": ("Signal Boost", "Research Beacons, place one among your machines and put speed cards in it", "beacon", "purple_science", "place", "beacon"),
    "assembler_3": ("Top Gear", "Research Automation 3 and place an Assembler Mk 3. It is two and a half times as fast as the first one", "assembler_3", "purple_science", "place", "assembler_3"),
    "yellow_science": ("Golden Age", "Research Yellow Science and make the pack out of light structures, processing units and flying robot frames", "yellow_science", "blue_science",
                       "have", "yellow_science"),
}


def language(id):
    t = {f"message.{id}.{k}": v for k, v in {
        "help.assembler_3": "Takes one fluid at the back, for recipes that need it. Has room for four upgrade cards",
        "help.beacon": "Shares its cards with all machines up to 3 blocks away, at one and a half times their strength. Several beacons add up, but each one adds less",
        "help.train_rail": "Goes into rails and purple science packs",
        "beacon.shares": "Serves %s machines", "beacon.shares.one": "Serves one machine", "beacon.felt": "Beacons in reach",
        "beacon.no_extra": "Beacons cannot share productivity cards", "fact.beacon": "Shares its cards up to %s blocks away",
        "research.mining": "Drills and pumpjacks get %s%% more", "upgrades.gives": "Each machine gets"}.items()}
    return t | {f"message.{id}.card.short.{k}_card_{i}": f"{_TITLES[k]} {i}" for k in KINDS for i in (2, 3)}


def light_structure(a):
    """A frame of thin struts with nothing between them, and a second one behind it."""
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)

    def frame(x, y, light, body, dark, hub):
        for i in range(1, 11):
            for at in ((x + i, y + i), (x + 11 - i, y + i)):
                d.point(at, body)
                d.point((at[0], at[1] + 1), dark)
        d.rectangle((x, y, x + 11, y + 11), None, body)
        d.line([(x, y), (x + 11, y)], light)
        d.line([(x, y), (x, y + 11)], light)
        d.line([(x + 1, y + 11), (x + 11, y + 11)], dark)
        for cx, cy in ((x, y), (x + 10, y), (x, y + 10), (x + 10, y + 10), (x + 5, y + 5)):
            d.rectangle((cx, cy, cx + 1, cy + 1), hub)
            d.point((cx, cy), a.shade(hub, 1.3))
            d.point((cx + 1, cy + 1), a.shade(hub, 0.6))

    frame(4, 4, (62, 70, 82), (50, 57, 68), (34, 38, 46), (96, 56, 36))
    frame(0, 0, (232, 238, 244), (168, 178, 190), (92, 102, 116), (214, 124, 74))
    return img


def rail(a):
    """Two rails on sleepers, seen from above and one side."""
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    wood, steel = (96, 70, 48), (150, 158, 170)
    for i in range(4):
        x, y = 1 + i * 3, 11 - i * 3
        d.line([(x, y - 1), (x + 5, y + 3)], a.shade(wood, 1.15))
        d.line([(x, y), (x + 5, y + 4)], wood)
        d.line([(x, y + 1), (x + 5, y + 5)], a.shade(wood, 0.55))
    for x, y in ((0, 12), (4, 15)):
        d.line([(x, y - 1), (x + 11, y - 12)], a.shade(steel, 1.35))
        d.line([(x + 1, y - 1), (x + 12, y - 12)], steel)
        d.line([(x + 1, y), (x + 12, y - 11)], a.shade(steel, 0.45))
    return img


def rocket_fuel(a):
    """A steel bottle with a glowing band and a valve on top."""
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    across = (0.55, 0.85, 1.3, 1.1, 0.95, 0.8, 0.62, 0.42)
    for y in range(4, 15):
        for i, light in enumerate(across):
            if y in (4, 14) and i in (0, 7):
                continue
            k = (232, 118, 34) if 7 <= y <= 10 else (84, 88, 96)
            if y in (6, 11):
                k = (40, 42, 47)
            d.point((4 + i, y), a.shade(k, light * (0.8 if y == 14 else 1)))
    d.line([(6, 8), (6, 9)], (255, 214, 120))
    d.rectangle((6, 2, 9, 3), (58, 61, 68), (30, 32, 37))
    d.line([(5, 1), (10, 1)], (168, 48, 38))
    d.point((6, 1), (214, 84, 66))
    return img


def items(a):
    a.save(rocket_fuel(a), "item/rocket_fuel")
    a.save(light_structure(a), "item/light_structure")
    a.save(rail(a), "item/train_rail")


def beacon(a):
    """A mast between four struts. Its rings light up one after the other while it shares cards."""
    shade = a.shade
    dark, frame, glow = (52, 57, 66), (112, 120, 132), (96, 206, 255)
    side = a.panel(dark, 410)
    d = ImageDraw.Draw(side)
    for x in (3, 8):
        d.rectangle((x, 11, x + 4, 13), (28, 32, 38), shade(frame, 0.7))
        d.line([(x + 1, 12), (x + 3, 12)], (188, 150, 62))
    for x in range(0, 16):
        side.putpixel((x, 15), shade(dark, 0.6) + (255,))
    top = a.panel(shade(dark, 0.9), 411)
    ImageDraw.Draw(top).ellipse((3, 3, 12, 12), (32, 35, 42), shade(frame, 0.75))

    def core(step=None):
        """Bands of light that climb the mast."""
        img = Image.new("RGBA", (16, 16))
        for y in range(16):
            near = 0 if step is None else max(0.0, 1 - abs((y + step * 16 / small_machines.FRAMES) % 8 - 4) / 3)
            base = (44, 70, 86) if step is None else tuple(round(b + (g - b) * near) for b, g in zip((34, 86, 118), glow))
            for x in range(16):
                f = 1.18 if x % 4 == 1 else 0.86 if x % 4 == 3 else 1
                img.putpixel((x, y), shade(base, f) + (255,))
        return img

    ring = a.noise(16, (150, 158, 170), 0.05, 412)
    ImageDraw.Draw(ring).line([(0, 8), (15, 8)], shade(frame, 0.6))
    lamp = a.noise(16, (70, 84, 92), 0.05, 413), a.noise(16, (190, 240, 255), 0.03, 413)
    elements = [
        a.box((0, 0, 0), (16, 4, 16), {"up": "top", "*": "side"}),
        a.box((6, 4, 6), (10, 15, 10), "core", ("north", "south", "east", "west")),
        *(a.box((x, 4, z), (x + 1.5, 14, z + 1.5), "strut") for x in (2, 12.5) for z in (2, 12.5)),
        *(a.box((4.8, y, 4.8), (11.2, y + 1, 11.2), "strut") for y in (5.5, 9.0, 12.5)),
        a.box((1.5, 13.2, 1.5), (14.5, 14.2, 3.8), "strut"), a.box((1.5, 13.2, 12.2), (14.5, 14.2, 14.5), "strut"),
        a.box((1.5, 13.2, 3.8), (3.8, 14.2, 12.2), "strut"), a.box((12.2, 13.2, 3.8), (14.5, 14.2, 12.2), "strut"),
        a.box((5.4, 14.6, 5.4), (10.6, 16, 10.6), "lamp"),
    ]
    small_machines.machine(a, "beacon", {"side": side, "top": top, "strut": ring, "core": (core(), [core(i) for i in range(small_machines.FRAMES)]), "lamp": lamp}, elements)


def write_all(a):
    for step in (items, beacon):
        step(a)
