"""The part of assets.py that belongs to armour: the suits, how they look on a player, and the equipment for their grids.

The data on top is merged into the tables of assets.py. The functions get that module as `a`, because it cannot be imported from here.
"""
import json
import math

from PIL import Image, ImageDraw

from enemies import LIGHT, Noise, Shape, mix

SUITS = {"light_armor": "Light Armour", "heavy_armor": "Heavy Armour", "modular_armor": "Modular Armour", "power_armor": "Power Armour", "power_armor_mk2": "Power Armour MK2"}
# Title, and how many cells wide and high. The sizes are the same as in Gear.java.
GEAR = {
    "portable_solar_panel": ("Portable Solar Panel", 1, 1), "portable_fission_reactor": ("Portable Fission Reactor", 4, 4),
    "personal_battery": ("Personal Battery", 1, 2), "personal_battery_mk2": ("Personal Battery MK2", 1, 2),
    "energy_shield": ("Energy Shield", 2, 2), "energy_shield_mk2": ("Energy Shield MK2", 2, 2), "exoskeleton": ("Exoskeleton", 2, 4),
    "night_vision": ("Night Vision", 2, 2), "belt_immunity": ("Belt Immunity", 1, 1), "personal_laser_defense": ("Personal Laser Defence", 2, 2),
    "discharge_defense": ("Discharge Defence", 2, 2), "personal_roboport": ("Personal Roboport", 2, 2), "personal_roboport_mk2": ("Personal Roboport MK2", 2, 2),
}
ITEMS = SUITS | {k: v[0] for k, v in GEAR.items()}
# The same columns as in assets.py.
TECHNOLOGIES = {
    "heavy_armor": ("Heavy Armour", ["military", "steel_processing"], 1, 0, 30, 30, ["heavy_armor"], 0),
    "modular_armor": ("Modular Armour", ["heavy_armor", "advanced_circuits"], 1, 1, 100, 30, ["modular_armor"], 0),
    "power_armor": ("Power Armour", ["modular_armor", "electric_engines", "processing_units"], 1, 1, 200, 30, ["power_armor"], 0, 1),
    "power_armor_mk2": ("Power Armour MK2", ["power_armor", "military_4", "speed_cards_2", "efficiency_cards_2", "yellow_science"], 1, 1, 400, 30, ["power_armor_mk2"], 0, 1, [], 0, 1),
    "portable_solar_panel": ("Portable Solar Panel", ["modular_armor", "solar_energy"], 1, 1, 100, 15, ["portable_solar_panel"], 0),
    "personal_battery": ("Personal Battery", ["portable_solar_panel", "batteries"], 1, 1, 50, 15, ["personal_battery"], 0),
    "personal_battery_mk2": ("Personal Battery MK2", ["personal_battery", "power_armor", "yellow_science"], 1, 1, 100, 30, ["personal_battery_mk2"], 0, 1, [], 0, 1),
    "belt_immunity": ("Belt Immunity", ["portable_solar_panel"], 1, 1, 50, 15, ["belt_immunity"], 0),
    "night_vision": ("Night Vision", ["portable_solar_panel"], 1, 1, 50, 15, ["night_vision"], 0),
    "energy_shield": ("Energy Shield", ["portable_solar_panel", "military_2"], 1, 1, 150, 15, ["energy_shield"], 0),
    "energy_shield_mk2": ("Energy Shield MK2", ["energy_shield", "military_3", "light_structures", "power_armor"], 1, 1, 200, 30, ["energy_shield_mk2"], 0, 1),
    "exoskeleton": ("Exoskeleton", ["portable_solar_panel", "processing_units", "electric_engines"], 1, 1, 50, 30, ["exoskeleton"], 0, 1),
    "personal_laser_defense": ("Personal Laser Defence", ["laser_turrets", "military_3", "power_armor", "yellow_science"], 1, 1, 100, 30, ["personal_laser_defense"], 0, 1, [], 0, 1),
    "discharge_defense": ("Discharge Defence", ["laser_turrets", "military_3", "power_armor"], 1, 1, 100, 30, ["discharge_defense"], 0, 1),
    "personal_roboport": ("Personal Roboport", ["construction_robots", "portable_solar_panel"], 1, 1, 50, 30, ["personal_roboport"], 0, 1),
    "personal_roboport_mk2": ("Personal Roboport MK2", ["personal_roboport", "yellow_science"], 1, 1, 100, 30, ["personal_roboport_mk2"], 0, 1, [], 0, 1),
    "portable_fission_reactor": ("Portable Fission Reactor", ["nuclear_power", "power_armor", "yellow_science"], 1, 1, 200, 30, ["portable_fission_reactor"], 0, 1, [], 0, 1),
}
# Recipes of assemblers: output, count, seconds, ingredients
MADE = [
    ("light_armor", 1, 3, {"iron_plate": 40}), ("heavy_armor", 1, 8, {"copper_plate": 100, "steel_plate": 50}),
    ("modular_armor", 1, 15, {"steel_plate": 50, "advanced_circuit": 30}),
    ("power_armor", 1, 20, {"steel_plate": 40, "processing_unit": 40, "electric_engine_unit": 20}),
    ("power_armor_mk2", 1, 25, {"processing_unit": 60, "electric_engine_unit": 40, "light_structure": 30, "speed_card_2": 25, "efficiency_card_2": 25}),
    ("portable_solar_panel", 1, 10, {"solar_panel": 1, "advanced_circuit": 2, "steel_plate": 5}),
    ("portable_fission_reactor", 1, 10, {"processing_unit": 200, "light_structure": 50, "fuel_cell": 4}),
    ("personal_battery", 1, 10, {"battery": 5, "steel_plate": 10}),
    ("personal_battery_mk2", 1, 10, {"personal_battery": 10, "light_structure": 5, "processing_unit": 15}),
    ("energy_shield", 1, 10, {"advanced_circuit": 5, "steel_plate": 10}),
    ("energy_shield_mk2", 1, 10, {"energy_shield": 10, "light_structure": 5, "processing_unit": 5}),
    ("exoskeleton", 1, 10, {"processing_unit": 10, "electric_engine_unit": 30, "steel_plate": 20}),
    ("night_vision", 1, 10, {"advanced_circuit": 5, "steel_plate": 10}), ("belt_immunity", 1, 10, {"advanced_circuit": 5, "steel_plate": 10}),
    ("personal_laser_defense", 1, 10, {"processing_unit": 20, "light_structure": 5, "laser_turret": 5}),
    ("discharge_defense", 1, 10, {"processing_unit": 5, "steel_plate": 20, "laser_turret": 10}),
    ("personal_roboport", 1, 10, {"advanced_circuit": 10, "iron_gear": 40, "steel_plate": 20, "battery": 45}),
    ("personal_roboport_mk2", 1, 20, {"personal_roboport": 5, "processing_unit": 100, "light_structure": 20}),
]
GUIDE = {
    "heavy_armor": ("Dressed for Work", "Research Heavy Armour and make one. It covers the whole body and never wears out", "heavy_armor", "gun_turret", "have", "heavy_armor"),
    "modular_armor": ("Some Assembly Required", "Make a modular armour, press K and put equipment into its grid", "modular_armor", "advanced_circuit", "have", "modular_armor"),
    "power_armor": ("Walking Factory", "Make a power armour. Its grid has room for shields, legs, robots and what powers them", "power_armor", "modular_armor", "have", "power_armor"),
}


def language(ID):
    t = {f"message.{ID}.armor.{k}": v for k, v in {
        "whole": "One piece for the whole body. Never wears out", "resists": "Also keeps off %s%% of fire, %s%% of explosions, %s%% of acid",
        "grid": "Room for equipment: %s × %s", "energy": "Energy: %s of %s", "shield": "Shield: %s of %s",
        "open": "Sneak and right-click, or wear it and press its key, for the equipment", "no_grid": "Wear or hold an armour with room for equipment",
        "size": "Takes %s × %s cells", "makes": "Makes %s", "uses": "Uses %s", "stores": "Stores %s",
        "stored": "Energy", "shields": "Shield", "making": "Makes", "using": "Uses", "speed": "Speed", "robots": "Robots",
        "empty": "Put equipment into the grid. Start with something that makes energy.", "wear": "Works when you wear it.",
        "switch.on": "Right-click to switch on", "switch.off": "Right-click to switch off",
        "discharge.none": "No discharge defence in your armour", "discharge.empty": "Not enough energy: %s of %s", "discharge.nobody": "No enemy in sight within %s blocks",
        "help.portable_solar_panel": "Makes energy in sunlight, less in rain and none at night or under a roof",
        "help.portable_fission_reactor": "Makes energy all the time. The fuel inside lasts forever",
        "help.personal_battery": "Holds energy for the night and for whatever needs much at once", "help.personal_battery_mk2": "Holds five times as much as a personal battery",
        "help.energy_shield": "Takes 5 points of damage that get through the armour, then charges again", "help.energy_shield_mk2": "Takes 15 points of damage that get through the armour, then charges again",
        "help.exoskeleton": "30% faster on foot, and up a whole block without a jump. Several work together",
        "help.night_vision": "Makes the dark bright", "help.belt_immunity": "Transport belts do not carry you away",
        "help.personal_laser_defense": "Shoots at enemies and nests within 15 blocks on its own",
        "help.discharge_defense": "Press its key to strike all enemies within 8 blocks. Throws them back and slows them",
        "help.personal_roboport": "Up to 10 construction robots from your inventory build, take away and repair within 15 blocks",
        "help.personal_roboport_mk2": "Up to 25 construction robots from your inventory build, take away and repair within 20 blocks",
    }.items()}
    t |= {f"key.{ID}.armor": "Equipment of Your Armour", f"key.{ID}.discharge": "Use Discharge Defence"}
    for k, v in {"laser": "was cut down by a laser", "discharge": "was struck by electricity"}.items():
        t |= {f"death.attack.{ID}.{k}": f"%1$s {v} from %2$s", f"death.attack.{ID}.{k}.item": f"%1$s {v} from %2$s"}
    return t


# ---- On the body ----

def metal(color, stripe=None):
    """A plate with worn bright edges, a dark seam, scratches and rivets."""
    def style(face, x, y, w, h, shell, tint, n, k):
        c = stripe if stripe and face not in ("top", "bottom") and h >= 6 and h * 0.62 <= y < h * 0.62 + 2 else color
        f = LIGHT[face] * (0.86 + 0.26 * n.deep(x / 3 + k * 5, y / 3 + 7))
        if face not in ("top", "bottom"):
            f *= 1.1 - 0.28 * y / max(1, h - 1)
        if x == 0 or y == 0:
            f *= 1.32 if n.at(x / 2 + k, y / 2 + 4) > 0.3 else 1.1
        elif x == w - 1 or y == h - 1:
            f *= 0.62
        elif w >= 10 and h >= 8 and x in (2, w - 3) and y in (2, h - 3):
            f *= 0.5
        elif w >= 10 and h >= 8 and x in (2, w - 3) and y in (1, h - 4):
            f *= 1.25
        if n.at(x * 0.45 + y * 1.4 + k * 9, y * 0.35 + 11) > 0.9:
            f *= 1.25
        if n.at(x * 1.4 + k * 3, y * 1.4 + 31) > 0.9:
            f *= 0.72
        return c, f
    return style


def cloth(color):
    """What is under the plates: woven, with folds at the joints."""
    def style(face, x, y, w, h, shell, tint, n, k):
        weave = 1.08 if (x + y) % 2 else 0.92
        fold = 0.8 if y % 5 == 4 and n.at(x / 3 + k, y) > 0.35 else 1
        return color, LIGHT[face] * weave * fold * (0.8 + 0.35 * n.deep(x / 4 + k, y / 4))
    return style


def slats(color):
    """A vent or the ribs of a joint."""
    def style(face, x, y, w, h, shell, tint, n, k):
        return color, LIGHT[face] * (1.15 if y % 3 == 0 else 0.75 if y % 3 == 1 else 0.4)
    return style


def light(color):
    """Glass or a lamp that shines from inside, brightest in the middle."""
    def style(face, x, y, w, h, shell, tint, n, k):
        u, v = abs((x + 0.5) / w * 2 - 1), abs((y + 0.5) / h * 2 - 1)
        glint = 0.45 if face == "north" and 0 <= (x - w * 0.2) + y < 2 else 0
        return mix(mix(color, (255, 255, 255), 0.35 * (1 - max(u, v)) + glint), (20, 16, 14), 0.4 * max(u, v) ** 3), 1.0
    return style


class Suit(Shape):
    """Limbs of a player with boxes on them. Boxes of arms and legs are given for the left one, which is +x."""

    def __init__(self):
        super().__init__()
        self.limbs = {k: [] for k in ("head", "hat", "body", "right_arm", "left_arm", "right_leg", "left_leg")}
        self.lights = {k: [] for k in self.limbs}

    def on(self, limb, *boxes, lit=False):
        to = self.lights if lit else self.limbs
        if limb in ("arm", "leg"):
            to[f"left_{limb}"] += boxes
            to[f"right_{limb}"] += [((-p[0] - size[0], p[1], p[2]), size, style) for p, size, style in boxes]
        else:
            to[limb] += boxes

    def done(self):
        pivots = {"right_arm": (-5, 2, 0), "left_arm": (5, 2, 0), "right_leg": (-1.9, 12, 0), "left_leg": (1.9, 12, 0)}
        for limb, boxes in self.limbs.items():
            self.part(limb, None, pivots.get(limb, (0, 0, 0)), (0, 0, 0), *boxes)
            for i in range(0, len(self.lights[limb]), 8):
                self.part(f"glow{i // 8}", limb, (0, 0, 0), (0, 0, 0), *self.lights[limb][i:i + 8])
        return self


def under(s, color):
    c = cloth(color)
    s.on("body", ((-4.5, -0.2, -2.5), (9, 12.5, 5), c))
    s.on("arm", ((-1.5, -2.4, -2.5), (5, 11.5, 5), c))
    s.on("leg", ((-2.4, 0.1, -2.4), (4.8, 11, 4.8), c))


def light_armor():
    s, iron, dark, strap = Suit(), metal((150, 152, 150)), metal((104, 108, 110)), cloth((92, 62, 38))
    under(s, (92, 78, 60))
    s.on("head", ((-4.75, -8.8, -4.75), (9.5, 4, 9.5), iron), ((-5, -5.3, -5.5), (10, 1, 1.5), dark), ((-0.5, -9.4, -4.9), (1, 1, 9.5), dark),
         ((-4.9, -4.9, -1.5), (1, 4, 3), strap), ((3.9, -4.9, -1.5), (1, 4, 3), strap), ((-4.6, -4.9, 3.4), (9.2, 2.5, 1.5), iron))
    s.on("body", ((-3.75, 0.4, -3.4), (7.5, 5.5, 1.5), iron), ((-3.25, 5.8, -3.1), (6.5, 2.5, 1), dark), ((-3.75, 0.4, 1.9), (7.5, 6.5, 1.5), iron),
         ((-4.75, 9.2, -2.75), (9.5, 1.5, 5.5), strap), ((-1, 9, -3.2), (2, 2, 1), dark), ((2.2, 8.9, -3.4), (2, 2.5, 1.5), strap))
    s.on("arm", ((-1.2, -3, -2.9), (5.2, 3, 5.8), iron), ((1.6, 3.4, -2.8), (2.3, 4.5, 5.6), dark), ((-1.6, 7.6, -2.6), (5.2, 2.6, 5.2), strap))
    s.on("leg", ((-1.9, 1.6, -3.1), (4.2, 3.4, 1), dark), ((-1.6, 5.6, -3.2), (3.4, 4, 1.2), iron), ((-2.6, 9.2, -2.9), (5.2, 2.9, 5.5), strap))
    return s.done()


def heavy_armor():
    s, steel, copper, dark = Suit(), metal((112, 120, 130)), metal((176, 100, 62)), metal((66, 70, 78))
    under(s, (52, 50, 52))
    s.on("head", ((-4.75, -8.8, -4.75), (9.5, 9, 9.5), steel), ((-3.8, -5.9, -5.1), (7.6, 1.2, 0.8), cloth((14, 14, 16))), ((-4.25, -4.6, -5.6), (8.5, 4, 2), copper),
         ((-0.75, -9.8, -5), (1.5, 1.5, 9.8), copper), ((-5.2, -6, -1.5), (1, 3, 3), dark), ((4.2, -6, -1.5), (1, 3, 3), dark), *[((x, -3.8, -5.9), (0.7, 2.4, 0.6), dark) for x in (-2.4, -0.35, 1.7)])
    s.on("body", ((-4.8, -0.3, -2.9), (9.6, 7.5, 5.8), steel), ((-4.2, 0.6, -3.9), (8.4, 4.6, 1.5), copper), ((-3.4, 5.4, -3.5), (6.8, 2.2, 1), dark), ((-4.2, 0.5, 2.6), (8.4, 6, 1.4), copper),
         ((-4.9, 9, -2.9), (9.8, 2, 5.8), dark), ((-1.2, 8.8, -3.4), (2.4, 2.4, 1), copper), ((-4.6, -1, -2.6), (2, 1, 5.2), dark), ((2.6, -1, -2.6), (2, 1, 5.2), dark))
    s.on("arm", ((-1.4, -3.6, -3.3), (6, 4.2, 6.6), steel), ((-1, -4.1, -1.2), (5.2, 1, 2.4), copper), ((3.4, 0.4, -2.4), (1, 1.6, 4.8), copper),
         ((-1.7, 3.8, -2.8), (5.6, 4.6, 5.6), steel), ((-1.8, 8, -2.7), (5.6, 2.2, 5.4), dark))
    s.on("leg", ((-2.5, 0.6, -2.9), (5.2, 4, 5.6), steel), ((-1.8, 4.2, -3.6), (3.8, 2.6, 1.6), copper), ((-2.6, 6.6, -2.8), (5.2, 3, 5.4), steel), ((-2.7, 9.4, -3.4), (5.4, 2.7, 6.2), dark))
    return s.done()


def modular_armor():
    s, plate, orange, dark = Suit(), metal((128, 134, 136)), metal((212, 122, 40)), metal((58, 62, 68))
    glow, vent = light((255, 176, 60)), slats((84, 90, 98))
    under(s, (44, 46, 52))
    s.on("head", ((-4.75, -8.8, -4.75), (9.5, 9, 9.5), plate), ((-3.4, -9.4, -4), (6.8, 1, 8), orange), ((-5.4, -5.8, -2), (1.2, 3.4, 4), dark), ((4.2, -5.8, -2), (1.2, 3.4, 4), dark),
         ((-3, -2.9, -5.6), (6, 2.6, 1.4), dark), ((-4.4, -7.3, -5.2), (8.8, 1, 0.8), dark))
    s.on("head", ((-3.9, -6.4, -5.2), (7.8, 3, 1), glow), lit=True)
    s.on("body", ((-4.8, -0.3, -2.9), (9.6, 7, 5.8), plate), ((-4.3, 0.5, -3.7), (3.6, 4.6, 1.2), metal((128, 134, 136), (212, 122, 40))), ((0.7, 0.5, -3.7), (3.6, 4.6, 1.2), metal((128, 134, 136), (212, 122, 40))),
         ((-3, 6, -3.2), (6, 2.8, 1), vent), ((-4.9, 9, -2.9), (9.8, 2, 5.8), dark), ((-3.8, 0, 2.8), (7.6, 8.6, 2.4), dark),
         ((-3.3, 0.6, 4.6), (3, 3, 1.2), orange), ((0.3, 0.6, 4.6), (3, 3, 1.2), plate), ((-3.3, 4.2, 4.6), (3, 3.4, 1.2), plate), ((0.3, 4.2, 4.6), (3, 3.4, 1.2), vent))
    s.on("body", ((-0.5, 1.4, -3.4), (1, 2.6, 1), glow), lit=True)
    s.on("arm", ((-1.4, -3.5, -3.2), (5.8, 4, 6.4), plate), ((-1, -4, -2.4), (4.8, 1, 4.8), orange), ((-1.7, 3.6, -2.8), (5.6, 4.6, 5.6), plate), ((3.4, 4.4, -1.6), (1, 3, 3.2), orange), ((-1.8, 7.9, -2.7), (5.6, 2.3, 5.4), dark))
    s.on("leg", ((-2.5, 0.6, -2.9), (5.2, 3.8, 5.6), plate), ((-1.7, 4, -3.5), (3.6, 2.4, 1.6), orange), ((-2.6, 6.2, -2.8), (5.2, 3.2, 5.4), plate), ((-2.7, 9.2, -3.4), (5.4, 2.9, 6.2), dark))
    return s.done()


def power(plate_c, trim_c, dark_c, glow_c, second):
    s, plate, trim, dark = Suit(), metal(plate_c), metal(trim_c), metal(dark_c)
    glow, vent, banded = light(glow_c), slats(mix(dark_c, (150, 156, 166), 0.3)), metal(plate_c, trim_c)
    under(s, (30, 32, 38))
    s.on("head", ((-4.9, -9, -4.9), (9.8, 9.2, 9.8), plate), ((-3, -9.7, -5.2), (6, 1.2, 9), trim), ((-5.8, -6.4, -2.4), (1.4, 4.2, 4.8), dark), ((4.4, -6.4, -2.4), (1.4, 4.2, 4.8), dark),
         ((-3.4, -3, -6.2), (6.8, 3, 2), dark), ((-2, -2.4, -6.6), (4, 1.6, 1), vent), ((-4.6, -7.7, -5.6), (9.2, 1.2, 1.2), trim))
    s.on("head", ((-4.1, -6.6, -5.5), (8.2, 3.4, 1.2), glow), lit=True)
    s.on("body", ((-5, -0.5, -3.1), (10, 7.4, 6.2), plate), ((-4.8, 0.3, -4.5), (4, 5, 2), banded), ((0.8, 0.3, -4.5), (4, 5, 2), banded), ((-1.2, 0.2, -3.9), (2.4, 6, 1.4), dark),
         ((-3.6, 6.4, -3.6), (7.2, 2.6, 1.2), vent), ((-5, 9, -3.1), (10, 2.4, 6.2), dark), ((-1.6, 8.8, -3.8), (3.2, 2.8, 1.2), trim),
         ((-4.2, -1.2, 2.8), (8.4, 9.6, 3), dark), ((-4.5, 0, 5), (3, 8, 2.6), plate), ((1.5, 0, 5), (3, 8, 2.6), plate), ((-1.2, 0.6, 5.2), (2.4, 6.4, 1.2), vent),
         ((-5.2, -1.4, -2.8), (2.6, 1.4, 5.6), trim), ((2.6, -1.4, -2.8), (2.6, 1.4, 5.6), trim))
    s.on("body", ((-0.9, 1.4, -4.3), (1.8, 1.8, 1), glow), ((-3.6, 6.6, 7), (1.2, 1, 1), glow), ((2.4, 6.6, 7), (1.2, 1, 1), glow), lit=True)
    s.on("arm", ((-1.6, -4.4, -3.8), (7, 5, 7.6), plate), ((-1, -5, -3), (5.6, 1, 6), trim), ((4.8, -3.4, -2.6), (1.2, 3, 5.2), dark), ((-1.4, 0.8, -2.8), (5.2, 2.4, 5.6), vent),
         ((-2, 3.2, -3.2), (6.4, 5, 6.4), plate), ((3.8, 3.8, -2), (1.4, 3.8, 4), trim), ((-1.9, 8, -2.9), (5.8, 2.4, 5.8), dark))
    s.on("leg", ((-2.6, 0.4, -3.2), (5.6, 4, 6.2), plate), ((-2, 3.9, -4.2), (4.4, 3, 2.2), trim), ((2.2, 1.4, -1.4), (1.4, 7, 2.8), dark), ((-2.7, 6.6, -3.1), (5.6, 3.2, 6), plate), ((-2.9, 9.3, -4), (5.8, 2.8, 7.4), dark))
    if second:
        # A crest, lenses on the shoulders, fins on the back and light at the joints.
        s.on("head", ((-0.7, -11, -4), (1.4, 1.8, 8.4), plate), ((-6.3, -9.6, -0.8), (0.8, 5, 1.6), trim))
        s.on("body", ((-6.8, -2.6, 4.4), (2.2, 9, 1.4), plate), ((4.6, -2.6, 4.4), (2.2, 9, 1.4), plate), ((-1, -3, 4), (2, 4, 2), trim))
        s.on("arm", ((0, -7, -2.2), (3.4, 2.4, 4.6), dark), ((5.2, -5.4, -1.8), (1, 5.4, 3.6), trim))
        s.on("arm", ((0.7, -6.6, -3), (2, 1.6, 1), glow), ((4.2, 5, -1), (1.3, 1.4, 2), glow), lit=True)
        s.on("leg", ((-1, 4.6, -4.6), (2.4, 1.4, 0.8), glow), ((3, 7, -0.8), (1, 1.2, 1.6), glow), lit=True)
    return s.done()


SHAPES = {
    "light_armor": light_armor, "heavy_armor": heavy_armor, "modular_armor": modular_armor,
    "power_armor": lambda: power((92, 98, 92), (198, 150, 52), (46, 48, 52), (255, 160, 48), False),
    "power_armor_mk2": lambda: power((56, 58, 68), (176, 52, 40), (30, 31, 37), (92, 226, 255), True),
}


def suits(a):
    for i, (kind, shape) in enumerate(SHAPES.items()):
        s = shape()
        s.write(a, kind)
        a.save(s.paint((0, 0, 0), (0, 0, 0), 700 + i)[0], f"models/armor/{kind}_layer_1")


# ---- In the grid ----

CELL = 32


class Sheet:
    """A picture of equipment, with the tools to put metal together."""

    def __init__(self, a, w, h, color=(92, 98, 106)):
        self.shade, self.w, self.h = a.shade, w * CELL, h * CELL
        self.img = Image.new("RGBA", (self.w, self.h))
        self.d = ImageDraw.Draw(self.img)
        if color:
            self.plate((0, 0, self.w - 1, self.h - 1), color, 4)

    def plate(self, box, color, radius=2, rivets=True):
        x0, y0, x1, y1 = box
        self.d.rounded_rectangle(box, radius, self.shade(color, 0.28))
        self.d.rounded_rectangle((x0 + 1, y0 + 1, x1 - 1, y1 - 1), radius, self.shade(color, 0.62))
        self.d.rounded_rectangle((x0 + 1, y0 + 1, x1 - 2, y1 - 2), radius, self.shade(color, 1.4))
        for y in range(y0 + 2, y1 - 1):
            self.d.line([(x0 + 2, y), (x1 - 2, y)], self.shade(color, 1.1 - 0.25 * (y - y0) / max(1, y1 - y0)))
        if rivets and x1 - x0 > 24 and y1 - y0 > 24:
            for x, y in ((x0 + 5, y0 + 5), (x1 - 6, y0 + 5), (x0 + 5, y1 - 6), (x1 - 6, y1 - 6)):
                self.d.rectangle((x, y, x + 1, y + 1), self.shade(color, 0.45))
                self.d.point((x, y), self.shade(color, 1.6))

    def disc(self, x, y, r, color, rim=None):
        self.d.ellipse((x - r, y - r, x + r, y + r), rim or self.shade(color, 0.35))
        for i in range(int(r) - 1, 0, -1):
            t = 1 - i / r
            self.d.ellipse((x - i - t, y - i - t, x + i - t, y + i - t), self.shade(color, 0.7 + 0.75 * t))

    def lens(self, x, y, r, color):
        self.d.ellipse((x - r - 2, y - r - 2, x + r + 2, y + r + 2), (24, 26, 30))
        for i in range(int(r), 0, -1):
            t = 1 - i / r
            self.d.ellipse((x - i, y - i, x + i, y + i), tuple(round(v) for v in mix(mix(color, (12, 14, 20), 0.55), mix(color, (255, 255, 255), 0.55), t)))
        self.d.arc((x - r + 2, y - r + 2, x + r - 2, y + r - 2), 200, 260, (255, 255, 255), 2)

    def bolt(self, x, y, s, color):
        self.d.polygon([(x + 2 * s, y - 6 * s), (x - 3 * s, y + s), (x - 0.2 * s, y + s), (x - 2 * s, y + 6 * s), (x + 3 * s, y - s), (x + 0.4 * s, y - s)], color)

    def stripes(self, box):
        x0, y0, x1, y1 = box
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.d.point((x, y), (222, 172, 44) if (x + y) // 4 % 2 else (34, 34, 36))


def equipment(a):
    made = {}

    def sheet(name, color=(92, 98, 106)):
        made[name] = Sheet(a, *GEAR[name][1:], color)
        return made[name], made[name].d

    s, d = sheet("portable_solar_panel", (150, 156, 164))
    for i in range(3):
        for j in range(3):
            x, y = 4 + i * 8, 4 + j * 8
            for k in range(7):
                d.line([(x, y + k), (x + 6, y + k)], (30 + k * 3, 62 + k * 5, 128 + k * 7))
            d.line([(x + 1, y + 4), (x + 4, y + 1)], (120, 170, 232))

    s, d = sheet("portable_fission_reactor", (104, 112, 116))
    s.stripes((8, 8, 119, 13)), s.stripes((8, 114, 119, 119))
    for x in (8, 104):
        for y in (30, 54, 78):
            s.plate((x, y, x + 15, y + 17), (66, 72, 80), 2)
            d.line([(x + 3, y + 5), (x + 12, y + 5)], (30, 32, 36)), d.line([(x + 3, y + 9), (x + 12, y + 9)], (30, 32, 36)), d.line([(x + 3, y + 13), (x + 12, y + 13)], (30, 32, 36))
    s.disc(64, 64, 40, (74, 80, 90)), s.disc(64, 64, 33, (44, 48, 56)), s.lens(64, 64, 25, (96, 232, 84))
    for i in range(8):
        q = i * math.pi / 4
        s.disc(64 + 36.5 * math.cos(q), 64 + 36.5 * math.sin(q), 3, (170, 176, 184))
    for i in range(3):
        q = 30 + i * 120
        d.pieslice((46, 46, 82, 82), q, q + 60, (18, 44, 20))
    d.ellipse((59, 59, 69, 69), (150, 246, 130)), d.ellipse((60, 60, 68, 68), (18, 44, 20))

    for name, body, glow in (("personal_battery", (96, 102, 110), (150, 216, 70)), ("personal_battery_mk2", (52, 56, 68), (84, 214, 250))):
        s, d = sheet(name, None)
        s.plate((10, 0, 21, 8), (190, 122, 74), 1)
        s.plate((2, 5, 29, 63), body, 4)
        d.rectangle((7, 14, 24, 54), (18, 20, 24))
        for i in range(5):
            d.rectangle((9, 16 + i * 8, 22, 21 + i * 8), a.shade(glow, 0.55 + 0.12 * i)), d.line([(9, 16 + i * 8), (22, 16 + i * 8)], a.shade(glow, 1.25))
        s.bolt(16, 35, 2.2, (250, 252, 240))
        if name.endswith("mk2"):
            for y in (9, 57):
                d.rectangle((4, y, 27, y + 2), (184, 60, 46))

    for name, body, glow in (("energy_shield", (98, 106, 116), (64, 160, 240)), ("energy_shield_mk2", (56, 58, 72), (170, 110, 255))):
        s, d = sheet(name, body)
        for q in range(4):
            x, y = (4, 4, 46, 46)[q], (4, 46, 4, 46)[q]
            s.plate((x, y, x + 13, y + 13), a.shade(body, 0.7), 2)
            d.rectangle((x + 5, y + 5, x + 8, y + 8), glow)
        s.disc(32, 32, 24, a.shade(body, 0.85)), s.lens(32, 32, 17, glow)
        d.polygon([(32, 21), (41, 25), (40, 35), (32, 43), (24, 35), (23, 25)], outline=(236, 246, 255), width=2)
        if name.endswith("mk2"):
            d.arc((10, 10, 54, 54), 0, 360, (214, 176, 80), 2)

    s, d = sheet("exoskeleton", (74, 80, 88))
    s.plate((8, 5, 55, 24), (206, 150, 48), 3)
    d.rectangle((24, 10, 39, 19), (28, 30, 34)), d.rectangle((26, 12, 37, 17), (255, 176, 70))
    for x in (9, 37):
        s.plate((x + 2, 26, x + 15, 66), (140, 146, 154), 2), s.plate((x + 5, 24, x + 12, 40), (52, 56, 62), 2)
        d.rectangle((x + 7, 40, x + 10, 60), (214, 220, 226)), d.line([(x + 7, 40), (x + 7, 60)], (250, 252, 255))
        s.disc(x + 9, 70, 9, (206, 150, 48)), s.disc(x + 9, 70, 4, (60, 64, 70))
        s.plate((x + 3, 78, x + 14, 108), (120, 126, 134), 2), d.rectangle((x + 7, 82, x + 10, 104), (44, 48, 54))
        s.plate((x - 1, 108, x + 18, 122), (56, 60, 68), 3)

    s, d = sheet("night_vision", (70, 78, 70))
    s.plate((6, 18, 57, 46), (48, 54, 50), 5), s.plate((27, 24, 36, 40), (96, 104, 96), 2)
    for x in (18, 45):
        s.disc(x, 32, 14, (84, 92, 86)), s.lens(x, 32, 9, (92, 236, 96))
    d.rectangle((26, 8, 37, 14), (30, 32, 34)), d.rectangle((28, 10, 31, 12), (236, 76, 52))

    s, d = sheet("belt_immunity", (84, 90, 98))
    d.rectangle((5, 4, 26, 27), (34, 36, 40))
    for y in (6, 13, 20):
        d.polygon([(8, y + 6), (15, y), (16, y), (23, y + 6), (20, y + 6), (15.5, y + 2.5), (11, y + 6)], (232, 184, 54))
    d.line([(5, 27), (26, 4)], (30, 20, 20), 6), d.line([(5, 27), (26, 4)], (216, 60, 46), 4)

    s, d = sheet("personal_laser_defense", (68, 72, 82))
    s.disc(32, 32, 27, (52, 56, 64)), d.arc((9, 9, 55, 55), 0, 360, (206, 152, 50), 2)
    for x0, y0, x1, y1 in ((27, 3, 36, 18), (27, 45, 36, 60), (3, 27, 18, 36), (45, 27, 60, 36)):
        s.plate((x0, y0, x1, y1), (146, 152, 160), 2)
    s.disc(32, 32, 17, (92, 98, 108)), s.lens(32, 32, 11, (250, 52, 36))
    d.line([(32, 23), (32, 41)], (255, 206, 190)), d.line([(23, 32), (41, 32)], (255, 206, 190))

    s, d = sheet("discharge_defense", (76, 82, 94))
    s.disc(32, 32, 27, (52, 56, 66))
    for i in range(12):
        q = i * math.pi / 6
        d.line([(32 + 17 * math.cos(q), 32 + 17 * math.sin(q)), (32 + 24 * math.cos(q), 32 + 24 * math.sin(q))], (206, 126, 74), 4)
    s.lens(32, 32, 14, (74, 140, 255)), s.bolt(32, 32, 2.2, (244, 250, 255))

    for name, body, glow in (("personal_roboport", (112, 118, 126), (244, 166, 52)), ("personal_roboport_mk2", (58, 62, 74), (84, 214, 250))):
        s, d = sheet(name, body)
        s.stripes((8, 8, 55, 12)), s.stripes((8, 51, 55, 55))
        s.disc(32, 32, 18, a.shade(body, 0.75)), d.ellipse((17, 17, 47, 47), (26, 28, 32))
        for i in range(4):
            q = i * math.pi / 2 + math.pi / 4
            x, y = 32 + 11 * math.cos(q), 32 + 11 * math.sin(q)
            d.line([(32, 32), (x, y)], (150, 156, 164), 3), d.ellipse((x - 5, y - 5, x + 5, y + 5), outline=(196, 204, 212), width=2)
        s.disc(32, 32, 6, glow)
        for x in (4, 55):
            d.rectangle((x, 24, x + 4, 40), a.shade(glow, 0.4)), d.rectangle((x + 1, 26, x + 3, 38), glow)

    for name, s in made.items():
        a.save(s.img, f"gui/equipment/{name}")


# ---- Icons ----

# The left half of each picture; the right one is its mirror image. 0 is the outline, 1 to 4 metal, 5 to 7 the other colour, 8 and 9 light.
VEST = ["........", "..00....", ".04300..", "0433330.", "03223330", "02222333", "01222333", ".0112233", "..056667", "..055566", "..012233", "..012222", "..011222", "...01112", "....0000", "........"]
HEAVY = [".....000", "....0344", "....0333", "....0011", ".0000677", "04330566", "03322000", "02221033", "01110367", "0222.056", "0112.022", ".000.056", "....0222", "....0122", "....0110", "....000."]
MODULAR = [".....000", "....0344", "....0333", "....0899", ".0000888", "06670122", "03332000", "02221033", "01110358", "0222.038", "0566.022", ".000.056", "....0322", "....0566", "....0110", "....000."]
POWER = [".....000", "....0677", "...00333", "...01899", "00000888", "06677011", "04333200", "03222036", "02211038", "00110022", "02220111", "05660056", ".000.032", "....0322", "....0566", "....0000"]
MARK = ["..0..000", "..060677", "..000333", ".0001899", "08900888", "06677011", "04333200", "03222036", "02211038", "00110088", "02280111", "05660056", ".000.032", "....0382", "....0566", "....0000"]
_ICONS = {
    "light_armor": (VEST, "24201c 5e6264 8c9092 b4b8b8 dcdedc 4a3220 6e4a2c 8e6440 000000 000000"),
    "heavy_armor": (HEAVY, "1c1e24 4c525c 727a86 98a2ae c6ced8 74402a a8623c d48a5c 000000 000000"),
    "modular_armor": (MODULAR, "1c1e22 50565a 7c8486 a4acac d0d6d4 96521a cc7628 f0a048 e89030 ffd890"),
    "power_armor": (POWER, "181a1a 3e4440 626a64 88928a b4beb4 8a6420 c09236 ecc464 e88428 ffd078"),
    "power_armor_mk2": (MARK, "121318 2a2c36 424552 60647a 8c92aa 6e2018 a8382a d8604a 3cbcec c4f6ff"),
}


def icons(a):
    for name, (rows, colors) in _ICONS.items():
        colors = [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for c in colors.split()]
        img = Image.new("RGBA", (16, 16))
        for y, row in enumerate(rows):
            for x, c in enumerate(row + row[::-1]):
                if c != ".":
                    img.putpixel((x, y), colors[int(c)])
        a.save(img, f"item/{name}")

    def icon(name, *boxes):
        """Boxes of (x0, y0, x1, y1, colour), lit from the upper left, and an outline around everything."""
        img = Image.new("RGBA", (16, 16))
        d = ImageDraw.Draw(img)
        for x0, y0, x1, y1, c, *flat in boxes:
            d.rectangle((x0, y0, x1, y1), c)
            if not flat and x1 > x0 and y1 > y0:
                d.line([(x0, y0), (x1, y0)], a.shade(c, 1.3)), d.line([(x0, y0), (x0, y1)], a.shade(c, 1.18))
                d.line([(x0, y1), (x1, y1)], a.shade(c, 0.68)), d.line([(x1, y0 + 1), (x1, y1)], a.shade(c, 0.78))
        full = img.copy()
        for y in range(16):
            for x in range(16):
                if img.getpixel((x, y))[3] == 0 and any(0 <= x + p < 16 and 0 <= y + q < 16 and img.getpixel((x + p, y + q))[3] for p, q in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                    full.putpixel((x, y), (24, 26, 32, 255))
        a.save(full, f"item/{name}")

    steel, dark, pale, gold, black = (112, 120, 130), (62, 67, 76), (170, 178, 186), (208, 152, 50), (26, 28, 33)
    white = (246, 250, 255)
    icon("portable_solar_panel", (1, 2, 14, 13, pale), *[(2 + i * 4, 3 + j * 5, 4 + i * 4, 6 + j * 5, (44, 88, 172)) for i in range(3) for j in range(2)], (6, 3, 6, 3, white), (2, 3, 2, 3, white), (10, 3, 10, 3, white))
    icon("portable_fission_reactor", (1, 1, 14, 14, steel), (3, 3, 12, 12, dark), (5, 4, 10, 11, (62, 168, 60)), (4, 5, 11, 10, (62, 168, 60)), (6, 6, 9, 9, (150, 246, 120)), (7, 7, 8, 8, (22, 60, 24), 1),
         (1, 7, 2, 8, gold, 1), (13, 7, 14, 8, gold, 1), (7, 1, 8, 2, gold, 1), (7, 13, 8, 14, gold, 1))
    for name, body, glow in (("personal_battery", steel, (140, 206, 66)), ("personal_battery_mk2", (60, 64, 82), (78, 206, 244))):
        icon(name, (6, 1, 9, 2, (196, 126, 76)), (4, 3, 11, 14, body), (5, 5, 10, 12, black, 1), *[(6, 5 + i * 3, 9, 6 + i * 3, a.shade(glow, 0.8 + i * 0.2), 1) for i in range(3)],
             *([(4, 3, 11, 3, (186, 62, 48), 1), (4, 14, 11, 14, (186, 62, 48), 1)] if "mk2" in name else []))
    for name, body, glow in (("energy_shield", steel, (64, 156, 236)), ("energy_shield_mk2", (66, 66, 86), (164, 104, 250))):
        icon(name, (2, 2, 13, 9, body), (3, 10, 12, 11, body, 1), (4, 12, 11, 12, body, 1), (6, 13, 9, 13, a.shade(body, 0.7), 1), (4, 4, 11, 8, glow), (5, 9, 10, 9, glow, 1), (6, 10, 9, 10, a.shade(glow, 0.7), 1),
             (5, 4, 6, 5, white, 1), *([(2, 2, 3, 2, gold, 1), (12, 2, 13, 2, gold, 1), (7, 2, 8, 2, gold, 1)] if "mk2" in name else []))
    icon("exoskeleton", (3, 1, 12, 4, gold), (6, 2, 9, 3, black, 1), *[b for x in (3, 10) for b in ((x, 5, x + 2, 7, pale), (x, 8, x + 2, 9, gold), (x, 10, x + 2, 12, steel), (x - 1, 13, x + 2, 14, dark))])
    icon("night_vision", (1, 5, 14, 10, dark), (2, 4, 6, 11, steel), (9, 4, 13, 11, steel), (3, 5, 5, 10, (70, 200, 78)), (10, 5, 12, 10, (70, 200, 78)), (3, 5, 4, 6, (206, 255, 200), 1), (10, 5, 11, 6, (206, 255, 200), 1), (7, 6, 8, 7, pale, 1))
    icon("belt_immunity", (2, 2, 13, 13, steel), (3, 3, 12, 12, black, 1), *[(x, y + abs(2 * x - 15) // 4, x, y + abs(2 * x - 15) // 4, (236, 188, 58), 1) for y in (4, 7, 10) for x in range(4, 12)],
         *[(i, 15 - i, i, 15 - i, (222, 62, 48), 1) for i in range(3, 13)], *[(i, 16 - i, i, 16 - i, (164, 38, 32), 1) for i in range(4, 13)])
    icon("personal_laser_defense", (4, 2, 11, 13, steel), (2, 4, 13, 11, steel), (3, 3, 12, 12, dark), (6, 1, 9, 3, pale), (6, 12, 9, 14, pale), (1, 6, 3, 9, pale), (12, 6, 14, 9, pale),
         (5, 6, 10, 9, (232, 48, 36)), (6, 5, 9, 10, (232, 48, 36)), (6, 6, 7, 7, (255, 222, 206), 1), (4, 4, 4, 4, gold, 1), (11, 4, 11, 4, gold, 1), (4, 11, 4, 11, gold, 1), (11, 11, 11, 11, gold, 1))
    icon("discharge_defense", (2, 2, 13, 13, steel), (4, 4, 11, 11, (44, 74, 150)), (8, 3, 9, 5, white, 1), (7, 5, 8, 6, white, 1), (5, 7, 10, 7, white, 1), (7, 8, 8, 9, white, 1), (6, 10, 7, 12, white, 1),
         *[(x, y, x, y, (214, 132, 78), 1) for x, y in ((3, 3), (12, 3), (3, 12), (12, 12), (3, 7), (12, 7), (3, 8), (12, 8))])
    for name, body, glow in (("personal_roboport", steel, (246, 168, 54)), ("personal_roboport_mk2", (66, 70, 88), (84, 214, 250))):
        icon(name, (2, 5, 13, 14, body), (4, 7, 11, 12, black, 1), (6, 8, 9, 11, glow), (2, 1, 3, 4, pale), (12, 1, 13, 4, pale), (2, 1, 3, 1, glow, 1), (12, 1, 13, 1, glow, 1),
             *[(x, 13, x, 13, gold if x % 4 < 2 else black, 1) for x in range(3, 13)], (4, 7, 5, 7, pale, 1), (10, 7, 11, 7, pale, 1), (4, 12, 5, 12, pale, 1), (10, 12, 11, 12, pale, 1))
    for name in ITEMS:
        a.item_model(name)
    img = Image.new("RGBA", (32, 16))
    for i, (rows, colors) in enumerate(((["..00000..", ".0222220.", ".0233210.", ".0232210.", ".0222110.", ".0221110.", "..02110..", "...010...", "....0...."], ((16, 34, 52), (44, 118, 176), (88, 190, 244), (226, 246, 255))),
                                        (["....000..", "...0320..", "..0320...", ".032000..", ".0333320.", "..000320.", "...0320..", "...020...", "...00...."], ((52, 34, 8), (176, 116, 26), (246, 184, 56), (255, 240, 176))))):
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c != ".":
                    img.putpixel((i * 9 + x, y), colors[int(c)] + (255,))
    a.save(img, "gui/armor_hud")


def data(a):
    # By hand it takes blocks of iron, because so many plates do not fit on a crafting table.
    a.table_recipe("light_armor", 1, ["B B", "PBP", "PBP"], B="minecraft:iron_block", P="iron_plate")
    a.BY_HAND.pop("light_armor")
    a.write(a.DATA / "minecraft/tags/item/enchantable/chest_armor.json", {"values": [a.name(s) for s in SUITS]})
    a.write(a.DATA / "c/tags/item/armors.json", {"values": [a.name(s) for s in SUITS]})
    a.write(a.DATA / "minecraft/tags/item/freeze_immune_wearables.json", {"values": [a.name(s) for s in ("power_armor", "power_armor_mk2")]})
    for kind in ("laser", "discharge"):
        a.write(a.DATA / a.ID / f"damage_type/{kind}.json", {"message_id": f"{a.ID}.{kind}", "scaling": "when_caused_by_living_non_player", "exhaustion": 0.1})
    path = a.DATA / "minecraft/tags/damage_type/no_knockback.json"
    a.write(path, {"values": json.loads(path.read_text())["values"] + [a.name("laser"), a.name("discharge")]})
    a.write(a.DATA / a.ID / "tags/damage_type/acid.json", {"values": [a.name("acid")]})
    a.write(a.DATA / a.ID / "tags/damage_type/bypasses_energy_shield.json", {"values": [f"minecraft:{k}" for k in (
        "drown", "starve", "in_wall", "cramming", "out_of_world", "generic_kill", "outside_border", "magic", "indirect_magic", "wither")]})


def write_all(a):
    for step in (suits, equipment, icons, data):
        step(a)
