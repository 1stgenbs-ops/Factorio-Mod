#!/usr/bin/env python3
"""Writes all textures, models, translations, recipes, tags and loot tables of the mod.

Run it from the root of the repository after changing it: python3 tools/assets.py
Every picture is drawn here from scratch. Needs Pillow.
"""
import gzip
import json
import math
import random
import shutil
import struct
from pathlib import Path

from PIL import Image, ImageDraw

ID = "ferroworks"
ROOT = Path(__file__).resolve().parent.parent / "mod/src/main/resources"
ASSETS, DATA = ROOT / "assets" / ID, ROOT / "data"

MACHINES = {
    "transport_belt": "Transport Belt", "fast_transport_belt": "Fast Transport Belt",
    "underground_belt": "Underground Belt", "fast_underground_belt": "Fast Underground Belt",
    "splitter": "Splitter", "fast_splitter": "Fast Splitter",
    "burner_inserter": "Burner Inserter", "inserter": "Inserter", "long_inserter": "Long-Handed Inserter",
    "fast_inserter": "Fast Inserter", "wooden_chest": "Wooden Storage Chest", "iron_chest": "Iron Storage Chest",
    "burner_drill": "Burner Drill", "electric_drill": "Electric Drill", "stone_furnace": "Stone Furnace",
    "steel_furnace": "Steel Furnace", "alloy_kiln": "Alloy Kiln", "assembler": "Assembler", "assembler_2": "Assembler Mk 2",
    "alloy_frame": "Alloy Frame", "input_block": "Input Block", "output_block": "Output Block", "assembly_hall": "Assembly Hall Control",
    "offshore_pump": "Offshore Pump", "pipe": "Pipe", "boiler": "Boiler", "steam_engine": "Steam Engine",
    "underground_pipe": "Underground Pipe", "storage_tank": "Storage Tank", "pumpjack": "Pumpjack", "oil_refinery": "Oil Refinery",
    "chemical_plant": "Chemical Plant", "electric_furnace": "Electric Furnace",
    "lab": "Lab",
    "small_pole": "Small Electric Pole", "medium_pole": "Medium Electric Pole", "power_coupler": "Power Coupler",
    "gun_turret": "Gun Turret", "wall": "Reinforced Wall", "bulk_inserter": "Bulk Inserter",
    "steel_casing": "Steel Casing", "firebrick_casing": "Firebrick Casing", "machine_glass": "Machine Glass",
    "blast_furnace": "Blast Furnace Control", "heating_coil": "Heating Coil",
    "distillation_tower": "Distillation Tower Control", "distillation_tray": "Distillation Tray",
    "steam_turbine": "Steam Turbine Control", "turbine_shaft": "Turbine Shaft", "turbine_blade": "Turbine Blade",
    "big_tank": "Big Tank Control",
    "reactor_casing": "Shielded Casing", "nuclear_reactor": "Nuclear Reactor Control", "fuel_channel": "Fuel Channel", "control_rod": "Control Rod",
    "heat_pipe": "Heat Pipe", "heat_exchanger": "Heat Exchanger", "concrete_casing": "Concrete Casing",
    "cooling_tower": "Cooling Tower Control", "cooling_fins": "Cooling Fins", "centrifuge": "Centrifuge",
}
FLOORS = {"concrete": "Concrete", "hazard_concrete": "Hazard Concrete", "refined_concrete": "Refined Concrete", "refined_hazard_concrete": "Refined Hazard Concrete"}
GROUND = {"ash": "Ash", "ash_rock": "Ash Rock"}
# name: title, requires, red packs, green packs, units, seconds, unlocks, percent of lab speed, then maybe blue packs and machine recipes
TECHNOLOGIES = {
    "automation": ("Automation", [], 1, 0, 10, 10, ["assembler", "long_inserter"], 0),
    "logistics": ("Logistics", [], 1, 0, 20, 15, ["underground_belt", "splitter"], 0),
    "electric_mining": ("Electric Mining", [], 1, 0, 25, 10, ["electric_drill"], 0),
    "steel_processing": ("Steel Processing", [], 1, 0, 50, 5, ["steel_plate"], 0),
    "power_coupling": ("Power Coupling", [], 1, 0, 20, 10, ["power_coupler"], 0),
    "gun_turrets": ("Gun Turrets", [], 1, 0, 10, 10, ["gun_turret"], 0),
    "walls": ("Reinforced Walls", [], 1, 0, 10, 10, ["wall"], 0),
    "fast_inserters": ("Fast Inserters", ["automation"], 1, 0, 30, 15, ["fast_inserter"], 0),
    "green_science": ("Green Science", ["automation", "logistics"], 1, 0, 75, 5, ["green_science"], 0),
    "automation_2": ("Automation 2", ["green_science", "steel_processing"], 1, 1, 40, 15, ["assembler_2"], 0),
    "piercing_rounds": ("Piercing Rounds", ["gun_turrets", "green_science", "steel_processing"], 1, 1, 20, 15, ["piercing_magazine"], 0),
    "steel_furnaces": ("Steel Furnaces", ["green_science", "steel_processing"], 1, 1, 75, 30, ["steel_furnace"], 0),
    "lab_speed_1": ("Lab Speed 1", ["green_science"], 1, 1, 100, 30, [], 20),
    "power_distribution": ("Power Distribution", ["green_science", "steel_processing"], 1, 1, 120, 30, ["medium_pole"], 0),
    "logistics_2": ("Logistics 2", ["green_science"], 1, 1, 200, 30, ["fast_transport_belt", "fast_underground_belt", "fast_splitter"], 0),
    "assembly_halls": ("Assembly Halls", ["automation_2"], 1, 1, 100, 30, ["alloy_frame", "input_block", "output_block", "assembly_hall"], 0),
    "engines": ("Engines", ["green_science", "steel_processing"], 1, 1, 100, 15, ["engine_unit"], 0),
    "fluid_handling": ("Fluid Handling", ["automation_2", "engines"], 1, 1, 50, 15, ["underground_pipe", "storage_tank"], 0),
    "oil_gathering": ("Oil Gathering", ["fluid_handling"], 1, 1, 100, 30, ["pumpjack"], 0),
    "oil_processing": ("Oil Processing", ["oil_gathering"], 1, 1, 100, 30, ["oil_refinery", "chemical_plant"], 0, 0, ["chemistry/solid_fuel_from_petroleum_gas"]),
    "plastics": ("Plastics", ["oil_processing"], 1, 1, 200, 30, ["plastic"], 0),
    "sulfur": ("Sulfur", ["oil_processing"], 1, 1, 150, 30, ["sulfur"], 0, 0, ["chemistry/sulfuric_acid"]),
    "advanced_circuits": ("Advanced Circuits", ["plastics"], 1, 1, 200, 15, ["advanced_circuit"], 0),
    "blue_science": ("Blue Science", ["advanced_circuits", "sulfur"], 1, 1, 75, 10, ["blue_science"], 0),
    "advanced_oil": ("Advanced Oil Processing", ["blue_science"], 1, 1, 75, 30, [], 0, 1, [
        "oil_processing/advanced_oil_processing", "chemistry/heavy_oil_cracking", "chemistry/light_oil_cracking",
        "chemistry/solid_fuel_from_heavy_oil", "chemistry/solid_fuel_from_light_oil"]),
    "electric_smelting": ("Electric Smelting", ["blue_science"], 1, 1, 250, 30, ["electric_furnace"], 0, 1),
    "big_machines": ("Big Machines", ["assembly_halls"], 1, 1, 100, 30, ["steel_casing", "machine_glass"], 0),
    "big_tanks": ("Big Tanks", ["big_machines", "fluid_handling"], 1, 1, 100, 30, ["big_tank"], 0),
    "speed_cards": ("Speed Cards", ["advanced_circuits"], 1, 1, 100, 30, ["speed_card"], 0),
    "efficiency_cards": ("Efficiency Cards", ["advanced_circuits"], 1, 1, 100, 30, ["efficiency_card"], 0),
    "productivity_cards": ("Productivity Cards", ["advanced_circuits"], 1, 1, 100, 30, ["productivity_card"], 0),
    "bulk_inserters": ("Bulk Inserters", ["fast_inserters", "logistics_2", "advanced_circuits"], 1, 1, 150, 30, ["bulk_inserter"], 0),
    "blast_furnaces": ("Blast Furnaces", ["big_machines", "electric_smelting"], 1, 1, 250, 30, ["blast_furnace", "firebrick_casing", "heating_coil"], 0, 1),
    "distillation_towers": ("Distillation Towers", ["big_machines", "advanced_oil"], 1, 1, 200, 30, ["distillation_tower", "distillation_tray"], 0, 1),
    "steam_turbines": ("Steam Turbines", ["big_machines", "blue_science"], 1, 1, 250, 30, ["steam_turbine", "turbine_shaft", "turbine_blade"], 0, 1),
    "concrete": ("Concrete", ["oil_processing"], 1, 1, 250, 30, list(FLOORS), 0),
    "uranium_processing": ("Uranium Processing", ["blue_science", "concrete"], 1, 1, 200, 30, ["centrifuge", "fuel_cell"], 0, 1, ["centrifuging/uranium_processing"]),
    "nuclear_power": ("Nuclear Power", ["uranium_processing", "steam_turbines"], 1, 1, 800, 30,
                      ["nuclear_reactor", "reactor_casing", "fuel_channel", "control_rod", "heat_pipe", "heat_exchanger"], 0, 1),
    "cooling_towers": ("Cooling Towers", ["nuclear_power"], 1, 1, 250, 30, ["cooling_tower", "concrete_casing", "cooling_fins"], 0, 1),
    "fuel_recycling": ("Fuel Recycling", ["nuclear_power"], 1, 1, 500, 30, [], 0, 1, ["centrifuging/fuel_recycling"]),
    "enrichment": ("Uranium Enrichment", ["uranium_processing"], 1, 1, 1500, 30, [], 0, 1, ["centrifuging/enrichment"]),
    "military": ("Military", [], 1, 0, 10, 15, ["submachine_gun", "shotgun", "shotgun_shells"], 0),
    "military_2": ("Military 2", ["military", "piercing_rounds"], 1, 1, 20, 15, ["grenade"], 0),
    "military_3": ("Military 3", ["military_2", "blue_science"], 1, 1, 100, 60, ["combat_shotgun", "poison_capsule", "slowdown_capsule"], 0, 1),
    "military_4": ("Military 4", ["military_3", "explosives"], 1, 1, 150, 45, ["cluster_grenade", "piercing_shells"], 0, 1),
    "explosives": ("Explosives", ["sulfur"], 1, 1, 100, 15, ["explosives"], 0),
    "flamethrowers": ("Flamethrowers", ["military_2", "oil_processing"], 1, 1, 50, 30, ["flamethrower", "flame_fuel"], 0),
    "rocketry": ("Rocketry", ["explosives", "flamethrowers"], 1, 1, 120, 15, ["rocket_launcher", "rocket"], 0),
    "explosive_rocketry": ("Explosive Rocketry", ["rocketry", "military_3"], 1, 1, 100, 30, ["explosive_rocket"], 0, 1),
    "uranium_rounds": ("Uranium Rounds", ["uranium_processing", "military_4"], 1, 1, 1000, 45, ["uranium_magazine"], 0, 1),
    "lab_speed_2": ("Lab Speed 2", ["lab_speed_1", "blue_science"], 1, 1, 250, 30, [], 30, 1),
}
# What stands for a technology that only gives recipes.
ICONS = {"advanced_oil": "oil_refinery", "enrichment": "uranium_235", "fuel_recycling": "used_fuel_cell"}
LOCKED = {item for t in TECHNOLOGIES.values() for item in t[6]}
DEPOSITS = {"iron": "raw_iron", "copper": "raw_copper", "coal": "coal", "stone": "cobblestone", "tin": "raw_tin", "uranium": "raw_uranium"}
ITEMS = {
    "pollution_meter": "Pollution Meter", "repair_kit": "Repair Kit", "magazine": "Magazine", "piercing_magazine": "Piercing Magazine",
    "blueprint": "Blueprint", "red_science": "Red Science Pack", "green_science": "Green Science Pack", "blue_science": "Blue Science Pack", "raw_tin": "Raw Tin", "stone_brick": "Furnace Brick", "iron_plate": "Iron Plate", "copper_plate": "Copper Plate",
    "tin_plate": "Tin Plate", "bronze_plate": "Bronze Plate", "steel_plate": "Steel Plate", "iron_gear": "Iron Gear",
    "iron_stick": "Iron Stick", "copper_cable": "Copper Wire", "circuit": "Electronic Circuit",
    "plastic": "Plastic Bar", "sulfur": "Sulfur", "solid_fuel": "Solid Fuel", "advanced_circuit": "Advanced Circuit", "engine_unit": "Engine Unit",
    "raw_uranium": "Raw Uranium", "uranium_235": "Uranium-235", "uranium_238": "Uranium-238", "fuel_cell": "Uranium Fuel Cell", "used_fuel_cell": "Used Fuel Cell",
    "uranium_magazine": "Uranium Magazine", "pistol": "Pistol", "submachine_gun": "Submachine Gun", "shotgun": "Shotgun", "combat_shotgun": "Combat Shotgun",
    "rocket_launcher": "Rocket Launcher", "flamethrower": "Flamethrower", "shotgun_shells": "Shotgun Shells", "piercing_shells": "Piercing Shotgun Shells",
    "rocket": "Rocket", "explosive_rocket": "Explosive Rocket", "flame_fuel": "Flamethrower Fuel", "grenade": "Grenade", "cluster_grenade": "Cluster Grenade",
    "poison_capsule": "Poison Capsule", "slowdown_capsule": "Slowdown Capsule", "explosives": "Explosives",
    "speed_card": "Speed Card 1", "efficiency_card": "Efficiency Card 1", "productivity_card": "Productivity Card 1",
}
# title, colour
FLUIDS = {"water": ("Water", (52, 96, 190)), "steam": ("Steam", (222, 224, 230)), "crude_oil": ("Crude Oil", (34, 30, 34)),
          "heavy_oil": ("Heavy Oil", (178, 74, 34)), "light_oil": ("Light Oil", (232, 180, 62)), "petroleum_gas": ("Petroleum Gas", (150, 84, 190)), "hot_steam": ("Superheated Steam", (246, 251, 255)),
          "used_steam": ("Used Steam", (180, 188, 200)), "sulfuric_acid": ("Sulfuric Acid", (216, 224, 74))}
# name: title, shell colour, spot colour
SKITTERS = {"small": ((185, 138, 78), (120, 82, 44)), "medium": ((168, 69, 58), (98, 36, 34)),
            "big": ((74, 111, 165), (38, 58, 98)), "giant": ((79, 138, 75), (38, 76, 42))}
# The names of all enemies.
ENEMIES = [f"{k}_{kind}" for kind in ("skitter", "spitter", "worm") for k in SKITTERS]
METAL = {"iron": (176, 182, 188), "copper": (208, 118, 74), "tin": (206, 214, 208), "bronze": (190, 138, 62),
         "steel": (112, 122, 136), "coal": (38, 38, 42), "stone": (196, 178, 140), "uranium": (118, 206, 74)}


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n")


def save(img, name):
    path = ASSETS / "textures" / f"{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


# ---- Drawing ----

def shade(c, f):
    return tuple(max(0, min(255, round(v * f))) for v in c[:3])


def noise(size, color, spread, seed):
    rng = random.Random(seed)
    img = Image.new("RGBA", (size, size))
    for y in range(size):
        for x in range(size):
            img.putpixel((x, y), shade(color, 1 + rng.uniform(-spread, spread)) + (255,))
    return img


def panel(color, seed, spread=0.04):
    """A metal plate with a lit edge, a dark edge and four rivets."""
    img = noise(16, color, spread, seed)
    d = ImageDraw.Draw(img)
    d.line([(0, 0), (15, 0)], shade(color, 1.25))
    d.line([(0, 0), (0, 15)], shade(color, 1.15))
    d.line([(0, 15), (15, 15)], shade(color, 0.6))
    d.line([(15, 0), (15, 15)], shade(color, 0.7))
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        d.point((x, y), shade(color, 0.55))
    return img


def bricks(color, seed):
    img = noise(16, color, 0.08, seed)
    d = ImageDraw.Draw(img)
    for row in range(4):
        y = row * 4 + 3
        d.line([(0, y), (15, y)], shade(color, 0.6))
        for x in range(3 + (row % 2) * 4, 16, 8):
            d.line([(x, y - 3), (x, y)], shade(color, 0.6))
    return img


def fire(img, box, lit):
    d = ImageDraw.Draw(img)
    d.rectangle(box, (28, 24, 24))
    if lit:
        x0, y0, x1, y1 = box
        for x in range(x0 + 1, x1):
            h = 1 + (x * 7 + 3) % max(2, y1 - y0 - 1)
            d.line([(x, y1 - h), (x, y1 - 1)], (240, 120, 30))
            d.point((x, y1 - 1), (255, 214, 90))
    return img


def lamp(img, x, y, lit):
    ImageDraw.Draw(img).rectangle((x, y, x + 1, y + 1), (110, 230, 90) if lit else (70, 40, 36))
    return img


# ---- Belts ----

BELT = 32  # texels per block, twice the usual, so that the pattern can move in small steps


def belt_color(phase, across, mark):
    """Colour of the belt surface, by the distance along it and from -1 to 1 across it."""
    v = (phase - abs(across) * 5) % 16
    base = (72, 72, 76) if int(phase) % 4 else (62, 62, 66)
    if v < 3 and abs(across) < 0.62:
        return mark
    return base


def belt_strip(kind, step, mark):
    frames = 32 // math.gcd(32, step) if step else 1
    img = Image.new("RGBA", (BELT, BELT * frames))
    for f in range(frames):
        for y in range(BELT):
            for x in range(BELT):
                px, py = x + 0.5, y + 0.5
                if kind == "straight":
                    along, across = BELT - py, (px - 16) / 16
                else:
                    # Items come from the right and leave at the top, around the top right corner.
                    dx, dy = BELT - px, py
                    r = math.hypot(dx, dy)
                    along = BELT - math.degrees(math.atan2(dy, dx)) / 90 * BELT
                    across = (16 - r) / 16
                    if abs(across) > 1:
                        img.putpixel((x, y + f * BELT), (0, 0, 0, 0))
                        continue
                c = belt_color((f * step - along) % 32, across, mark)
                if abs(across) > 0.88:
                    c = (150, 150, 156)
                img.putpixel((x, y + f * BELT), c + (255,))
    return img


def mirror(img):
    return img.transpose(Image.FLIP_LEFT_RIGHT)


def belt_textures(prefix, step, mark):
    for kind in ("straight", "right", "left"):
        img = belt_strip("right" if kind == "left" else kind, step, mark)
        if kind == "left":
            img = mirror(img)
        name = f"block/{prefix}_{kind}"
        save(img, name)
        write(ASSETS / "textures" / f"{name}.png.mcmeta", {"animation": {"frametime": 1}})


# ---- Models ----

def box(a, b, tex, faces=None, **extra):
    """One cuboid. tex is a texture key or a dict from face to key."""
    f = {}
    for side in faces or ("north", "south", "east", "west", "up", "down"):
        key = tex if isinstance(tex, str) else tex.get(side, tex["*"])
        x0, y0, z0, x1, y1, z1 = *a, *b
        uv = {"up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0),
              "north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
              "west": (z0, 16 - y1, z1, 16 - y0), "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0)}[side]
        # Models may reach out of their block, textures may not.
        u0, v0, u1, v1 = uv
        su, sv = math.floor(u0 / 16) * 16, math.floor(v0 / 16) * 16
        u0, u1, v0, v1 = u0 - su, u1 - su, v0 - sv, v1 - sv
        if u1 > 16:
            u0, u1 = 0, 16
        if v1 > 16:
            v0, v1 = 0, 16
        f[side] = {"texture": f"#{key}", "uv": [u0, v0, u1, v1]}
    return {"from": list(a), "to": list(b), "faces": f, **extra}


def model(name, textures, elements, **extra):
    write(ASSETS / "models" / f"{name}.json", {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout",
        "textures": {k: f"{ID}:block/{v}" for k, v in textures.items()} | {"particle": f"{ID}:block/{next(iter(textures.values()))}"},
        "elements": elements, **extra})


TURN = {"north": 0, "east": 90, "south": 180, "west": 270}


def ref(name, y=0, **more):
    return {"model": f"{ID}:block/{name}"} | ({"y": y} if y else {}) | more


def variants(name, table):
    """table maps extra properties, such as 'active=true', to a model name."""
    write(ASSETS / "blockstates" / f"{name}.json", {"variants": {
        ",".join(filter(None, [f"facing={side}", props])): ref(m, y) for props, m in table.items() for side, y in TURN.items()}})


def item_model(name, parent=None, **extra):
    if parent:
        write(ASSETS / "models/item" / f"{name}.json", {"parent": f"{ID}:block/{parent}", **extra})
    else:
        write(ASSETS / "models/item" / f"{name}.json",
              {"parent": "minecraft:item/generated", "textures": {"layer0": f"{ID}:item/{name}"}})


def belts():
    save(noise(16, (92, 92, 98), 0.05, 1), "block/belt_side")
    for pre, name, step, mark, paint in (("", "", 3, (232, 184, 50), (214, 168, 44)), ("fast_", "fast_", 6, (222, 70, 54), (196, 58, 46))):
        belt_textures(f"{pre}belt", step, mark)
        save(panel(paint, 2), f"block/{pre}belt_hood")
        belt, side = f"{pre}belt_straight", "belt_side"
        faces = {"top": belt, "side": side}
        model(f"block/{pre}transport_belt", faces, [box((0, 0, 0), (16, 3, 16), {"up": "top", "*": "side"})])
        for k in ("left", "right"):
            model(f"block/{pre}transport_belt_{k}", {"top": f"{pre}belt_{k}", "side": side},
                  [box((0, 0, 0), (16, 3, 16), {"up": "top", "*": "side"}, ("up", "down")),
                   box((0, 0, 0), (16, 2.9, 16), "side")])
        for k, angle in (("up", 45), ("down", -45)):
            slope = {"rotation": {"origin": [8, 11, 8], "axis": "x", "angle": angle, "rescale": True}}
            plane = box((0, 11, 0), (16, 11, 16), {"up": "top", "*": "side"}, ("up", "down"), **slope)
            model(f"block/{pre}transport_belt_{k}", faces, [plane])
        variants(f"{pre}transport_belt", {"shape=straight": f"{pre}transport_belt", **{
            f"shape={k}": f"{pre}transport_belt_{k}" for k in ("left", "right", "up", "down")}})
        item_model(f"{pre}transport_belt", f"{pre}transport_belt")

        hood = {"top": belt, "side": side, "hood": f"{pre}belt_hood"}
        entry = [box((0, 0, 7), (16, 3, 16), {"up": "top", "*": "side"}), box((0, 0, 0), (16, 8, 7), "hood"),
                 box((0, 3, 7), (1.5, 8, 11), "hood"), box((14.5, 3, 7), (16, 8, 11), "hood")]
        exit_ = [box((0, 0, 0), (16, 3, 9), {"up": "top", "*": "side"}), box((0, 0, 9), (16, 8, 16), "hood"),
                 box((0, 3, 5), (1.5, 8, 9), "hood"), box((14.5, 3, 5), (16, 8, 9), "hood")]
        model(f"block/{pre}underground_belt", hood, entry)
        model(f"block/{pre}underground_belt_exit", hood, exit_)
        variants(f"{pre}underground_belt", {"exit=false": f"{pre}underground_belt", "exit=true": f"{pre}underground_belt_exit"})
        item_model(f"{pre}underground_belt", f"{pre}underground_belt")

        split = [box((0, 0, 0), (16, 3, 16), {"up": "top", "*": "side"}), box((0, 5.5, 5), (16, 8, 11), "hood"),
                 box((0, 3, 5), (1, 5.5, 11), "hood"), box((15, 3, 5), (16, 5.5, 11), "hood")]
        model(f"block/{pre}splitter", hood, split)
        variants(f"{pre}splitter", {"": f"{pre}splitter"})
        item_model(f"{pre}splitter", f"{pre}splitter")


def inserters():
    save(noise(16, (150, 150, 158), 0.06, 3), "block/arm")
    save(noise(16, (52, 44, 40), 0.1, 4), "block/wire")
    colors = {"burner_inserter": (112, 104, 98), "inserter": (222, 176, 56), "long_inserter": (206, 72, 54), "fast_inserter": (70, 122, 200),
              "bulk_inserter": (76, 158, 92)}
    for name, c in colors.items():
        save(panel(c, 5), f"block/{name}")
        base = [box((2, 0, 2), (14, 4, 14), "base"), box((6, 4, 6), (10, 7.5, 10), "arm")]
        model(f"block/{name}", {"base": name, "arm": "arm"}, base)
        variants(name, {"": name})
        arm = [box((7, 7, -2), (9, 12, 8), "arm"), box((6.5, 5, -4), (9.5, 11, -2), "arm")]
        model(f"block/{name}_item", {"base": name, "arm": "arm"}, base + arm)
        item_model(name, f"{name}_item")


def chests():
    for name, c, lines in (("wooden_chest", (156, 112, 64), True), ("iron_chest", METAL["iron"], False)):
        side = noise(16, c, 0.06, 6)
        d = ImageDraw.Draw(side)
        if lines:
            for y in (5, 9, 13):
                d.line([(0, y), (15, y)], shade(c, 0.7))
        d.rectangle((1, 2, 14, 15), outline=shade(c, 0.55))
        d.rectangle((7, 6, 8, 9), (70, 66, 60))
        save(side, f"block/{name}_side")
        top = noise(16, c, 0.06, 7)
        ImageDraw.Draw(top).rectangle((1, 1, 14, 14), outline=shade(c, 0.55))
        save(top, f"block/{name}_top")
        model(f"block/{name}", {"side": f"{name}_side", "top": f"{name}_top"},
              [box((1, 0, 1), (15, 14, 15), {"up": "top", "down": "top", "*": "side"})])
        variants(name, {"": name})
        item_model(name, name)


def cube(name, side, top, front, front_on, back=None):
    save(side, f"block/{name}_side")
    save(top, f"block/{name}_top")
    save(back or side, f"block/{name}_back")
    for suffix, img in (("", front), ("_on", front_on)):
        save(img, f"block/{name}_front{suffix}")
        tex = {"front": f"{name}_front{suffix}", "side": f"{name}_side", "top": f"{name}_top", "back": f"{name}_back"}
        model(f"block/{name}{suffix}", tex,
              [box((0, 0, 0), (16, 16, 16), {"north": "front", "south": "back", "up": "top", "down": "side", "*": "side"})])
    variants(name, {"active=false": name, "active=true": f"{name}_on"})
    item_model(name, name)


def machines():
    grey, dark = (140, 134, 126), (96, 100, 108)

    def furnace(name, wall):
        def front(lit):
            img = wall(9)
            fire(img, (4, 8, 11, 13), lit)
            ImageDraw.Draw(img).line([(3, 7), (12, 7)], (60, 56, 54))
            return img
        top = wall(10)
        ImageDraw.Draw(top).rectangle((5, 5, 10, 10), (40, 36, 36), (74, 68, 64))
        cube(name, wall(8), top, front(False), front(True))

    furnace("stone_furnace", lambda s: bricks(grey, s))
    furnace("steel_furnace", lambda s: panel(METAL["steel"], s))

    def kiln(lit):
        img = bricks((170, 96, 66), 12)
        d = ImageDraw.Draw(img)
        for x in (3, 9):  # two crucibles
            d.rectangle((x, 3, x + 3, 6), (64, 52, 48))
            d.line([(x + 1, 4), (x + 2, 4)], (250, 170, 60) if lit else (120, 100, 90))
        return fire(img, (4, 9, 11, 13), lit)

    top = bricks((170, 96, 66), 13)
    for x in (3, 9):
        ImageDraw.Draw(top).rectangle((x, 6, x + 3, 9), (50, 40, 38), (92, 72, 60))
    cube("alloy_kiln", bricks((170, 96, 66), 11), top, kiln(False), kiln(True))

    def gear_face(color, lit, seed):
        img = panel(color, seed)
        draw_gear(ImageDraw.Draw(img), 8, 8, 5, 3.6, 1.6, (196, 196, 200), color)
        return lamp(img, 12, 3, lit)

    a = (96, 120, 150)
    top = panel(a, 15)
    ImageDraw.Draw(top).rectangle((4, 4, 11, 11), shade(a, 0.5), shade(a, 1.2))
    cube("assembler", panel(a, 14), top, gear_face(a, False, 16), gear_face(a, True, 16))

    a2 = (92, 138, 110)
    top = panel(a2, 35)
    ImageDraw.Draw(top).rectangle((4, 4, 11, 11), shade(a2, 0.5), shade(a2, 1.2))
    cube("assembler_2", panel(a2, 36), top, gear_face(a2, False, 37), gear_face(a2, True, 37))

    def flasks(lit):
        w = (206, 210, 214)
        img = panel(w, 38)
        d = ImageDraw.Draw(img)
        d.rectangle((2, 3, 13, 12), (58, 70, 84), (120, 126, 134))
        for x, c in ((4, (206, 62, 56)), (9, (72, 176, 82))):
            c = c if lit else shade(c, 0.6)
            d.rectangle((x + 1, 5, x + 1, 7), (190, 206, 216))
            d.rectangle((x, 8, x + 2, 11), c)
            d.point((x, 8), shade(c, 1.35))
        return img

    top = panel((206, 210, 214), 39)
    ImageDraw.Draw(top).ellipse((4, 4, 11, 11), (108, 158, 190), (120, 126, 134))
    cube("lab", panel((206, 210, 214), 40), top, flasks(False), flasks(True))

    def screen(lit):
        img = gear_face(a, lit, 31)
        d = ImageDraw.Draw(img)
        d.rectangle((2, 4, 13, 12), (26, 34, 40), METAL["bronze"])
        glow = (110, 220, 150) if lit else (70, 96, 100)
        for y, x1 in ((6, 10), (8, 7), (10, 9)):
            d.line([(4, y), (x1, y)], glow)
        return lamp(img, 12, 2, lit)

    cube("assembly_hall", panel(a, 32), panel(a, 33), screen(False), screen(True))
    img = panel(METAL["bronze"], 34)
    d = ImageDraw.Draw(img)
    d.rectangle((3, 3, 12, 12), shade(METAL["bronze"], 0.55), shade(METAL["bronze"], 0.8))
    d.line([(4, 4), (11, 11)], METAL["bronze"], 2)
    d.line([(11, 4), (4, 11)], METAL["bronze"], 2)
    save(img, "block/alloy_frame")
    model("block/alloy_frame", {"all": "alloy_frame"}, [box((0, 0, 0), (16, 16, 16), "all")])
    variants("alloy_frame", {"": "alloy_frame"})
    item_model("alloy_frame", "alloy_frame")

    # The same colours stand for the input and output of a splitter that go first.
    for name, c, rows in (("splitter_in", (92, 176, 236), ["########", "...##...", "..####..", ".######.", "########", "...##...", "...##...", "...##..."]),
                          ("splitter_out", (244, 150, 52), ["...##...", "..####..", ".######.", "########", "...##...", "...##...", "...##...", "########"])):
        img = Image.new("RGBA", (16, 16), (30, 32, 38, 255))
        for y, row in enumerate(rows):
            for x, p in enumerate(row):
                if p == "#":
                    ImageDraw.Draw(img).rectangle((x * 3 // 2 + 2, y * 3 // 2 + 2, x * 3 // 2 + 3, y * 3 // 2 + 3), c + (255,))
        save(img, f"block/{name}")

    # An arrow into a tray, and one out of it.
    into = ["....##....", "....##....", "....##....", "..######..", "...####...", "....##....", ".t......t.", ".t......t.", ".tttttttt."]
    away = ["....##....", "...####...", "..######..", "....##....", "....##....", "....##....", ".t......t.", ".t......t.", ".tttttttt."]
    for name, glow, rows, seed in (("input_block", (92, 176, 236), into, 62), ("output_block", (244, 150, 52), away, 63)):
        img = panel(METAL["bronze"], seed)
        d = ImageDraw.Draw(img)
        d.rectangle((2, 2, 13, 13), (30, 32, 38), shade(METAL["bronze"], 0.6))
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c != ".":
                    img.putpixel((x + 3, y + 3), (glow if c == "#" else (168, 172, 180)) + (255,))
        save(img, f"block/{name}")
        model(f"block/{name}", {"all": name}, [box((0, 0, 0), (16, 16, 16), "all")])
        variants(name, {"": name})
        item_model(name, name)

    def drill(color, burner, lit):
        img = panel(color, 18)
        d = ImageDraw.Draw(img)
        d.rectangle((5, 9, 10, 15), (36, 34, 34), shade(color, 0.6))  # the chute
        if burner:
            fire(img, (5, 3, 10, 6), lit)
        else:
            d.line([(4, 5), (11, 5)], (232, 190, 60))
            lamp(img, 7, 2, lit)
        return img

    for name, c, burner in (("burner_drill", (130, 108, 88), True), ("electric_drill", (188, 150, 58), False)):
        top = panel(c, 20)
        draw_gear(ImageDraw.Draw(top), 8, 8, 6, 4.5, 2, (90, 90, 96), shade(c, 0.6))
        cube(name, panel(c, 19), top, drill(c, burner, False), drill(c, burner, True))

    b = METAL["bronze"]

    def boiler(lit):
        return fire(panel(b, 21), (3, 7, 12, 13), lit)

    def port(img, inner):
        d = ImageDraw.Draw(img)
        d.ellipse((4, 4, 11, 11), (92, 94, 100), (60, 60, 66))
        d.ellipse((6, 6, 9, 9), inner)
        return img

    cube("boiler", port(panel(b, 22), (52, 96, 190)), port(panel(b, 23), (226, 226, 230)), boiler(False), boiler(True))

    def wheel(lit):
        img = panel(dark, 24)
        d = ImageDraw.Draw(img)
        d.ellipse((2, 2, 13, 13), None, b, 2)
        for i in range(3):
            t = math.pi * i / 3 + (0.5 if lit else 0)
            d.line([(8 - 5 * math.cos(t), 8 - 5 * math.sin(t)), (8 + 5 * math.cos(t), 8 + 5 * math.sin(t))], shade(b, 0.8))
        return lamp(img, 7, 7, lit)

    s = port(panel(dark, 25), (226, 226, 230))
    cube("steam_engine", s, s, wheel(False), wheel(True))

    c = (84, 124, 130)
    save(panel(c, 26), "block/offshore_pump")
    save(port(panel(c, 27), (52, 96, 190)), "block/offshore_pump_port")
    model("block/offshore_pump", {"side": "offshore_pump_port", "body": "offshore_pump", "pipe": "pipe"}, [
        box((2, 0, 2), (14, 8, 14), "body"), box((5, 5, 0), (11, 11, 16), {"north": "side", "south": "side", "*": "pipe"}),
        box((0, 5, 5), (16, 11, 11), {"east": "side", "west": "side", "*": "pipe"}), box((5, 8, 5), (11, 16, 11), {"up": "side", "*": "pipe"})])
    variants("offshore_pump", {"": "offshore_pump"})
    item_model("offshore_pump", "offshore_pump")


def port(img, fluid):
    """An opening for a pipe, in the colour of what flows through it."""
    c = FLUIDS[fluid][1] if fluid else (24, 24, 28)
    d = ImageDraw.Draw(img)
    d.ellipse((3, 3, 12, 12), (92, 94, 100), (54, 54, 60))
    d.ellipse((5, 5, 10, 10), c, shade(c, 0.6))
    d.line([(6, 6), (7, 6)], shade(c, 1.4))
    return img


def sided(name, faces, active):
    """A full block with its own picture on every side. active holds the pictures that change while it works."""
    for side, img in faces.items():
        save(img, f"block/{name}_{side}")
    for side, img in active.items():
        save(img, f"block/{name}_{side}_on")
    for suffix, on in (("", ()), ("_on", active)):
        model(f"block/{name}{suffix}", {s: f"{name}_{s}" + ("_on" if s in on else "") for s in faces},
              [box((0, 0, 0), (16, 16, 16), {s: s for s in faces} | {"*": "up"})])
    variants(name, {"active=false": name, "active=true": f"{name}_on"})
    item_model(name, name)


def hull(name, plate, frame, corner, glass=False):
    """The pictures of a wall that flows together: with a frame all around, with two sides of it, with corners only, and without.

    plate is the picture in the middle. frame has the colours from the edge inwards, and corner is the colour of rivets."""
    for picture, sides in enumerate(("ltrb", "tb", "lr", "", "")):
        img = plate.copy()
        d = ImageDraw.Draw(img)
        for i, c in enumerate(frame):
            j = 15 - i
            # The frame is lit from the top left.
            if "l" in sides:
                d.line([(i, 0), (i, 15)], shade(c, 1.08) + (255,))
            if "r" in sides:
                d.line([(j, 0), (j, 15)], shade(c, 0.86) + (255,))
        for i, c in enumerate(frame):
            j = 15 - i
            a, b = (i, j) if sides == "ltrb" else (0, 15)
            if "t" in sides:
                d.line([(a, i), (b, i)], shade(c, 1.15) + (255,))
            if "b" in sides:
                d.line([(a, j), (b, j)], shade(c, 0.75) + (255,))
        if sides == "ltrb" and len(frame) > 2:
            for x in (1, 14):
                for y in (1, 14):
                    d.point((x, y), corner + (255,))
        if picture == 3:
            for x in range(16):
                for y in range(16):
                    i = min(x, 15 - x), min(y, 15 - y)
                    if max(i) < len(frame):
                        img.putpixel((x, y), shade(frame[max(i)], 1) + (255,))
        save(img, f"block/{name}" + (f"_{picture}" if picture else ""))
    kind = "minecraft:translucent" if glass else "minecraft:cutout"
    write(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "render_type": kind, "textures": {"all": f"{ID}:block/{name}"}})
    variants(name, {"": name})
    item_model(name, name)


def control_front(wall, color):
    """The plain picture of a wall with a dark screen in it."""
    img = Image.open(ASSETS / f"textures/block/{wall}.png").convert("RGBA")
    ImageDraw.Draw(img).rectangle((3, 3, 12, 12), (24, 28, 34), color)
    return img


def control(name, wall, color, draw):
    side = Image.open(ASSETS / f"textures/block/{wall}.png").convert("RGBA")
    faces = []
    for lit in (False, True):
        img = control_front(wall, color)
        draw(img, ImageDraw.Draw(img), lit)
        faces.append(lamp(img, 13, 1, lit))
    cube(name, side, side, *faces)


def big_machines():
    steel, brick, bronze = (104, 112, 124), (150, 84, 62), METAL["bronze"]
    trim = (150, 158, 170)

    # Steel plates with a fine seam between them.
    plate = noise(16, steel, 0.025, 110)
    d = ImageDraw.Draw(plate)
    d.line([(0, 15), (15, 15)], shade(steel, 0.8))
    d.line([(15, 0), (15, 15)], shade(steel, 0.84))
    d.line([(0, 0), (14, 0)], shade(steel, 1.1))
    for x, y in ((2, 13), (12, 13), (2, 2), (12, 2)):
        d.point((x, y), shade(steel, 0.72))
    hull("steel_casing", plate, (trim, shade(trim, 0.92), shade(steel, 0.55)), (74, 80, 90))
    plate = bricks(brick, 111)
    hull("firebrick_casing", plate, ((122, 126, 134), (108, 112, 120), (66, 40, 34)), (60, 62, 68))
    pane = Image.new("RGBA", (16, 16), (150, 196, 214, 46))
    d = ImageDraw.Draw(pane)
    for x, y, n in ((3, 9, 4), (4, 10, 3), (10, 4, 2)):
        for i in range(n):
            pane.putpixel((x + i, y - i), (232, 246, 252, 110))
    hull("machine_glass", pane, (trim, shade(steel, 0.7)), (74, 80, 90), glass=True)

    def flame(img, d, lit):
        a, b = ((244, 128, 36), (255, 220, 110)) if lit else ((112, 74, 50), (140, 108, 78))
        d.polygon([(7, 4), (10, 8), (10, 10), (8, 11), (6, 11), (5, 9), (6, 7)], a)
        d.polygon([(8, 8), (9, 10), (7, 11), (6, 10)], b)

    def column(img, d, lit):
        d.rectangle((6, 4, 9, 11), (70, 78, 90), (150, 158, 170))
        for y, c in ((5, (242, 216, 138)), (7, (192, 112, 42)), (9, (90, 56, 40))):
            d.line([(7, y), (8, y)], c if lit else shade(c, 0.5))
            d.line([(10, y), (11, y)], (150, 158, 170))
        d.line([(4, 10), (5, 10)], (150, 158, 170))

    def rotor(img, d, lit):
        for i in range(6):
            t = math.pi * i / 3 + (0.4 if lit else 0)
            d.line([(7.5, 7.5), (7.5 + 4 * math.cos(t), 7.5 + 4 * math.sin(t))], (206, 214, 224) if lit else (120, 126, 136))
        d.rectangle((7, 7, 8, 8), bronze)

    def drop(img, d, lit):
        c = (84, 160, 226)
        d.polygon([(7, 4), (8, 4), (11, 9), (10, 11), (5, 11), (4, 9)], c, shade(c, 0.6))
        d.line([(6, 8), (6, 9)], shade(c, 1.4))

    control("blast_furnace", "firebrick_casing", bronze, flame)
    control("distillation_tower", "steel_casing", bronze, column)
    control("steam_turbine", "steel_casing", bronze, rotor)
    side = Image.open(ASSETS / "textures/block/steel_casing.png").convert("RGBA")
    save(side, "block/big_tank_side")
    front = control_front("steel_casing", bronze)
    drop(front, ImageDraw.Draw(front), True)
    save(front, "block/big_tank_front")
    model("block/big_tank", {"front": "big_tank_front", "side": "big_tank_side"}, [box((0, 0, 0), (16, 16, 16), {"north": "front", "*": "side"})])
    variants("big_tank", {"": "big_tank"})
    item_model("big_tank", "big_tank")

    # Windings of thick wire around a ceramic core. The glow has only the windings, and gets its colour from the heat.
    img, glow = noise(16, (92, 84, 80), 0.05, 112), Image.new("RGBA", (16, 16))
    d, g = ImageDraw.Draw(img), ImageDraw.Draw(glow)
    for y in (1, 5, 9, 13):
        d.rectangle((0, y, 15, y + 1), (166, 96, 66))
        d.line([(0, y + 2), (15, y + 2)], (52, 46, 44))
        d.line([(0, y), (15, y)], (204, 128, 88))
        g.line([(0, y), (15, y)], (255, 255, 255))
        g.line([(0, y + 1), (15, y + 1)], (255, 210, 170))
    save(img, "block/heating_coil")
    save(glow, "block/heating_coil_glow")
    top = noise(16, (92, 84, 80), 0.05, 113)
    d = ImageDraw.Draw(top)
    d.rectangle((1, 1, 14, 14), None, (166, 96, 66))
    d.rectangle((5, 5, 10, 10), (40, 36, 36), (120, 110, 104))
    save(top, "block/heating_coil_top")
    model("block/heating_coil", {"side": "heating_coil", "top": "heating_coil_top"}, [box((1, 0, 1), (15, 16, 15), {"up": "top", "down": "top", "*": "side"})])

    # A plate with holes and caps, through which the vapour rises.
    img = noise(16, (150, 156, 164), 0.04, 114)
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, 15, 15), None, (108, 114, 124))
    for x in range(2, 15, 4):
        for y in range(2, 15, 4):
            d.rectangle((x, y, x + 1, y + 1), (52, 56, 64))
    save(img, "block/distillation_tray")
    save(noise(16, bronze, 0.05, 115), "block/tray_cap")
    caps = [box((x, 6, z), (x + 3, 9, z + 3), "cap") for x in (3, 10) for z in (3, 10)]
    model("block/distillation_tray", {"tray": "distillation_tray", "cap": "tray_cap"}, [box((0, 3, 0), (16, 6, 16), "tray"), *caps])

    img = noise(16, (176, 182, 190), 0.03, 116)
    d = ImageDraw.Draw(img)
    for x, f in ((0, 0.7), (4, 1.12), (11, 0.9), (15, 0.7)):
        d.line([(x, 0), (x, 15)], shade((176, 182, 190), f))
    d.line([(0, 0), (15, 0)], (110, 116, 126))
    save(img, "block/turbine_shaft")
    model("block/turbine_shaft", {"shaft": "turbine_shaft"}, [box((4, 4, 0), (12, 12, 16), "shaft"), box((3, 3, 2), (13, 13, 5), "shaft"), box((3, 3, 11), (13, 13, 14), "shaft")])

    img = noise(16, (196, 204, 214), 0.03, 117)
    d = ImageDraw.Draw(img)
    d.line([(0, 0), (0, 15)], (236, 242, 248))
    d.line([(1, 0), (1, 15)], (220, 228, 236))
    d.line([(15, 0), (15, 15)], (120, 128, 140))
    d.rectangle((0, 14, 15, 15), (128, 134, 144))
    save(img, "block/turbine_blade")
    fan = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(fan)
    for i in range(8):
        t = math.pi * i / 4 + 0.2
        c, s2, c2, s3 = math.cos(t), math.sin(t), math.cos(t + 0.5), math.sin(t + 0.5)
        d.polygon([(7.5 + 2 * c, 7.5 + 2 * s2), (7.5 + 7.5 * c, 7.5 + 7.5 * s2), (7.5 + 7.5 * c2, 7.5 + 7.5 * s3)], (196, 204, 214), (120, 128, 140))
    d.ellipse((5, 5, 10, 10), bronze, shade(bronze, 0.6))
    save(fan, "block/turbine_fan")
    model("block/turbine_blade", {"fan": "turbine_fan"}, [box((0, 0, 7), (16, 16, 9), "fan", faces=("north", "south"))])
    for name in ("heating_coil", "distillation_tray", "turbine_shaft", "turbine_blade"):
        variants(name, {"": name})
        item_model(name, name)

    save(Image.new("RGBA", (16, 16), (255, 255, 255, 255)), "block/glow")
    frames, turn = 16, 2 * math.pi
    img = Image.new("RGBA", (16, 16 * frames))
    for t in range(frames):
        for y in range(16):
            for x in range(16):
                a, b, c = x / 16 * turn, y / 16 * turn, t / frames * turn
                v = 0.5 + 0.22 * (math.sin(a + 1.8 * math.sin(b + c)) + math.sin(2 * b + a - c) * 0.8 + math.sin(2 * a - b + 2 * c) * 0.5)
                v = max(0, min(1, v))
                img.putpixel((x, y + 16 * t), (round(226 + 29 * v), round(84 + 140 * v), round(20 + 90 * v * v), 255))
    save(img, "block/molten_metal")
    write(ASSETS / "textures/block/molten_metal.png.mcmeta", {"animation": {"frametime": 5, "interpolate": True}})


def nuclear():
    dark, light, steel = (50, 52, 62), (128, 134, 150), (112, 118, 132)

    # Thick blocks with a sunken square in each.
    plate = noise(16, dark, 0.05, 120)
    d = ImageDraw.Draw(plate)
    d.rectangle((3, 3, 12, 12), None, shade(dark, 0.55))
    d.line([(3, 13), (13, 13)], shade(dark, 1.35))
    d.line([(13, 3), (13, 13)], shade(dark, 1.25))
    d.line([(0, 15), (15, 15)], shade(dark, 0.7))
    d.line([(15, 0), (15, 15)], shade(dark, 0.74))
    d.line([(0, 0), (14, 0)], shade(dark, 1.25))
    d.line([(0, 0), (0, 14)], shade(dark, 1.15))
    hull("reactor_casing", plate, (light, shade(light, 0.72)), (74, 78, 90))

    # Smooth and pale, with the marks of the boards it was cast in.
    pale = (176, 174, 168)
    plate = noise(16, pale, 0.03, 121)
    d = ImageDraw.Draw(plate)
    d.line([(0, 15), (15, 15)], shade(pale, 0.88))
    d.line([(0, 7), (15, 7)], shade(pale, 0.95))
    for x, y in ((3, 3), (12, 3), (3, 11), (12, 11)):
        d.point((x, y), shade(pale, 0.8))
    hull("concrete_casing", plate, (shade(pale, 0.93),), pale)

    def trefoil(img, d, lit):
        c = (124, 238, 96) if lit else (226, 190, 60)
        rows = ["##....##", "###..###", ".##..##.", "...##...", "...##...", "........", "..####..", ".######."]
        for y, row in enumerate(rows):
            for x, p in enumerate(row):
                if p == "#":
                    img.putpixel((x + 4, y + 4), c + (255,))

    def chimney(img, d, lit):
        for y in range(6, 12):
            w = (2, 2, 2, 2, 3, 3)[y - 6]
            d.line([(8 - w, y), (7 + w, y)], (190, 188, 182) if y < 11 else (140, 138, 132))
        c = (240, 246, 250) if lit else (84, 92, 102)
        d.rectangle((6, 4, 8, 5), c)
        d.line([(8, 4), (10, 4)], c)

    control("nuclear_reactor", "reactor_casing", (226, 190, 60), trefoil)
    control("cooling_tower", "concrete_casing", steel, chimney)

    # Four bundles of fuel between two plates, with a gap in the middle for the rod.
    img = noise(16, (58, 78, 98), 0.05, 122)
    d = ImageDraw.Draw(img)
    for x in range(0, 16, 2):
        d.line([(x, 0), (x, 15)], (38, 54, 72))
    save(img, "block/fuel_channel")
    glow = Image.new("RGBA", (16, 16), (232, 232, 232, 255))
    d = ImageDraw.Draw(glow)
    for x in range(0, 16, 2):
        d.line([(x, 0), (x, 15)], (255, 255, 255))
    d.line([(0, 0), (15, 0)], (150, 150, 150))
    d.line([(0, 15), (15, 15)], (150, 150, 150))
    save(glow, "block/fuel_channel_glow")
    img = noise(16, (86, 96, 116), 0.05, 123)
    d = ImageDraw.Draw(img)
    d.rectangle((1, 1, 14, 14), None, (118, 130, 152))
    d.rectangle((6, 6, 9, 9), (0, 0, 0, 0), (48, 54, 68))
    d.rectangle((7, 7, 8, 8), (0, 0, 0, 0))
    save(img, "block/fuel_channel_plate")
    bundles = [box((x, 0, z), (x + 4, 16, z + 4), "fuel") for x in (2, 10) for z in (2, 10)]
    model("block/fuel_channel", {"fuel": "fuel_channel", "plate": "fuel_channel_plate"}, [*bundles, box((1, 0, 1), (15, 0.8, 15), "plate"), box((1, 15.2, 1), (15, 16, 15), "plate")])

    img = noise(16, (46, 48, 56), 0.05, 124)
    d = ImageDraw.Draw(img)
    for x, f in ((0, 1.5), (5, 1.25), (10, 1.25), (15, 0.7)):
        d.line([(x, 0), (x, 15)], shade((46, 48, 56), f))
    d.line([(0, 15), (15, 15)], (96, 100, 112))
    save(img, "block/control_rod_bar")
    save(panel((156, 62, 46), 125), "block/control_rod")
    save(panel((74, 78, 90), 126), "block/control_rod_drive")
    model("block/control_rod", {"cap": "control_rod", "drive": "control_rod_drive"}, [
        box((2, 13, 2), (14, 16, 14), "drive"), box((3.5, 5, 3.5), (12.5, 13, 12.5), "cap"), box((5, 0, 5), (11, 5, 11), "drive")])
    model("block/control_rod_item", {"cap": "control_rod", "drive": "control_rod_drive", "bar": "control_rod_bar"}, [
        box((2, 21, 2), (14, 24, 14), "drive"), box((3.5, 13, 3.5), (12.5, 21, 12.5), "cap"), box((6, -8, 6), (10, 13, 10), "bar")])
    variants("control_rod", {"": "control_rod"})
    item_model("control_rod", "control_rod_item", display={"gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.42, 0.42, 0.42]}})

    # Slats that spread the water. Air rises between them.
    c = (112, 146, 140)
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    for i in range(0, 16, 4):
        d.rectangle((i, 0, i + 1, 15), c)
        d.line([(i + 1, 0), (i + 1, 15)], shade(c, 0.7))
        d.rectangle((0, i + 2, 15, i + 2), shade(c, 1.15))
    save(img, "block/cooling_fins")
    save(noise(16, shade(c, 0.85), 0.05, 127), "block/cooling_fins_side")
    slats = [box((0, y, 0), (16, y + 1, 16), {"up": "top", "down": "top", "*": "side"}) for y in (2, 7, 12)]
    model("block/cooling_fins", {"top": "cooling_fins", "side": "cooling_fins_side"}, slats + [box((7, 0, 7), (9, 16, 9), "side")])
    variants("fuel_channel", {"active=false": "fuel_channel", "active=true": "fuel_channel"})
    variants("cooling_fins", {"": "cooling_fins"})
    for part in ("fuel_channel", "cooling_fins"):
        item_model(part, part)

    # Heat pipes: dark steel with copper ribs, which glow when the pipe is hot enough to make steam.
    for suffix, rib, body in (("", (176, 98, 62), (84, 78, 80)), ("_hot", (255, 150, 62), (150, 70, 48))):
        img = noise(16, body, 0.06, 128)
        d = ImageDraw.Draw(img)
        for y in range(1, 16, 3):
            d.line([(0, y), (15, y)], rib)
            d.line([(0, y + 1), (15, y + 1)], shade(rib, 0.66))
        save(img, f"block/heat_pipe{suffix}")
        tex = {"pipe": f"heat_pipe{suffix}", "collar": "heat_pipe_collar"}
        model(f"block/heat_pipe{suffix}", tex, [box((5, 5, 5), (11, 11, 11), "pipe"), box((4.5, 4.5, 4.5), (11.5, 6, 11.5), "collar"), box((4.5, 10, 4.5), (11.5, 11.5, 11.5), "collar")])
        model(f"block/heat_pipe_arm{suffix}", tex, [box((5, 5, 0), (11, 11, 5), "pipe"), box((4.5, 4.5, 0), (11.5, 11.5, 1), "collar")])
    save(panel((92, 88, 92), 129), "block/heat_pipe_collar")
    parts = []
    for hot, suffix in (("false", ""), ("true", "_hot")):
        parts.append({"when": {"active": hot}, "apply": ref(f"heat_pipe{suffix}")})
        for side, (x, y) in {"north": (0, 0), "east": (0, 90), "south": (0, 180), "west": (0, 270), "up": (270, 0), "down": (90, 0)}.items():
            parts.append({"when": {side: "true", "active": hot}, "apply": ref(f"heat_pipe_arm{suffix}", y, **({"x": x} if x else {}))})
    write(ASSETS / "blockstates/heat_pipe.json", {"multipart": parts})
    model("block/heat_pipe_item", {"pipe": "heat_pipe", "collar": "heat_pipe_collar"}, [box((5, 5, 0), (11, 11, 16), "pipe"), *(
        box((4.5, 4.5, z), (11.5, 11.5, z + 1.5), "collar") for z in (0, 14.5))])
    item_model("heat_pipe", "heat_pipe_item")

    k = (122, 104, 98)

    def heat(lit):
        img = panel(k, 130)
        d = ImageDraw.Draw(img)
        d.ellipse((3, 3, 12, 12), (70, 62, 62), (46, 42, 44))
        d.ellipse((5, 5, 10, 10), (255, 158, 66) if lit else (150, 84, 54), (176, 98, 62))
        return img

    def vents(lit):
        img = port(panel(k, 131), "hot_steam")
        for x in (2, 13):
            ImageDraw.Draw(img).line([(x, 4), (x, 11)], (255, 158, 66) if lit else (70, 62, 62))
        return img

    side = port(panel(k, 132), "water")
    sided("heat_exchanger", {"north": heat(False), "east": side, "south": side, "west": side, "down": heat(False), "up": vents(False)},
          {"north": heat(True), "down": heat(True), "up": vents(True)})

    e = (140, 150, 146)

    def drum(lit):
        img = panel(e, 133)
        d = ImageDraw.Draw(img)
        d.ellipse((2, 2, 13, 13), (40, 48, 46), (86, 94, 92))
        for i in range(3):
            t = 2 * math.pi * i / 3 + (0.7 if lit else 0.1)
            x, y = round(7.5 + 3.4 * math.cos(t)), round(7.5 + 3.4 * math.sin(t))
            d.rectangle((x - 1, y - 1, x + 1, y + 1), (134, 240, 88) if lit else (70, 108, 58))
        d.rectangle((7, 7, 8, 8), (196, 202, 204))
        return lamp(img, 13, 1, lit)

    top = panel(e, 134)
    ImageDraw.Draw(top).ellipse((3, 3, 12, 12), (92, 100, 98), (66, 72, 70))
    ImageDraw.Draw(top).ellipse((6, 6, 9, 9), (134, 206, 88), (66, 72, 70))
    cube("centrifuge", panel(e, 135), top, drum(False), drum(True))

    # Floors.
    def slab(color, seed, refined):
        img = noise(16, color, 0.02 if refined else 0.045, seed)
        d = ImageDraw.Draw(img)
        d.line([(0, 15), (15, 15)], shade(color, 0.82))
        d.line([(15, 0), (15, 15)], shade(color, 0.86))
        if refined:
            d.line([(0, 0), (14, 0)], shade(color, 1.12))
            d.line([(0, 0), (0, 14)], shade(color, 1.08))
        return img

    for name, color, refined in (("concrete", (142, 141, 137), False), ("refined_concrete", (108, 110, 116), True)):
        img = slab(color, 136, refined)
        save(img, f"block/{name}")
        for y in range(16):
            for x in range(16):
                p = img.getpixel((x, y))
                f = sum(p[:3]) / sum(color)
                img.putpixel((x, y), shade((216, 176, 52) if (x + y) // 4 % 2 else (44, 44, 48), f) + (255,))
        save(img, f"block/{name.replace('concrete', 'hazard_concrete')}")

    # The ground of the craters.
    img = noise(16, (92, 88, 86), 0.1, 137)
    rng = random.Random(138)
    for _ in range(14):
        img.putpixel((rng.randrange(16), rng.randrange(16)), (126, 121, 118, 255))
    save(img, "block/ash")
    img = noise(16, (70, 67, 68), 0.08, 139)
    d = ImageDraw.Draw(img)
    for x, y, n in ((1, 3, 5), (9, 2, 4), (4, 8, 6), (11, 10, 4), (1, 13, 4), (8, 14, 5)):
        d.line([(x, y), (x + n, y)], (48, 46, 48))
        d.line([(x, y + 1), (x + n - 1, y + 1)], (92, 88, 88))
    save(img, "block/ash_rock")
    for name in (*FLOORS, *GROUND):
        write(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}:block/{name}"}})
        write(ASSETS / f"blockstates/{name}.json", {"variants": {"": ref(name)}})
        item_model(name, name)

    # Clouds, soft at the edge.
    for i in range(4):
        rng, img = random.Random(140 + i), Image.new("RGBA", (32, 32))
        blobs = [(16 + rng.uniform(-6, 6), 16 + rng.uniform(-6, 6), rng.uniform(5, 9)) for _ in range(9)]
        for y in range(32):
            for x in range(32):
                v = sum(max(0, 1 - ((x - bx) ** 2 + (y - by) ** 2) / r ** 2) for bx, by, r in blobs)
                a = min(1, v) * min(1, max(0, (15.5 - math.hypot(x - 15.5, y - 15.5)) / 5))
                if a > 0.04:
                    k = round(232 + 23 * min(1, v / 3) - (y / 32) * 18)
                    img.putpixel((x, y), (k, k, min(255, k + 3), round(255 * a)))
        save(img, f"particle/plume_{i}")
    write(ASSETS / "particles/plume.json", {"textures": [f"{ID}:plume_{i}" for i in range(4)]})


def cards():
    signs = {"speed": ((86, 170, 240), ["#...#...", "##..##..", ".##..##.", "..##..##", ".##..##.", "##..##..", "#...#..."]),
             "efficiency": ((104, 206, 92), ["....##..", "...##...", "..##....", ".######.", "....##..", "...##...", "..##...."]),
             "productivity": ((246, 168, 56), ["...##...", "...##...", "...##...", "########", "...##...", "...##...", "...##..."])}
    for kind, (color, rows) in signs.items():
        img = Image.new("RGBA", (16, 16))
        d = ImageDraw.Draw(img)
        d.rectangle((1, 0, 14, 14), (26, 30, 36))
        d.rectangle((2, 1, 13, 13), (58, 64, 74))
        d.line((2, 1, 13, 1), (92, 100, 112))
        d.line((2, 1, 2, 13), (80, 88, 100))
        d.rectangle((3, 2, 12, 10), (34, 38, 46))
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c == "#":
                    img.putpixel((4 + x, 3 + y), color + (255,))
        # One light for each level.
        for i in range(3):
            d.rectangle((4 + i * 3, 12, 5 + i * 3, 12), color if i < 1 else (24, 26, 32))
        for x in range(3, 13, 2):
            d.point((x, 15), (232, 190, 84))
        save(img, f"item/{kind}_card")


def oil():
    c = (150, 152, 146)

    def tower(lit):
        img = panel(c, 70)
        d = ImageDraw.Draw(img)
        for x, y in ((3, 3), (9, 3), (3, 9), (9, 9)):
            d.ellipse((x, y, x + 3, y + 3), (84, 86, 90), (52, 52, 56))
        return fire(img, (6, 6, 9, 9), True) if lit else img

    sided("oil_refinery", {"north": port(panel(c, 71), "light_oil"), "east": port(panel(c, 72), "petroleum_gas"), "south": port(panel(c, 73), "crude_oil"),
                           "west": port(panel(c, 74), "heavy_oil"), "down": port(panel(c, 75), "water"), "up": tower(False)}, {"up": tower(True)})

    g = (104, 138, 128)

    def vats(lit):
        img = panel(g, 76)
        d = ImageDraw.Draw(img)
        for x, k in ((3, (150, 84, 190)), (9, (232, 210, 80))):
            k = k if lit else shade(k, 0.55)
            d.rectangle((x, 3, x + 3, 11), (58, 66, 70), (150, 156, 158))
            d.rectangle((x + 1, 6 if lit else 8, x + 2, 10), k)
        return lamp(img, 7, 13, lit)

    side = panel(g, 77)
    ImageDraw.Draw(side).line([(3, 11), (12, 11)], shade(g, 0.6))
    sided("chemical_plant", {"north": vats(False), "east": side, "south": port(panel(g, 78), "petroleum_gas"), "west": side,
                             "down": port(panel(g, 79), "water"), "up": port(panel(g, 80), None)}, {"north": vats(True)})

    e = (176, 182, 190)

    def coil(lit):
        img = panel(e, 81)
        d = ImageDraw.Draw(img)
        d.rectangle((3, 4, 12, 12), (40, 38, 40), (92, 96, 102))
        for y in (6, 8, 10):
            d.line([(5, y), (10, y)], (255, 142, 50) if lit else (112, 74, 60))
        return lamp(img, 7, 2, lit)

    top = panel(e, 82)
    ImageDraw.Draw(top).rectangle((4, 4, 11, 11), (92, 96, 102), (64, 66, 72))
    cube("electric_furnace", panel(e, 83), top, coil(False), coil(True))

    t = (168, 172, 176)
    img = panel(t, 84)
    d = ImageDraw.Draw(img)
    d.rectangle((6, 2, 9, 13), (44, 52, 60), (104, 108, 114))
    for y in (4, 7, 10):
        d.point((7, y), (150, 160, 168))
    save(port(img, None), "block/storage_tank")
    model("block/storage_tank", {"all": "storage_tank"}, [box((0, 0, 0), (16, 16, 16), "all")])
    variants("storage_tank", {"": "storage_tank"})
    item_model("storage_tank", "storage_tank")

    # The pipe comes from behind and goes down under a hood.
    model("block/underground_pipe", {"pipe": "pipe", "hood": "pipe_hood"}, [
        box((5, 5, 9), (11, 11, 16), "pipe"), box((4.5, 4.5, 14.5), (11.5, 11.5, 16), "pipe"), box((3.5, 0, 3), (12.5, 12, 10), "hood")])
    save(panel((112, 116, 124), 85), "block/pipe_hood")
    variants("underground_pipe", {"": "underground_pipe"})
    item_model("underground_pipe", "underground_pipe")

    j = (62, 104, 92)
    save(panel(j, 86), "block/pumpjack")
    save(port(panel(j, 87), "crude_oil"), "block/pumpjack_port")
    legs = [box((0, 0, 0), (16, 3, 16), "body"), box((4, 3, 4), (12, 12, 12), {"up": "body", "down": "body", "*": "port"}),
            box((3, 3, 7), (4, 20, 9), "arm"), box((12, 3, 7), (13, 20, 9), "arm"), box((3, 19, 7.5), (13, 20, 8.5), "arm"), box((6, 3, 0), (10, 5, 2), "arm")]
    legs += [box((5, 5, 0), (11, 11, 4), "pipe"), box((5, 5, 12), (11, 11, 16), "pipe"), box((0, 5, 5), (4, 11, 11), "pipe"), box((12, 5, 5), (16, 11, 11), "pipe")]
    model("block/pumpjack", {"body": "pumpjack", "port": "pumpjack_port", "arm": "arm", "pipe": "pipe"}, legs)
    variants("pumpjack", {"active=false": "pumpjack", "active=true": "pumpjack"})
    # The beam is drawn by the game, because it moves.
    model("block/pumpjack_item", {"body": "pumpjack", "port": "pumpjack_port", "arm": "arm", "pipe": "pipe"},
          legs + [box((7, 19, -1), (9, 21, 17), "arm"), box((6.5, 16, -2), (9.5, 22, 0), "arm")])
    item_model("pumpjack", "pumpjack_item", display={"gui": {"rotation": [30, 225, 0], "translation": [0, -1.5, 0], "scale": [0.5, 0.5, 0.5]}})

    soil = noise(16, (58, 50, 44), 0.14, 88)
    d, rng = ImageDraw.Draw(soil), random.Random(89)
    for _ in range(7):
        x, y = rng.randrange(0, 13), rng.randrange(0, 13)
        d.ellipse((x, y, x + 3, y + 2), (30, 27, 28))
    save(soil, "block/oily_ground")
    seep = noise(16, (40, 35, 34), 0.12, 90)
    d = ImageDraw.Draw(seep)
    d.ellipse((1, 1, 14, 14), (18, 16, 20), (28, 25, 28))
    d.arc((3, 3, 12, 12), 190, 260, (84, 78, 112))
    d.arc((5, 5, 11, 11), 20, 90, (70, 96, 104))
    d.point((6, 5), (150, 146, 170))
    save(seep, "block/oil_seep")
    for name in ("oily_ground", "oil_seep"):
        write(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}:block/{name}"}})
        write(ASSETS / f"blockstates/{name}.json", {"variants": {"": ref(name)}})
        item_model(name, name)

    for i, (kind, (_, k)) in enumerate(FLUIDS.items()):
        img = Image.new("RGBA", (16, 16))
        d = ImageDraw.Draw(img)
        d.polygon([(8, 1), (12, 8), (12, 11), (10, 14), (5, 14), (3, 11), (3, 8), (7, 1)], k, shade(k, 0.55) if kind != "crude_oil" else (92, 86, 100))
        d.line([(6, 7), (5, 10)], tuple(min(255, v + 70) for v in k))
        save(img, f"gui/fluid/{kind}_drop")
        img = noise(16, k, 0.05, 91 + i)
        ImageDraw.Draw(img).line([(0, 0), (15, 0)], tuple(min(255, v + 40) for v in k))
        save(img, f"gui/fluid/{kind}_fill")


def pipe_fluid():
    """The surface of our fluids in the tanks of other mods, in grey, so that each fluid can have its colour."""
    frames, turn = 16, 2 * math.pi
    img = Image.new("RGBA", (16, 16 * frames))
    for t in range(frames):
        for y in range(16):
            for x in range(16):
                a, b, c = x / 16 * turn, y / 16 * turn, t / frames * turn
                v = math.sin(a + 1.6 * math.sin(b + c)) + math.sin(2 * b - a + c) * 0.6 + math.sin(a + b - 2 * c) * 0.5
                k = round(214 + 18 * v)
                img.putpixel((x, y + 16 * t), (k, k, k, 255))
    save(img, "block/pipe_fluid")
    write(ASSETS / "textures/block/pipe_fluid.png.mcmeta", {"animation": {"frametime": 4, "interpolate": True}})


def pipes():
    img = noise(16, (128, 130, 136), 0.05, 28)
    d = ImageDraw.Draw(img)
    d.line([(0, 5), (15, 5)], (166, 168, 174))
    d.line([(0, 10), (15, 10)], (86, 88, 94))
    save(img, "block/pipe")
    core = box((5, 5, 5), (11, 11, 11), "pipe")
    model("block/pipe", {"pipe": "pipe"}, [core])
    model("block/pipe_arm", {"pipe": "pipe"}, [box((5, 5, 0), (11, 11, 5), "pipe"), box((4.5, 4.5, 0), (11.5, 11.5, 1.5), "pipe")])
    parts = [{"apply": ref("pipe")}]
    for side, (x, y) in {"north": (0, 0), "east": (0, 90), "south": (0, 180), "west": (0, 270), "up": (270, 0), "down": (90, 0)}.items():
        parts.append({"when": {side: "true"}, "apply": ref("pipe_arm", y, **({"x": x} if x else {}))})
    write(ASSETS / "blockstates/pipe.json", {"multipart": parts})
    model("block/pipe_item", {"pipe": "pipe"}, [box((5, 5, 0), (11, 11, 16), "pipe")])
    item_model("pipe", "pipe_item")


def poles():
    for name, c, arm in (("small_pole", (134, 96, 58), 5), ("medium_pole", (134, 140, 150), 7)):
        save(noise(16, c, 0.07, 29), f"block/{name}")
        model(f"block/{name}", {"pole": name, "tip": "arm"}, [
            box((7, 0, 7), (9, 16, 9), "pole"), box((8 - arm, 12, 7.2), (8 + arm, 13.5, 8.8), "pole"),
            box((8 - arm, 13.5, 7.5), (9 - arm, 15, 8.5), "tip"), box((7 + arm, 13.5, 7.5), (8 + arm, 15, 8.5), "tip")])
        variants(name, {"": name})
        item_model(name, name)


def coupler():
    """Blue arrows point inwards while it takes power in, orange ones outwards while it gives power away."""
    shell = (104, 108, 118)
    takes = ["..######..", "...####...", "#...##...#", "##......##", "###.cc.###"]
    gives = ["....##....", "...####...", "..######..", ".#......#.", "###.cc.###"]
    for suffix, glow, rows in (("", (92, 176, 236), takes), ("_out", (244, 150, 52), gives)):
        img = panel(shell, 60)
        d = ImageDraw.Draw(img)
        d.rectangle((2, 2, 13, 13), (30, 32, 38), shade(shell, 0.6))
        for y, row in enumerate(rows + rows[::-1]):
            for x, c in enumerate(row):
                if c != ".":
                    img.putpixel((x + 3, y + 3), (glow if c == "#" else METAL["copper"]) + (255,))
        save(img, f"block/power_coupler{suffix}")
        model(f"block/power_coupler{suffix}", {"all": f"power_coupler{suffix}", "core": "power_coupler_core"},
              [box((1, 1, 1), (15, 15, 15), "all"), box((5, 0, 5), (11, 16, 11), "core"), box((0, 5, 5), (16, 11, 11), "core"), box((5, 5, 0), (11, 11, 16), "core")])
    img = noise(16, METAL["copper"], 0.06, 61)
    d = ImageDraw.Draw(img)
    for y in range(1, 16, 3):
        d.line([(0, y), (15, y)], shade(METAL["copper"], 0.7))
    save(img, "block/power_coupler_core")
    variants("power_coupler", {"exit=false": "power_coupler", "exit=true": "power_coupler_out"})
    item_model("power_coupler", "power_coupler")


def defence():
    c = (120, 124, 112)
    save(panel(c, 50), "block/gun_turret")
    top = panel(shade(c, 0.85), 51)
    ImageDraw.Draw(top).ellipse((3, 3, 12, 12), (70, 72, 70), (48, 48, 48))
    save(top, "block/gun_turret_top")
    save(noise(16, (255, 226, 120), 0.03, 52), "block/tracer")
    base = [box((2, 0, 2), (14, 5, 14), {"up": "top", "*": "base"}), box((5, 5, 5), (11, 9, 11), {"up": "top", "*": "base"})]
    # The barrels are drawn by the game, because they turn.
    model("block/gun_turret", {"base": "gun_turret", "top": "gun_turret_top"}, base)
    variants("gun_turret", {"": "gun_turret"})
    model("block/gun_turret_item", {"base": "gun_turret", "top": "gun_turret_top", "arm": "arm"}, base + [
        box((5, 9, 3), (11, 14, 12), "arm"), box((5.5, 11, -5), (7, 12.5, 3), "arm"), box((9, 11, -5), (10.5, 12.5, 3), "arm")])
    item_model("gun_turret", "gun_turret_item")

    img = bricks((150, 146, 140), 53)
    d = ImageDraw.Draw(img)
    for y in (0, 14):
        d.rectangle((0, y, 15, y + 1), (98, 102, 108))
    save(img, "block/wall")
    model("block/wall", {"all": "wall"}, [box((0, 0, 0), (16, 16, 16), "all")])
    variants("wall", {"": "wall"})
    item_model("wall", "wall")


def nests():
    crust = noise(16, (104, 62, 58), 0.12, 54)
    d, rng = ImageDraw.Draw(crust), random.Random(55)
    for _ in range(6):
        x, y = rng.randrange(1, 13), rng.randrange(1, 13)
        d.ellipse((x, y, x + 3, y + 2), (134, 78, 66), (76, 42, 44))
    save(crust, "block/nest_crust")
    heart = noise(16, (92, 46, 60), 0.12, 56)
    d = ImageDraw.Draw(heart)
    d.ellipse((2, 2, 13, 13), (150, 52, 92), (60, 26, 40))
    d.ellipse((5, 5, 10, 10), (240, 110, 170), (200, 74, 130))
    d.point((6, 6), (255, 200, 226))
    save(heart, "block/nest")
    for name in ("nest", "nest_crust"):
        write(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}:block/{name}"}})
        write(ASSETS / f"blockstates/{name}.json", {"variants": {"": ref(name)}})
        item_model(name, name)


def skin(size, seed, spot):
    """An empty picture for an enemy, and the brush for it."""
    rng = random.Random(seed)
    img = Image.new("RGBA", size)

    def part(u, v, w, h, l, color, spots, rings=0):
        """Paints the faces of a box of w by h by l in the layout of entity textures."""
        for x0, y0, x1, y1, light in ((u + l, v, u + l + w, v + l, 1.12), (u + l + w, v, u + l + 2 * w, v + l, 0.6),
                                      (u, v + l, u + 2 * l + 2 * w, v + l + h, 0.85)):
            for y in range(y0, y1):
                for x in range(x0, x1):
                    dark = 0.72 if rings and y >= v + l and (y - v - l) % rings == rings - 1 else 1
                    img.putpixel((x, y), shade(color, light * dark * rng.uniform(0.9, 1.08)) + (255,))
        for _ in range(spots):
            x, y = rng.randrange(u + l, u + l + w - 1), rng.randrange(v, v + l - 1)
            ImageDraw.Draw(img).rectangle((x, y, x + 1, y + 1), spot)

    return img, part


def spitters_and_worms():
    acid, bone, flesh = (190, 222, 52), (226, 214, 184), (150, 60, 66)
    for i, (kind, (shell, spot)) in enumerate(SKITTERS.items()):
        img, part = skin((64, 32), 160 + i, spot)
        d = ImageDraw.Draw(img)
        part(0, 0, 7, 4, 8, shell, 4)
        part(0, 12, 8, 7, 8, shade(shell, 1.1), 3)
        # The acid shines through the sac.
        for x, y in ((9, 13), (13, 16), (10, 17), (2, 22), (5, 24), (18, 23), (21, 21), (26, 22), (29, 24), (11, 23)):
            d.rectangle((x, y, x + 1, y + 1), acid, None)
            d.point((x, y), (232, 250, 130))
        part(32, 0, 3, 8, 3, shade(shell, 0.85), 0, 3)
        part(32, 12, 5, 3, 6, shade(shell, 0.8), 0)
        part(44, 0, 2, 2, 3, shade(acid, 0.7), 0)
        d.rectangle((47, 3, 48, 4), (54, 66, 16))
        part(32, 24, 8, 1, 1, shade(spot, 0.9), 0)
        for x in (38, 42):
            d.point((x, 18), (255, 206, 70))
            d.point((x, 19), (255, 206, 70))
        save(img, f"entity/{kind}_spitter")

        img, part = skin((128, 64), 170 + i, spot)
        d = ImageDraw.Draw(img)
        part(0, 0, 14, 2, 14, (96, 72, 54), 9)
        skin_color = tuple((a * 2 + b) // 3 for a, b in zip(shell, (206, 160, 140)))
        part(0, 16, 10, 11, 10, shade(skin_color, 0.85), 0, 4)
        part(56, 0, 9, 10, 9, shade(skin_color, 0.95), 0, 4)
        part(92, 0, 8, 9, 8, skin_color, 0, 4)
        part(40, 20, 10, 7, 10, shell, 8)
        # The open mouth with acid in it, and eyes on both sides.
        d.rectangle((51, 31, 58, 35), flesh, (70, 24, 30))
        d.rectangle((53, 32, 56, 34), acid)
        for x in (46, 48, 61, 63):
            d.rectangle((x, 31, x, 32), (255, 206, 70))
        part(80, 20, 2, 2, 5, bone, 0)
        save(img, f"entity/{kind}_worm")
    save(noise(16, acid, 0.16, 180), "entity/acid")
    for enemy in ENEMIES:
        write(ASSETS / f"models/item/{enemy}_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})


def skitters():
    for i, (kind, (shell, spot)) in enumerate(SKITTERS.items()):
        img, part = skin((64, 32), 60 + i, spot)

        part(0, 0, 9, 5, 11, shell, 7)
        part(0, 16, 7, 2, 7, shade(shell, 1.12), 4)
        part(40, 0, 6, 4, 4, shade(shell, 0.8), 0)
        part(40, 8, 1, 1, 4, (226, 214, 184), 0)
        part(28, 16, 8, 1, 1, shade(spot, 0.9), 0)
        for x in (44, 48):  # eyes on the front of the head
            ImageDraw.Draw(img).rectangle((x, 5, x + 1, 6), (255, 206, 70))
        save(img, f"entity/{kind}_skitter")


def deposits():
    for i, (kind, _) in enumerate(DEPOSITS.items()):
        img = noise(16, (124, 122, 118) if kind != "stone" else (150, 140, 120), 0.07, 30 + i)
        rng, d, c = random.Random(40 + i), ImageDraw.Draw(img), METAL[kind] if kind != "iron" else (172, 152, 146)
        for _ in range(9):
            x, y = rng.randrange(0, 14), rng.randrange(0, 14)
            d.rectangle((x, y, x + 2, y + 1), shade(c, 0.85))
            d.point((x, y), shade(c, 1.25))
            d.point((x + 1, y + 2), shade(c, 0.65))
        name = f"{kind}_deposit"
        save(img, f"block/{name}")
        write(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}:block/{name}"}})
        write(ASSETS / f"blockstates/{name}.json", {"variants": {"": ref(name)}})
        item_model(name, name)


# ---- Items ----

def draw_gear(d, cx, cy, outer, inner, hole, color, back):
    for i in range(8):
        t = math.pi * i / 4
        x, y = cx - 0.5 + outer * math.cos(t), cy - 0.5 + outer * math.sin(t)
        d.rectangle((round(x) - 1, round(y) - 1, round(x), round(y)), shade(color, 0.85))
    d.ellipse((cx - inner - 0.5, cy - inner - 0.5, cx + inner - 0.5, cy + inner - 0.5), color, shade(color, 0.7))
    d.ellipse((cx - hole - 0.5, cy - hole - 0.5, cx + hole - 0.5, cy + hole - 0.5), back, shade(color, 0.6))


def items():
    def blank():
        img = Image.new("RGBA", (16, 16))
        return img, ImageDraw.Draw(img)

    for metal in ("iron", "copper", "tin", "bronze", "steel"):
        img, d = blank()
        c = METAL[metal]
        d.polygon([(1, 9), (9, 3), (14, 6), (6, 12)], c, shade(c, 0.6))
        d.line([(2, 9), (9, 4)], shade(c, 1.3))
        d.line([(1, 10), (6, 13), (14, 7)], shade(c, 0.5))
        d.line([(5, 9), (9, 6)], shade(c, 1.15))
        save(img, f"item/{metal}_plate")
    img, d = blank()
    c = METAL["tin"]
    d.polygon([(3, 6), (7, 3), (12, 5), (13, 10), (8, 13), (3, 11)], shade(c, 0.85), shade(c, 0.5))
    for x, y in ((6, 5), (9, 7), (5, 9), (10, 10)):
        d.rectangle((x, y, x + 1, y), shade(c, 1.2))
    save(img, "item/raw_tin")
    img, d = blank()
    c = (178, 160, 130)
    for x, y in ((2, 9), (8, 9), (5, 5)):
        d.rectangle((x, y, x + 5, y + 3), c, shade(c, 0.6))
        d.line([(x + 1, y), (x + 4, y)], shade(c, 1.2))
    save(img, "item/stone_brick")
    img, d = blank()
    draw_gear(d, 8, 8, 6, 5, 2, METAL["iron"], (0, 0, 0, 0))
    save(img, "item/iron_gear")
    img, d = blank()
    c = METAL["iron"]
    for o in (0, 4):
        d.line([(2 + o, 12), (10 + o, 3)], c, 2)
        d.line([(2 + o, 13), (10 + o, 4)], shade(c, 0.6))
    save(img, "item/iron_stick")
    img, d = blank()
    c = METAL["copper"]
    for r in (6, 4):
        d.ellipse((8 - r, 8 - r, 7 + r, 7 + r), None, c if r == 6 else shade(c, 0.8))
    d.line([(12, 12), (14, 14)], c)
    save(img, "item/copper_cable")
    img, d = blank()
    d.rectangle((2, 3, 13, 12), (62, 142, 66), (36, 88, 42))
    d.rectangle((6, 6, 9, 9), (44, 44, 50), (24, 24, 28))
    for x in (4, 11):
        d.line([(x, 5), (x, 10)], METAL["copper"])
    d.line([(4, 5), (6, 7)], (214, 190, 80))
    d.line([(9, 8), (11, 10)], (214, 190, 80))
    save(img, "item/circuit")
    for kind, c in (("red", (206, 62, 56)), ("green", (72, 176, 82)), ("blue", (66, 128, 214))):
        img, d = blank()
        d.rectangle((6, 2, 9, 3), (150, 110, 74))
        d.rectangle((6, 4, 9, 6), (196, 212, 222))
        d.polygon([(6, 7), (9, 7), (13, 13), (2, 13)], c, shade(c, 0.6))
        d.line([(6, 9), (5, 11)], shade(c, 1.4))
        d.point((9, 11), shade(c, 1.4))
        save(img, f"item/{kind}_science")
    img, d = blank()
    d.rectangle((1, 2, 14, 13), (44, 92, 168), (24, 54, 108))
    for v in (5, 8, 11):
        d.line([(2, v - 1), (13, v - 1)], (62, 112, 190))
        d.line([(v, 3), (v, 12)], (62, 112, 190))
    d.rectangle((4, 5, 8, 9), None, (226, 236, 250))
    d.line([(8, 7), (11, 7)], (226, 236, 250))
    d.point((11, 10), (226, 236, 250))
    save(img, "item/blueprint")
    for name, tip in (("magazine", (206, 160, 74)), ("piercing_magazine", (190, 70, 60)), ("uranium_magazine", (120, 222, 70))):
        img, d = blank()
        d.rectangle((4, 5, 11, 14), (86, 92, 88), (48, 52, 50))
        d.line([(5, 6), (5, 13)], (124, 130, 126))
        for x in (5, 7, 9):
            d.line([(x, 2), (x, 5)], tip)
            d.point((x, 2), shade(tip, 1.3))
        d.rectangle((6, 9, 10, 11), tip)
        save(img, f"item/{name}")
    img, d = blank()
    d.rectangle((2, 5, 13, 13), (176, 58, 50), (104, 32, 30))
    d.rectangle((6, 3, 9, 5), None, (70, 70, 74))
    d.rectangle((7, 7, 8, 11), (236, 236, 232))
    d.rectangle((5, 9, 10, 9), (236, 236, 232))
    save(img, "item/repair_kit")
    img, d = blank()
    d.rectangle((3, 1, 12, 14), (92, 98, 104), (52, 56, 60))
    d.rectangle((5, 3, 10, 8), (30, 44, 36), (20, 26, 24))
    d.rectangle((7, 5, 8, 6), (226, 90, 60))
    d.point((6, 7), (150, 130, 60))
    d.point((9, 4), (150, 130, 60))
    for x in (5, 8):
        d.rectangle((x, 11, x + 1, 12), (206, 176, 80))
    save(img, "item/pollution_meter")
    img, d = blank()
    for x, y in ((2, 8), (6, 4)):
        d.polygon([(x, y + 2), (x + 6, y - 1), (x + 8, y), (x + 8, y + 3), (x + 2, y + 6), (x, y + 5)], (232, 232, 226), (150, 150, 146))
        d.line([(x + 1, y + 2), (x + 6, y)], (255, 255, 255))
    save(img, "item/plastic")
    img, d = blank()
    k = (228, 206, 66)
    d.polygon([(2, 12), (5, 6), (9, 4), (13, 9), (14, 13), (8, 14)], k, shade(k, 0.6))
    for x, y in ((6, 8), (9, 7), (11, 11), (5, 11)):
        d.rectangle((x, y, x + 1, y), shade(k, 1.25))
    save(img, "item/sulfur")
    img, d = blank()
    d.rectangle((3, 4, 12, 13), (52, 46, 48), (26, 22, 24))
    d.line([(4, 4), (11, 4)], (92, 84, 86))
    d.rectangle((6, 7, 9, 10), (196, 96, 44), (120, 56, 30))
    save(img, "item/solid_fuel")
    img, d = blank()
    d.rectangle((2, 3, 13, 12), (176, 48, 44), (106, 26, 28))
    for x in (4, 9):
        d.rectangle((x, 5, x + 2, 8), (44, 44, 50), (24, 24, 28))
    d.line([(4, 10), (11, 10)], (214, 190, 80))
    for x in (3, 7, 12):
        d.point((x, 11), (232, 232, 226))
    save(img, "item/advanced_circuit")
    img, d = blank()
    d.rectangle((3, 6, 12, 13), METAL["steel"], shade(METAL["steel"], 0.55))
    for x in (4, 7, 10):
        d.rectangle((x, 2, x + 1, 6), (150, 156, 164), (96, 100, 108))
    draw_gear(d, 8, 10, 3, 2, 0.6, METAL["bronze"], (50, 40, 30))
    save(img, "item/engine_unit")
    c = METAL["uranium"]
    img, d = blank()
    d.polygon([(2, 7), (6, 3), (11, 4), (14, 9), (11, 13), (4, 13)], (86, 92, 78), (52, 56, 48))
    for x, y in ((5, 5), (9, 6), (4, 9), (8, 10), (11, 9)):
        d.rectangle((x, y, x + 1, y + 1), c)
        d.point((x, y), shade(c, 1.35))
    save(img, "item/raw_uranium")
    for name, k in (("uranium_235", (142, 244, 82)), ("uranium_238", (62, 104, 58))):
        img, d = blank()
        for x, y in ((2, 9), (8, 9), (5, 4)):
            d.rectangle((x, y, x + 5, y + 4), k, shade(k, 0.55))
            d.line([(x + 1, y + 1), (x + 3, y + 1)], tuple(min(255, v + 60) for v in k))
        save(img, f"item/{name}")
    for name, k in (("fuel_cell", (142, 244, 82)), ("used_fuel_cell", (74, 82, 70))):
        img, d = blank()
        d.rectangle((4, 1, 11, 14), (132, 138, 148), (72, 76, 86))
        d.line([(5, 2), (5, 13)], (178, 184, 194))
        d.rectangle((6, 4, 9, 11), k, shade(k, 0.5))
        for y in (6, 9):
            d.line([(6, y), (9, y)], shade(k, 0.6))
        save(img, f"item/{name}")
    for name in ITEMS:
        item_model(name)


def arsenal():
    """Guns as small models with the barrel to the north, and pictures of what goes into them."""
    save(noise(16, (74, 78, 86), 0.07, 190), "item/gun_metal")
    save(noise(16, (42, 44, 50), 0.07, 191), "item/gun_dark")
    save(noise(16, (134, 90, 54), 0.12, 192), "item/gun_wood")
    save(noise(16, (92, 104, 66), 0.06, 193), "item/gun_green")
    save(noise(16, (196, 70, 44), 0.06, 194), "item/gun_red")
    save(noise(16, (222, 176, 66), 0.06, 195), "item/gun_brass")

    def shape(name, elements, scale=1.0, back=0.0):
        textures = {k: f"{ID}:item/gun_{k}" for k in ("metal", "dark", "wood", "green", "red", "brass")}
        s = scale
        write(ASSETS / f"models/item/{name}.json", {
            "gui_light": "side", "textures": textures | {"particle": textures["metal"]}, "elements": elements, "display": {
                "gui": {"rotation": [20, -120, 0], "translation": [0, 0, 0], "scale": [0.78 * s] * 3},
                "ground": {"translation": [0, 2, 0], "scale": [0.5 * s] * 3},
                "fixed": {"rotation": [0, 90, 0], "scale": [0.8 * s] * 3},
                "firstperson_righthand": {"rotation": [0, 2, 0], "translation": [0.5, 3.2, 1 + back], "scale": [0.8] * 3},
                "firstperson_lefthand": {"rotation": [0, -2, 0], "translation": [0.5, 3.2, 1 + back], "scale": [0.8] * 3},
                "thirdperson_righthand": {"translation": [0, 1.5, -2 + back], "scale": [0.8] * 3},
                "thirdperson_lefthand": {"translation": [0, 1.5, -2 + back], "scale": [0.8] * 3}}})

    grip = {"rotation": {"origin": [8, 7, 11], "axis": "x", "angle": -22.5}}
    shape("pistol", [
        box((7, 8, 3), (9, 10.5, 12), "metal"), box((7.4, 8.6, 2), (8.6, 9.8, 3), "dark"), box((7.2, 7, 5), (8.8, 8, 12), "dark"),
        box((7.1, 2.5, 9.5), (8.9, 8, 12), "wood", **grip), box((7.6, 5.4, 7.2), (8.4, 5.9, 9.8), "dark"), box((7.6, 5.9, 7.2), (8.4, 7, 7.7), "dark"),
        box((7.7, 10.5, 3.3), (8.3, 11, 3.9), "dark"), box((7.7, 10.5, 11), (8.3, 11, 11.6), "dark")], 1.25)
    shape("submachine_gun", [
        box((6.8, 7.5, 3), (9.2, 11, 13), "metal"), box((7.3, 8.4, -4), (8.7, 9.8, 3), "dark"), box((7, 8, -1), (9, 10.2, 3), "metal"),
        box((7.1, 2, 4), (8.9, 7.5, 6.6), "dark"), box((7.3, 1.4, 4.2), (8.7, 2, 6.4), "brass"),
        box((7.1, 2.8, 10), (8.9, 7.5, 12.2), "dark", **grip), box((7.3, 8.5, 13), (8.7, 10, 18), "dark"), box((7.2, 5.5, 18), (8.8, 10.2, 19.2), "dark"),
        box((7.6, 11, 2.6), (8.4, 12, 3.4), "dark"), box((7.6, 11, 11), (8.4, 12, 11.8), "dark")], 0.9)
    shape("shotgun", [
        box((7, 8.6, -8), (9, 10.4, 6), "metal"), box((7.2, 7, -6), (8.8, 8.6, 5), "dark"), box((6.7, 6.6, -3), (9.3, 8.9, 2), "wood"),
        box((6.9, 7, 6), (9.1, 10.6, 12), "metal"), box((7.1, 5.6, 12), (8.9, 9.8, 15), "wood"), box((7, 4.2, 15), (9, 9.4, 21), "wood"),
        box((7.6, 6, 8), (8.4, 6.5, 11), "dark"), box((7.7, 10.4, -7.6), (8.3, 11, -7), "brass")], 0.78)
    shape("combat_shotgun", [
        box((6.4, 8.8, -7), (7.9, 10.4, 5), "dark"), box((8.1, 8.8, -7), (9.6, 10.4, 5), "dark"), box((6.8, 6.8, -5), (9.2, 8.8, 5), "metal"),
        box((6.4, 6.4, 5), (9.6, 11, 13), "metal"), box((6.2, 2.4, 5.6), (9.8, 6.4, 9.2), "dark"), box((6.8, 2.8, 10.8), (9.2, 7, 13), "dark", **grip),
        box((7.2, 7.6, 13), (8.8, 10, 18), "metal"), box((7, 5, 18), (9, 10.4, 19.4), "dark"), box((6.3, 8, 8), (6.4, 9.4, 12), "red"), box((9.6, 8, 8), (9.7, 9.4, 12), "red")], 0.82)
    shape("rocket_launcher", [
        box((5.8, 8, -9), (10.2, 12.4, 17), "green"), box((5.3, 7.5, -10), (10.7, 12.9, -7.5), "dark"), box((5.3, 7.5, 16), (10.7, 12.9, 18.5), "dark"),
        box((7, 3, 8), (9, 8, 10.2), "dark", **grip), box((7.1, 4, 0), (8.9, 8, 2), "dark"), box((10.2, 10.4, 1), (11.4, 13.6, 4), "metal"),
        box((5.7, 9.4, 4), (5.8, 11, 7), "red"), box((10.2, 8.6, 6), (10.3, 10, 9), "red")], 0.68, 1)
    shape("flamethrower", [
        box((7.2, 8.2, -9), (8.8, 9.8, 6), "metal"), box((6.8, 7.8, -11), (9.2, 10.2, -9), "dark"), box((7.6, 6.8, -10.5), (8.4, 7.8, -4), "brass"),
        box((6.6, 7, 4), (9.4, 10.6, 13), "metal"), box((6.2, 2, 3), (9.8, 7, 7), "red"), box((6.6, 1.4, 3.4), (9.4, 2, 6.6), "dark"),
        box((7, 2.8, 10.6), (9, 7.2, 12.8), "dark", **grip), box((7, 6.8, 13), (9, 10, 18), "dark"), box((9.4, 8, 5), (10, 9.2, 11), "brass")], 0.78)
    for name, tip in (("rocket", "metal"), ("explosive_rocket", "red")):
        shape(name, [box((6.5, 6.5, 1), (9.5, 9.5, 12), "green"), box((6.8, 6.8, -1), (9.2, 9.2, 1), tip), box((7.4, 7.4, -2.5), (8.6, 8.6, -1), tip),
                     box((7.7, 4.6, 9), (8.3, 11.4, 13), "dark"), box((4.6, 7.7, 9), (11.4, 8.3, 13), "dark"), box((7, 7, 12), (9, 9, 13), "dark")], 1.05)

    def blank():
        img = Image.new("RGBA", (16, 16))
        return img, ImageDraw.Draw(img)

    for name, c in (("shotgun_shells", (196, 60, 48)), ("piercing_shells", (62, 104, 170))):
        img, d = blank()
        for x, y in ((2, 3), (6, 2), (10, 3)):
            d.rectangle((x, y, x + 3, y + 11), c, shade(c, 0.6))
            d.line([(x + 1, y + 1), (x + 1, y + 7)], shade(c, 1.35))
            d.rectangle((x, y + 9, x + 3, y + 11), (222, 176, 66), (150, 112, 36))
        save(img, f"item/{name}")
    img, d = blank()
    d.rectangle((4, 4, 11, 14), (196, 70, 44), (112, 34, 24))
    d.line([(5, 5), (5, 13)], (232, 116, 84))
    d.rectangle((6, 1, 9, 3), (74, 78, 86), (42, 44, 50))
    d.polygon([(8, 6), (10, 10), (8, 12), (6, 10)], (250, 200, 70))
    save(img, "item/flame_fuel")
    for name, spots in (("grenade", 0), ("cluster_grenade", 1)):
        img, d = blank()
        c = (84, 98, 62) if not spots else (106, 84, 58)
        d.ellipse((3, 5, 12, 14), c, shade(c, 0.55))
        for v in (7, 10):
            d.line([(4, v), (11, v)], shade(c, 0.7))
            d.line([(v - 1, 6), (v - 1, 13)], shade(c, 0.7))
        d.point((5, 7), shade(c, 1.5))
        d.rectangle((6, 2, 9, 5), (150, 156, 164), (72, 76, 86))
        d.line([(10, 2), (13, 5)], (150, 156, 164))
        if spots:
            for x, y in ((4, 8), (8, 8), (6, 11), (10, 11)):
                d.rectangle((x, y, x + 1, y + 1), (226, 90, 60))
        save(img, f"item/{name}")
    for name, c in (("poison_capsule", (122, 190, 62)), ("slowdown_capsule", (110, 190, 226))):
        img, d = blank()
        d.rounded_rectangle((4, 1, 11, 14), 3, c, shade(c, 0.5))
        d.line([(6, 4), (6, 11)], tuple(min(255, v + 70) for v in c))
        d.rectangle((4, 6, 11, 9), (92, 98, 104), (52, 56, 60))
        save(img, f"item/{name}")
    img, d = blank()
    for x, y in ((2, 7), (8, 7), (5, 2)):
        d.rectangle((x, y, x + 5, y + 5), (214, 184, 132), (132, 104, 66))
        d.line([(x + 1, y + 2), (x + 4, y + 2)], (196, 60, 48))
    save(img, "item/explosives")
    img = Image.new("RGBA", (16, 4))
    for x in range(16):
        for y in range(4):
            img.putpixel((x, y), (255, 214 + x * 2, 110 + x * 8, 40 + x * 14 if y in (1, 2) else x * 8))
    save(img, "particle/tracer")
    write(ASSETS / "particles/tracer.json", {"textures": [f"{ID}:tracer"]})


def language():
    t = {"itemGroup.ferroworks": "Ferroworks"}
    t |= {f"block.{ID}.{k}": v for k, v in MACHINES.items()}
    t |= {f"block.{ID}.{k}_deposit": f"{k.title()} Deposit" for k in DEPOSITS}
    t |= {f"item.{ID}.{k}": v for k, v in ITEMS.items()}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "needs_water": "The pump has to stand on water",
        "network": "Using %s kW of %s kW, demand met: %s%%", "filter": "Only moves %s (%s)",
        "fluid": "%s: %s of %s", "limit": "Scroll: automation fills %s of %s", "recipe": "%s s at speed 1"}.items()}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "moves": "Moves %s kW", "makes": "Makes %s kW of %s kW", "chest": "Automation fills %s of %s slots", "rounds": "%s shots left",
        "only": "Only moves %s", "makes_item": "Makes: %s", "researches": "Researches: %s", "ore_left": "Ore left: %s",
        "oil_rate": "Yield %s%%, %s crude oil per second", "draws": "Uses %s kW", "draws_part": "Wants %s kW, gets %s%% of it",
        "health": "Damaged, %s%% left", "recipe.needs": "Needs research: %s", "recipe.after": "Research: %s", "recipe.other": "Another machine makes this"}.items()}
    t |= {f"recipes.{ID}.{k}": v for k, v in {"crafting": "Assembling", "smelting": "Smelting", "alloying": "Alloying",
                                              "oil_processing": "Oil Processing", "chemistry": "Chemistry",
                                              "centrifuging": "Centrifuging"}.items()}
    t |= {f"config.jade.plugin_{ID}": "Ferroworks", f"config.jade.plugin_{ID}.machine": "State of machines", f"config.jade.plugin_{ID}.deposit": "Ore left in deposits"}
    t |= {f"block.{ID}.nest": "Skitter Nest", f"block.{ID}.nest_crust": "Nest Crust"}
    for k in ENEMIES:
        t[f"entity.{ID}.{k}"] = k.replace("_", " ").title()
        t[f"item.{ID}.{k}_spawn_egg"] = k.replace("_", " ").title() + " Spawn Egg"
    t |= {f"entity.{ID}.{k}": v for k, v in {"acid": "Acid", "rocket": "Rocket", "thrown": "Grenade", "poison_cloud": "Poison Cloud"}.items()}
    for k, v in {"shot": "was shot", "blast": "was blown up", "flame": "was burned", "poison": "was poisoned", "acid": "was dissolved in acid"}.items():
        t |= {f"death.attack.{ID}.{k}": f"%1$s {v}" + (" by %2$s" if k != "acid" else " from %2$s"), f"death.attack.{ID}.{k}.item": f"%1$s {v} by %2$s with %3$s"}
    t |= {f"message.{ID}.gun.{k}": v for k, v in {
        "empty": "No ammunition. This gun needs %s", "help": "Hold right-click to shoot. Ammunition in your other hand goes first",
        "magazine": "Shoots magazines", "shells": "Shoots shotgun shells", "rocket": "Shoots rockets", "fuel": "Burns flamethrower fuel",
        "numbers": "Reaches %s blocks, %s shots per second", "loaded": "Loaded: %s, %s shots left"}.items()}
    t |= {f"message.{ID}.help.{k}": v for k, v in {
        "grenade": "Explodes where it lands. Leaves blocks alone", "cluster_grenade": "Explodes and throws seven more grenades around",
        "poison_capsule": "A cloud that hurts everything alive for 20 seconds. Armour does not help, so it is good against worms",
        "slowdown_capsule": "Makes everything within 7 blocks much slower for 30 seconds"}.items()}
    t |= {f"message.{ID}.attack.sent": "%s enemies are on their way", f"message.{ID}.attack.no_way": "There is no way over land from there"}
    t |= {f"message.{ID}.attack": "Your factory is under attack at %s, %s, %s", f"message.{ID}.meter.air": "Pollution: %s",
          f"message.{ID}.meter.nests": "Nests: %s", f"message.{ID}.meter.evolution": "Enemy evolution: %s%%",
          "gamerule.ferroworksNests": "Skitter nests in new land", "gamerule.ferroworksAttacks": "Skitters attack factories that pollute their nests",
          f"death.attack.{ID}.bullet": "%1$s was shot by a turret"}
    t |= {f"gamerule.ferroworks{k}": v for k, v in {
        "OreFrequency": "Ore patches in new land, in percent", "OreSize": "Size of ore patches in new land, in percent",
        "OreRichness": "Ore in untouched deposits, in percent", "OilFrequency": "Oil fields in new land, in percent",
        "OilRichness": "Yield of oil fields, in percent", "NestFrequency": "Nests in new land, in percent",
        "NestDistance": "Blocks around the start without nests", "Meltdown": "Nuclear reactors can melt down"}.items()}
    t |= {f"options.{ID}.{k}": v for k, v in {
        "title": "Factory World", "percent": "%s%%", "blocks": "%s blocks",
        "preset": "Preset", "preset.custom": "Custom",
        "preset.normal": "Normal", "preset.normal.help": "Everything at 100%, no nests within 250 blocks of the start",
        "preset.rich": "Rich Ground", "preset.rich.help": "Larger patches with three times the ore, and oil fields with twice the yield",
        "preset.far_apart": "Far Apart", "preset.far_apart.help": "Few but huge patches. Made for long belts and railways",
        "preset.death_world": "Death World", "preset.death_world.help": "Nests start 100 blocks from the start, and there are three times as many",
        "ore_frequency": "Ore Frequency", "ore_frequency.help": "How many patches there are. The five patches at the start are always there",
        "ore_size": "Ore Size", "ore_size.help": "How much ground a patch covers",
        "ore_richness": "Ore Richness", "ore_richness.help": "How much ore is in each block of a patch",
        "oil_frequency": "Oil Frequency", "oil_frequency.help": "How many oil fields there are. The one nearest to the start is always there",
        "oil_richness": "Oil Richness", "oil_richness.help": "How much oil a pumpjack brings up",
        "nests": "Nests", "nests.help": "Whether Skitters live in this world",
        "nest_frequency": "Nest Frequency", "nest_frequency.help": "How many nests there are outside of the safe area",
        "nest_distance": "Safe Area", "nest_distance.help": "No nests this close to the start",
        "meltdown": "Meltdowns", "meltdown.help": "Whether a nuclear reactor explodes when it gets hotter than 1200 °C. If not, it shuts itself down",
        "attacks": "Attacks", "attacks.help": "Whether nests send groups to factories that pollute their land"}.items()}
    t["key.ferroworks.research"] = "Research"
    t |= {f"technology.{ID}.{k}": v[0] for k, v in TECHNOLOGIES.items()}
    t |= {f"message.{ID}.research.{k}": v for k, v in {
        "title": "Research", "start": "Start", "queue": "Add to queue", "cancel": "Cancel", "done": "Finished", "cost": "Needs",
        "gives": "Gives", "time": "%s s in one lab", "lab_speed": "Labs work %s%% faster", "finished": "Research finished: %s",
        "locked": "Not researched yet", "unknown": "There is no technology called %s"}.items()}
    t["key.ferroworks.turn"] = "Turn Blueprint"
    t |= {f"message.{ID}.blueprint.{k}": v for k, v in {
        "corner": "First corner set. Right-click the opposite corner", "too_big": "At most %s blocks along each side",
        "too_many": "At most %s blocks in one blueprint", "nothing": "Nothing here can be copied", "saved": "Saved %s blocks. Right-click to build, R to turn",
        "cleared": "Blueprint cleared", "placed": "Placed %s", "blocked": ", %s in the way", "missing": ", missing",
        "holds": "%s blocks, %s × %s × %s", "help_copy": "Right-click two corners to copy",
        "help_paste": "Right-click to build, R to turn, sneak and right-click to clear"}.items()}
    t |= {f"fluid.{ID}.{k}": v for k, v in ({"none": "Empty"} | {k: v[0] for k, v in FLUIDS.items()}).items()}
    t[f"fluid.{ID}.heat"] = "Heat"
    t |= {f"block.{ID}.{k}": v for k, v in (FLOORS | GROUND).items()}
    t[f"biome.{ID}.ashen_craters"] = "Ashen Craters"
    t |= {f"message.{ID}.{k}": v for k, v in {
        "uranium.by_hand": "Uranium has to be mined by an electric drill that gets sulfuric acid", "uranium.none": "No uranium found near here",
        "uranium.near": "The nearest uranium is %s blocks away, at x %s, z %s", "needs_acid": "Uranium needs sulfuric acid. Connect a pipe to the drill",
        "chance": "%s, %s of the time", "exchanger": "%s, %s °C", "temperature": "%s °C", "makes_heat": "Makes %s MW of %s MW",
        "cells": "Fuel cells: %s, used ones: %s", "cools": "Cools %s of %s steam per second", "power.heat": "Makes %s of %s as heat",
        "melted": "The nuclear reactor at %s, %s, %s has melted down",
        "rods.auto": "Rods up %s%%, auto", "rods.held": "Rods up %s%%", "rods.button": "Auto", "rods.restart": "Start again", "rods.tripped": "Shut down, too hot",
        "rods.help.auto": "The rods move by themselves and make as much heat as is used", "rods.help.hold": "Keep the rods here. The further up, the more heat",
        "rods.help.fine": "Hold shift for small steps with the buttons", "rods.help.restart": "Works again as soon as it is colder than 800 °C",
        "temperature.boils": "Heat exchangers make steam from 500 °C on", "temperature.stops": "At 1000 °C the reactor shuts itself down",
        "help.reactor_casing": "Edges and walls of a nuclear reactor. No other casing keeps the radiation in",
        "help.nuclear_reactor": "Makes heat from fuel cells. Give it water and it makes superheated steam, or touch it with heat pipes. Place it, choose a size, then click it with an empty blueprint",
        "help.fuel_channel": "A column of them holds the fuel. Each column makes more heat for each column beside it",
        "help.control_rod": "Goes under the roof above each column of fuel channels",
        "help.heat_pipe": "Carries heat from a reactor to heat exchangers. It glows when it is hotter than 500 °C",
        "help.heat_exchanger": "Makes superheated steam. Heat comes in at the front or the bottom, water at the other sides, and steam leaves at the top",
        "help.concrete_casing": "The wall of a cooling tower",
        "help.cooling_tower": "Turns the used steam of turbines back into water. Place it, choose a size, then click it with an empty blueprint",
        "help.cooling_fins": "Fill the lower part of a cooling tower. Each one cools 60 steam per second",
        "help.centrifuge": "Sorts and enriches uranium. Use it in the air to find uranium"}.items()}
    t |= {f"block.{ID}.oil_seep": "Oil Seep", f"block.{ID}.oily_ground": "Oily Ground"}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "needs_oil": "The pumpjack has to stand on an oil seep. Use it in the air to find one",
        "pumpjack": "%s. Yield %s%%, %s crude oil per second", "oil.none": "There is no oil in this world",
        "oil.near": "The nearest oil is %s blocks away, at x %s, z %s", "help.pumpjack": "Use it in the air to find oil",
        "port.alone": "Belongs in the wall of a big machine or in a corner of an assembly hall",
        "port.takes": "Takes in %s. %s", "port.gives": "Lets out %s. %s", "port.takes_only": "Takes in %s", "port.gives_only": "Lets out %s",
        "port.no_output": "No output block for %s", "port.no_input": "No input block for %s",
        "help.splitter": "Two side by side make one splitter. Click a half with an item to let only that out there, or with an empty hand to let it go first",
        "splitter.alone": "Needs a second splitter block beside it", "splitter.only": "Only %s leaves here", "splitter.both": "%s. %s",
        "splitter.0": "Both sides take turns", "splitter.1": "Fills this side first", "splitter.2": "Empties this side first",
        "splitter.3": "Fills and empties this side first",
        "help.input_block": "Goes in the wall of a big machine or in the corner of an assembly hall. Inserters and pipes bring here what the machine needs. In a big machine, sneak and right-click with an empty hand to choose the fluid",
        "help.output_block": "Goes in the wall of a big machine or in the corner of an assembly hall. Inserters and pipes take from here what the machine makes",
        "help.assembly_hall": "Click it with an empty blueprint to see and add what is missing. Inserters only reach it through input and output blocks",
        "help.coupler": "Joins the electric network to the cables of other mods. Right-click to turn it round",
        "coupler.takes": "Takes power in from cables", "coupler.gives": "Gives spare power of the steam engines away",
        "coupler.no_pole": "It has to stand in the area of an electric pole",
        "help.tunnel": "Reaches 10 blocks. Place the second one while walking away from the first",
        "help.oil_refinery": "Crude oil goes in at the back, water at the bottom. Seen from the front, light oil comes out at the front, petroleum gas on the left, heavy oil on the right",
        "help.chemical_plant": "Oil and gas go in at the back, water at the bottom. Fluids come out at the top",
        "help.casing": "Edges and walls of big machines. Start with a control block, which shows where everything goes",
        "help.machine_glass": "Takes the place of casing in the walls of a big machine, but not on its edges",
        "help.blast_furnace": "Smelts like many electric furnaces with a fifth less power. Place it, choose a size, then click it with an empty blueprint",
        "help.heating_coil": "8 of them make a ring in a blast furnace, as good as 8 electric furnaces",
        "help.distillation_tower": "Refines oil like many refineries with a fifth less power. Place it, choose a size, then click it with an empty blueprint",
        "help.distillation_tray": "9 of them make a layer in a distillation tower, as good as one refinery",
        "help.steam_turbine": "Makes power from steam like many steam engines. Place it, choose a size, then click it with an empty blueprint",
        "help.turbine_shaft": "A line of them from the front to the back is the axis of a steam turbine",
        "help.turbine_blade": "A full ring of them around the shaft of a steam turbine is as good as 12 steam engines, or 24 in the wide one",
        "help.big_tank": "Holds 25,000 units of a fluid in each block of space. Place it, choose a size, then click it with an empty blueprint. Whoever breaks it pours the fluid away",
        "help.bulk_inserter": "Carries up to 8 items at once",
        "gauge.in_block": "Goes in through input blocks", "gauge.out_block": "Comes out of output blocks",
        "gauge": "%s, %s%% full", "gauge.unused": "Not used by this recipe", "gauge.in": "Goes in %s", "gauge.out": "Comes out %s",
        "side.north": "at the front", "side.south": "at the back", "side.down": "at the bottom", "side.up": "at the top",
        "side.east": "on the left side, seen from the front", "side.west": "on the right side, seen from the front"}.items()}
    t |= {f"message.{ID}.big.{k}": v for k, v in {
        "missing": "Missing: %s at %s", "missing_more": "%3$s blocks are missing, the first at %2$s: %1$s",
        "in_the_way": "Something is in the way at %s", "wrong": "Wrong block at %2$s. This belongs there: %1$s",
        "shared": "The block at %s belongs to another machine", "empty.furnace": "Needs at least one full ring of 8 heating coils",
        "empty.tower": "Needs at least one full layer of 9 distillation trays", "empty.turbine": "Needs at least one full ring of turbine blades",
        "worth.furnace": "As good as %s electric furnaces", "worth.tower": "As good as %s refineries", "worth.turbine": "As good as %s steam engines",
        "empty.reactor": "Needs at least one full column of fuel channels with a control rod above it", "empty.cooler": "Needs at least one full layer of cooling fins",
        "worth.reactor": "Makes up to %s MW of heat", "worth.cooler": "Cools up to %s steam per second",
        "worth.tank": "Holds %s units", "needed": "Still needed:", "blueprint": "Click the control block with an empty blueprint to see and add them"}.items()}
    t |= {f"message.{ID}.cell.{k}": v for k, v in {
        "edge": "casing", "wall": "casing, glass, input or output block", "control": "control block", "open": "nothing", "coil": "heating coil",
        "tray": "distillation tray", "shaft": "turbine shaft", "blade": "turbine blade", "shield_edge": "shielded casing",
        "shield_wall": "shielded casing, glass, input or output block", "fuel": "fuel channel", "rod": "control rod", "fin": "cooling fins"}.items()}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "size": "Size", "size.width": "Width, from %s to %s", "size.height": "Height, from %s to %s", "size.depth": "Depth, from %s to %s",
        "size.fast": "Hold shift for larger steps", "pour": "Empty", "pour.help": "Shift-click pours everything away",
        "power.makes": "Makes %s of %s", "power.uses": "Uses up to %s", "part.wall": "Wall of a big machine", "part.inner": "Goes inside a big machine",
        "upgrades": "Upgrades: %s of %s", "upgrades.title": "Upgrades", "upgrades.open": "Click to open", "upgrades.close": "Click to close",
        "upgrades.take": "Take one out. Shift-click takes all", "upgrades.put": "Put cards here", "upgrades.none": "No cards inside",
        "card.none": "No upgrade cards fit in here", "card.put": "Put in %s. Now %s of %s", "card.full": "No room for more cards: %s of %s",
        "card.speed": "Speed", "card.power": "Power", "card.pollution": "Pollution", "card.extra": "Extra items", "card.in": "Upgrades: %s of %s",
        "card.parts": "Extra items only for plates, parts, oil products and science packs", "card.help": "Sneak and right-click a machine to put it in",
        "card.short.speed_card": "Speed 1", "card.short.efficiency_card": "Efficiency 1", "card.short.productivity_card": "Productivity 1"}.items()}
    t |= {f"recipe.{ID}.{r.replace('/', '.')}": r.split("/")[1].replace("_", " ").capitalize() for v in TECHNOLOGIES.values() for r in (v[9] if len(v) > 9 else [])}
    t |= {f"status.{ID}.{k}": v for k, v in {
        "overheated": "Shut down, too hot", "too_cold": "Not hot enough", "idle": "Idle", "working": "Working", "no_power": "No power", "low_power": "Low power", "no_fuel": "No fuel",
        "no_recipe": "Choose a recipe", "no_input": "Waiting for ingredients", "output_full": "Output is full",
        "no_resources": "No ore left", "no_research": "Choose something to research", "no_ammo": "No magazines", "no_input_block": "Needs an input block", "no_output_block": "Needs an output block", "incomplete": "Not complete. Hold a blueprint to see what is missing"}.items()}
    write(ASSETS / "lang/en_us.json", t)


# ---- Data ----

def name(item):
    return item if ":" in item else f"{ID}:{item}"


# Ingredients that other mods may have too are asked for by tag.
TAGS = {"iron_plate": "plates/iron", "copper_plate": "plates/copper", "tin_plate": "plates/tin", "bronze_plate": "plates/bronze",
        "steel_plate": "plates/steel", "iron_gear": "gears/iron", "iron_stick": "rods/iron", "copper_cable": "wires/copper",
        "raw_tin": "raw_materials/tin", "plastic": "plates/plastic", "sulfur": "dusts/sulfur", "raw_uranium": "raw_materials/uranium"}
VANILLA_TAGS = {"minecraft:raw_iron": "raw_materials/iron", "minecraft:raw_copper": "raw_materials/copper",
                "minecraft:iron_ingot": "ingots/iron", "minecraft:copper_ingot": "ingots/copper",
                "c:ingots/tin": "ingots/tin", "c:ingots/bronze": "ingots/bronze", "c:ingots/steel": "ingots/steel"}


def ingredient(item, count=None):
    tag = TAGS.get(item) or VANILLA_TAGS.get(item)
    r = {"tag": f"c:{tag}"} if tag else {"item": name(item)}
    return r if count is None else r | {"count": count}


# Productivity cards help with parts of other things, but not with machines or with plates from ingots, which could go in circles.
PARTS = {"iron_gear", "iron_stick", "copper_cable", "circuit", "plastic", "sulfur", "advanced_circuit", "engine_unit", "red_science",
         "green_science", "blue_science", "solid_fuel", "fuel_cell"}


def fluid_recipe(file, category, seconds, ingredients, fluids, results, fluid_results, part=True, chances=None):
    write(DATA / ID / f"recipe/{category}/{file}.json", {k: v for k, v in {
        "type": f"{ID}:machine", "category": category, "seconds": seconds,
        "ingredients": [ingredient(i, n) for i, n in ingredients.items()], "fluids": [{"fluid": f, "amount": n} for f, n in fluids.items()],
        "results": [{"item": name(i), "count": n} | ({"chance": chances[i]} if chances else {}) for i, n in results.items()],
        "fluid_results": [{"fluid": f, "amount": n} for f, n in fluid_results.items()], "part": part}.items() if v})


def machine_recipe(file, category, seconds, ingredients, result, count=1):
    write(DATA / ID / f"recipe/{category}/{file}.json", {
        "type": f"{ID}:machine", "category": category, "seconds": seconds,
        "ingredients": [ingredient(i, n) for i, n in ingredients.items()], "results": [{"item": name(result), "count": count}]}
          | ({"part": True} if result in PARTS or category in ("smelting", "alloying") else {}))


def table_recipe(result, count, rows, **keys):
    write(DATA / ID / f"recipe/table/{result}.json", {
        "type": f"{ID}:researched" if result in LOCKED else "minecraft:crafting_shaped", "category": "misc", "pattern": rows,
        "key": {k: ingredient(v) for k, v in keys.items()}, "result": {"id": name(result), "count": count}})


def recipes():
    for ore, plate in (("minecraft:raw_iron", "iron_plate"), ("minecraft:raw_copper", "copper_plate"), ("raw_tin", "tin_plate")):
        machine_recipe(plate, "smelting", 3.2, {ore: 1}, plate)
    machine_recipe("stone_brick", "smelting", 3.2, {"minecraft:cobblestone": 2}, "stone_brick")
    machine_recipe("steel_plate", "smelting", 16, {"iron_plate": 5}, "steel_plate")
    machine_recipe("bronze_plate", "alloying", 6.4, {"copper_plate": 3, "tin_plate": 1}, "bronze_plate", 4)
    made = [  # output, count, seconds, ingredients
        ("iron_gear", 1, 0.5, {"iron_plate": 2}), ("iron_stick", 2, 0.5, {"iron_plate": 1}), ("copper_cable", 2, 0.5, {"copper_plate": 1}),
        ("circuit", 1, 0.5, {"iron_plate": 1, "copper_cable": 3}), ("pipe", 1, 0.5, {"iron_plate": 1}),
        ("transport_belt", 2, 0.5, {"iron_plate": 1, "iron_gear": 1}), ("fast_transport_belt", 1, 0.5, {"iron_gear": 5, "transport_belt": 1}),
        ("underground_belt", 2, 1, {"iron_plate": 10, "transport_belt": 5}), ("fast_underground_belt", 2, 2, {"iron_gear": 40, "underground_belt": 2}),
        ("splitter", 2, 1, {"circuit": 5, "iron_plate": 5, "transport_belt": 4}),
        ("fast_splitter", 2, 2, {"splitter": 2, "iron_gear": 10, "circuit": 10}),
        ("burner_inserter", 1, 0.5, {"iron_plate": 1, "iron_gear": 1}), ("inserter", 1, 0.5, {"circuit": 1, "iron_gear": 1, "iron_plate": 1}),
        ("long_inserter", 1, 0.5, {"iron_gear": 1, "iron_plate": 1, "inserter": 1}),
        ("fast_inserter", 1, 0.5, {"circuit": 2, "iron_plate": 2, "inserter": 1}), ("iron_chest", 1, 0.5, {"iron_plate": 8}),
        ("burner_drill", 1, 2, {"iron_gear": 3, "iron_plate": 3, "stone_furnace": 1}),
        ("electric_drill", 1, 2, {"circuit": 3, "iron_gear": 5, "iron_plate": 10}),
        ("steel_furnace", 1, 3, {"steel_plate": 6, "stone_brick": 10}), ("alloy_kiln", 1, 2, {"stone_furnace": 1, "stone_brick": 5, "iron_gear": 3}),
        ("assembler", 1, 0.5, {"circuit": 3, "iron_gear": 5, "iron_plate": 9}),
        ("assembler_2", 1, 0.5, {"assembler": 1, "circuit": 3, "iron_gear": 5, "steel_plate": 2}),
        ("lab", 1, 2, {"circuit": 10, "iron_gear": 10, "transport_belt": 4}),
        ("red_science", 1, 5, {"copper_plate": 1, "iron_gear": 1}), ("green_science", 1, 6, {"inserter": 1, "transport_belt": 1}),
        ("alloy_frame", 1, 1, {"bronze_plate": 6, "iron_stick": 4}),
        ("input_block", 1, 1, {"alloy_frame": 1, "iron_chest": 1, "circuit": 2}),
        ("output_block", 1, 1, {"alloy_frame": 1, "iron_chest": 1, "circuit": 2}),
        ("assembly_hall", 1, 5, {"blueprint": 1, "circuit": 10, "iron_gear": 10, "bronze_plate": 10}),
        ("boiler", 1, 0.5, {"stone_furnace": 1, "pipe": 4, "bronze_plate": 2}),
        ("steam_engine", 1, 0.5, {"iron_gear": 8, "pipe": 5, "bronze_plate": 10}),
        ("offshore_pump", 1, 0.5, {"iron_gear": 1, "pipe": 3, "bronze_plate": 2}),
        ("power_coupler", 1, 1, {"circuit": 5, "copper_cable": 10, "iron_plate": 10}),
        ("medium_pole", 1, 0.5, {"iron_stick": 4, "steel_plate": 2, "copper_plate": 2}),
        ("magazine", 1, 1, {"iron_plate": 4}), ("piercing_magazine", 2, 6, {"magazine": 2, "steel_plate": 1, "copper_plate": 2}),
        ("gun_turret", 1, 8, {"iron_gear": 10, "copper_plate": 10, "iron_plate": 20}), ("wall", 1, 0.5, {"stone_brick": 5}),
        ("repair_kit", 1, 0.5, {"circuit": 2, "iron_gear": 1}),
        ("engine_unit", 1, 10, {"steel_plate": 1, "iron_gear": 1, "pipe": 2}),
        ("underground_pipe", 2, 0.5, {"pipe": 10, "iron_plate": 5}), ("storage_tank", 1, 3, {"iron_plate": 20, "steel_plate": 5}),
        ("pumpjack", 1, 5, {"steel_plate": 5, "iron_gear": 10, "circuit": 5, "pipe": 10}),
        ("oil_refinery", 1, 8, {"steel_plate": 15, "iron_gear": 10, "stone_brick": 10, "circuit": 10}),
        ("chemical_plant", 1, 5, {"steel_plate": 5, "iron_gear": 5, "circuit": 5, "pipe": 5}),
        ("advanced_circuit", 1, 6, {"circuit": 2, "plastic": 2, "copper_cable": 4}),
        ("blue_science", 2, 24, {"engine_unit": 2, "advanced_circuit": 3, "sulfur": 1}),
        ("electric_furnace", 1, 5, {"steel_plate": 10, "advanced_circuit": 5, "stone_brick": 10}),
        ("pistol", 1, 5, {"copper_plate": 5, "iron_plate": 5}), ("submachine_gun", 1, 10, {"iron_gear": 10, "copper_plate": 5, "iron_plate": 10}),
        ("shotgun", 1, 10, {"iron_plate": 15, "iron_gear": 5, "copper_plate": 10, "minecraft:stripped_oak_log": 5}),
        ("combat_shotgun", 1, 10, {"steel_plate": 15, "iron_gear": 5, "copper_plate": 10, "minecraft:stripped_oak_log": 10}),
        ("rocket_launcher", 1, 10, {"iron_plate": 5, "iron_gear": 5, "circuit": 5}), ("flamethrower", 1, 10, {"steel_plate": 5, "iron_gear": 10}),
        ("uranium_magazine", 1, 10, {"piercing_magazine": 1, "uranium_238": 1}), ("shotgun_shells", 1, 3, {"copper_plate": 2, "iron_plate": 2}),
        ("piercing_shells", 1, 8, {"shotgun_shells": 2, "copper_plate": 5, "steel_plate": 2}), ("rocket", 1, 4, {"iron_plate": 2, "explosives": 1}),
        ("explosive_rocket", 1, 8, {"rocket": 1, "explosives": 2}), ("grenade", 1, 8, {"iron_plate": 5, "minecraft:coal": 10}),
        ("cluster_grenade", 1, 8, {"grenade": 7, "explosives": 5, "steel_plate": 5}),
        ("poison_capsule", 1, 8, {"steel_plate": 3, "circuit": 3, "minecraft:coal": 10}),
        ("slowdown_capsule", 1, 8, {"steel_plate": 2, "circuit": 2, "minecraft:coal": 5}),
        *((f"{k}_card", 1, 15, {"advanced_circuit": 5, "circuit": 5}) for k in ("speed", "efficiency", "productivity")),
        ("bulk_inserter", 1, 0.5, {"iron_gear": 15, "circuit": 15, "advanced_circuit": 1, "fast_inserter": 1}),
        ("steel_casing", 2, 1, {"steel_plate": 3, "iron_stick": 4}), ("firebrick_casing", 2, 1, {"stone_brick": 8, "steel_plate": 2}),
        ("machine_glass", 4, 1, {"minecraft:glass": 4, "steel_plate": 1}),
        ("heating_coil", 1, 4, {"steel_plate": 8, "advanced_circuit": 4, "stone_brick": 8, "copper_cable": 12}),
        ("distillation_tray", 1, 2, {"steel_plate": 2, "iron_gear": 1, "pipe": 1, "circuit": 1}),
        ("turbine_blade", 1, 2, {"steel_plate": 2, "iron_gear": 3, "bronze_plate": 4}),
        ("turbine_shaft", 1, 4, {"steel_plate": 10, "engine_unit": 2, "iron_gear": 10}),
        ("blast_furnace", 1, 10, {"blueprint": 1, "advanced_circuit": 10, "steel_plate": 20, "stone_brick": 20}),
        ("distillation_tower", 1, 10, {"blueprint": 1, "advanced_circuit": 10, "steel_plate": 20, "pipe": 20}),
        ("steam_turbine", 1, 10, {"blueprint": 1, "advanced_circuit": 10, "steel_plate": 20, "copper_cable": 50}),
        ("big_tank", 1, 10, {"blueprint": 1, "circuit": 5, "steel_plate": 10, "pipe": 10}),
        # Nothing here asks for more than a stack, so that a player can fill the machines by hand.
        ("fuel_cell", 10, 10, {"uranium_235": 1, "uranium_238": 19, "iron_plate": 10}),
        ("centrifuge", 1, 4, {"concrete": 50, "steel_plate": 50, "advanced_circuit": 50, "iron_gear": 50}),
        ("reactor_casing", 2, 1, {"concrete": 8, "steel_plate": 4}),
        ("fuel_channel", 1, 8, {"steel_plate": 50, "copper_plate": 50, "advanced_circuit": 50, "concrete": 50}),
        ("control_rod", 1, 8, {"steel_plate": 50, "copper_plate": 50, "advanced_circuit": 50}),
        ("nuclear_reactor", 1, 10, {"blueprint": 1, "advanced_circuit": 50, "steel_plate": 50, "concrete": 50}),
        ("heat_pipe", 1, 1, {"steel_plate": 10, "copper_plate": 20}), ("heat_exchanger", 1, 3, {"steel_plate": 10, "copper_plate": 50, "pipe": 10}),
        ("concrete_casing", 2, 1, {"concrete": 8, "steel_plate": 1}), ("cooling_fins", 4, 1, {"steel_plate": 2, "copper_plate": 4, "pipe": 1}),
        ("cooling_tower", 1, 10, {"blueprint": 1, "advanced_circuit": 10, "steel_plate": 20, "pipe": 20}),
        ("hazard_concrete", 10, 0.5, {"concrete": 10}), ("refined_hazard_concrete", 10, 0.5, {"refined_concrete": 10}),
    ]
    fluid_recipe("concrete", "chemistry", 10, {"stone_brick": 5, "minecraft:raw_iron": 1}, {"water": 100}, {"concrete": 10}, {}, False)
    fluid_recipe("refined_concrete", "chemistry", 15, {"concrete": 20, "steel_plate": 2}, {"water": 100}, {"refined_concrete": 10}, {}, False)
    fluid_recipe("sulfuric_acid", "chemistry", 1, {"sulfur": 5, "iron_plate": 1}, {"water": 100}, {}, {"sulfuric_acid": 50})
    fluid_recipe("explosives", "chemistry", 4, {"minecraft:coal": 1, "sulfur": 1}, {"water": 10}, {"explosives": 2}, {})
    fluid_recipe("flame_fuel", "chemistry", 6, {"steel_plate": 5}, {"crude_oil": 100}, {"flame_fuel": 1}, {}, False)
    fluid_recipe("uranium_processing", "centrifuging", 12, {"raw_uranium": 10}, {}, {"uranium_235": 1, "uranium_238": 1}, {}, True, {"uranium_235": 0.007, "uranium_238": 0.993})
    fluid_recipe("enrichment", "centrifuging", 60, {"uranium_235": 40, "uranium_238": 5}, {}, {"uranium_235": 41, "uranium_238": 2}, {})
    fluid_recipe("fuel_recycling", "centrifuging", 60, {"used_fuel_cell": 5}, {}, {"uranium_238": 3}, {})
    # The stripes can be painted on and washed off by hand.
    for plain, striped in (("concrete", "hazard_concrete"), ("refined_concrete", "refined_hazard_concrete")):
        for file, a, b in ((striped, plain, striped), (f"{plain}_from_{striped}", striped, plain)):
            write(DATA / ID / f"recipe/table/{file}.json", {"type": "minecraft:crafting_shapeless", "category": "building",
                  "ingredients": [{"item": name(a)}], "result": {"id": name(b), "count": 1}})
    gas, light, heavy = "petroleum_gas", "light_oil", "heavy_oil"
    fluid_recipe("basic_oil_processing", "oil_processing", 5, {}, {"crude_oil": 100}, {}, {gas: 45})
    # The outputs keep this order, so that each fluid always leaves on the same side.
    fluid_recipe("advanced_oil_processing", "oil_processing", 5, {}, {"crude_oil": 100, "water": 50}, {}, {gas: 55, light: 45, heavy: 25})
    fluid_recipe("plastic", "chemistry", 1, {"minecraft:coal": 1}, {gas: 20}, {"plastic": 2}, {})
    fluid_recipe("sulfur", "chemistry", 1, {}, {gas: 30, "water": 30}, {"sulfur": 2}, {})
    fluid_recipe("heavy_oil_cracking", "chemistry", 2, {}, {heavy: 40, "water": 30}, {}, {light: 30})
    fluid_recipe("light_oil_cracking", "chemistry", 2, {}, {light: 30, "water": 30}, {}, {gas: 20})
    for fluid, n in ((gas, 20), (light, 10), (heavy, 20)):
        fluid_recipe(f"solid_fuel_from_{fluid}", "chemistry", 1, {}, {fluid: n}, {"solid_fuel": 1}, {})
    # 12 MJ, three times as much as coal.
    write(DATA / "neoforge/data_maps/item/furnace_fuels.json", {"values": {name("solid_fuel"): {"burn_time": 4800}}})
    for out, n, seconds, parts in made:
        machine_recipe(out, "crafting", seconds, parts, out, n)
    # One ingot is worth one plate, in both directions.
    for metal in ("iron", "copper", "tin", "bronze", "steel"):
        ingot = f"minecraft:{metal}_ingot" if metal in ("iron", "copper") else f"c:ingots/{metal}"
        machine_recipe(f"{metal}_plate_from_ingot", "crafting", 0.5, {ingot: 1}, f"{metal}_plate")
    for metal in ("iron", "copper"):
        write(DATA / ID / f"recipe/table/{metal}_ingot.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
              "ingredients": [ingredient(f"{metal}_plate")], "result": {"id": f"minecraft:{metal}_ingot", "count": 1}})

    # What a player can make by hand before the first assembler.
    p, g, c, w, i = "iron_plate", "iron_gear", "circuit", "copper_cable", "minecraft:cobblestone"
    table_recipe("stone_furnace", 1, ["SS ", "SSS"], S=i)
    table_recipe("iron_gear", 1, ["P", "P"], P=p)
    table_recipe("circuit", 1, ["WWW", " P "], W=w, P=p)
    table_recipe("pipe", 2, ["P P"], P=p)
    table_recipe("transport_belt", 2, ["PG"], P=p, G=g)
    table_recipe("splitter", 2, ["CPC", "BCB", "PGP"], C=c, P=p, B="transport_belt", G=g)
    table_recipe("underground_belt", 2, ["PPP", "PBP", "B B"], P=p, B="transport_belt")
    table_recipe("burner_inserter", 1, ["P", "G"], P=p, G=g)
    table_recipe("inserter", 1, ["P", "G", "C"], P=p, G=g, C=c)
    table_recipe("long_inserter", 1, ["P", "G", "I"], P=p, G=g, I="inserter")
    table_recipe("wooden_chest", 1, ["LL", "LL"], L="minecraft:stripped_oak_log")
    table_recipe("iron_chest", 1, ["PPP", "P P", "PPP"], P=p)
    table_recipe("burner_drill", 1, ["PGP", "GFG", " P "], P=p, G=g, F="stone_furnace")
    table_recipe("electric_drill", 1, ["PCP", "GCG", "PGP"], P=p, G=g, C=c)
    table_recipe("alloy_kiln", 1, ["BGB", "GFG", "BBB"], B="stone_brick", G=g, F="stone_furnace")
    table_recipe("assembler", 1, ["PCP", "GCG", "PCP"], P=p, G=g, C=c)
    table_recipe("alloy_frame", 1, ["LSL", "S S", "LSL"], L="bronze_plate", S="iron_stick")
    table_recipe("assembly_hall", 1, ["LCL", "GBG", "LCL"], L="bronze_plate", C=c, G=g, B="blueprint")
    table_recipe("boiler", 1, ["LIL", "IFI"], L="bronze_plate", I="pipe", F="stone_furnace")
    table_recipe("steam_engine", 1, ["LGL", "GIG", "LGL"], L="bronze_plate", G=g, I="pipe")
    table_recipe("offshore_pump", 1, ["LIL", " G "], L="bronze_plate", I="pipe", G=g)
    table_recipe("lab", 1, ["CGC", "GBG", "CGC"], C=c, G=g, B="transport_belt")
    table_recipe("magazine", 1, ["PP", "PP"], P=p)
    table_recipe("gun_turret", 1, ["PCP", "GPG", "GCG"], P=p, G=g, C="copper_plate")
    table_recipe("pistol", 1, ["PPC", " CP"], P=p, C="copper_plate")
    table_recipe("submachine_gun", 1, ["GPP", "CGP", " CG"], P=p, G=g, C="copper_plate")
    table_recipe("shotgun", 1, ["PPG", "CCW"], P=p, G=g, C="copper_plate", W="minecraft:stripped_oak_log")
    table_recipe("shotgun_shells", 1, ["CC", "PP"], P=p, C="copper_plate")
    table_recipe("grenade", 1, [" P ", "OOO", "POP"], P=p, O="minecraft:coal")
    table_recipe("wall", 1, ["BBB", "BB "], B="stone_brick")
    table_recipe("repair_kit", 1, ["CGC"], C=c, G=g)
    table_recipe("pollution_meter", 1, [" S ", "PCP", " P "], S="iron_stick", P=p, C=c)
    table_recipe("red_science", 1, ["G", "P"], G=g, P="copper_plate")
    table_recipe("small_pole", 2, ["WSW", " S ", " S "], W=w, S="minecraft:stick")
    for out, n, one in (("iron_stick", 2, p), ("copper_cable", 2, "copper_plate")):
        write(DATA / ID / f"recipe/table/{out}.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
              "ingredients": [ingredient(one)], "result": {"id": name(out), "count": n}})
    write(DATA / ID / "recipe/table/blueprint.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
          "ingredients": [{"item": "minecraft:paper"}, {"item": "minecraft:paper"}, {"tag": "c:dyes/blue"}], "result": {"id": name("blueprint"), "count": 1}})
    # Tin smelts in vanilla furnaces too, so the first bronze needs no special start.
    write(DATA / ID / "recipe/table/tin_plate.json", {"type": "minecraft:smelting", "category": "misc", "cookingtime": 200,
          "experience": 0.5, "ingredient": ingredient("raw_tin"), "result": {"id": name("tin_plate")}})


def technologies():
    for file, (_, requires, red, green, units, seconds, unlocks, lab_speed, *more) in TECHNOLOGIES.items():
        blue, recipes = (more + [0, []][len(more):])
        science = {name(k): n for k, n in (("red_science", red), ("green_science", green), ("blue_science", blue)) if n}
        write(DATA / ID / f"{ID}/technology/{file}.json", {
            "icon": name(ICONS.get(file) or (unlocks[0] if unlocks else "lab")), "requires": [name(r) for r in requires], "science": science, "units": units,
            "seconds": seconds, "unlocks": [name(u) for u in unlocks]} | ({"lab_speed": lab_speed} if lab_speed else {}) | ({"recipes": [name(r) for r in recipes]} if recipes else {}))


def tags_and_loot():
    for item, tag in TAGS.items():
        write(DATA / f"c/tags/item/{tag}.json", {"values": [name(item)]})
        kind = tag.split("/")[0]
        path = DATA / f"c/tags/item/{kind}.json"
        values = json.loads(path.read_text())["values"] if path.exists() else []
        write(path, {"values": values + [f"#c:{tag}"]})
    blocks = [name(m) for m in MACHINES if m != "wooden_chest"] + [f"{ID}:{d}_deposit" for d in DEPOSITS] + [name(b) for b in (*FLOORS, "ash_rock")]
    write(DATA / "minecraft/tags/block/mineable/pickaxe.json", {"values": blocks})
    write(DATA / "minecraft/tags/block/mineable/axe.json", {"values": [name("wooden_chest"), name("nest"), name("nest_crust")]})
    write(DATA / "minecraft/tags/block/mineable/shovel.json", {"values": [name("oily_ground"), name("ash")]})
    for m in [*MACHINES, "oily_ground", *FLOORS, *GROUND]:
        write(DATA / ID / f"loot_table/blocks/{m}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": name(m)}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def enemies():
    """What enemies break, where nests grow and what kills by turret."""
    tags = DATA / ID / "tags/block"
    write(tags / "enemies_break.json", {"values": [f"#minecraft:{t}" for t in (
        "planks", "wooden_stairs", "wooden_slabs", "wooden_doors", "wooden_fences", "fence_gates", "wooden_trapdoors", "doors", "walls", "wool", "beds")]
        + ["#c:glass_blocks", "#c:glass_panes", "#c:chests", "#c:player_workstations/crafting_tables", "#c:player_workstations/furnaces", "#c:barrels"]})
    write(tags / "nest_ground.json", {"values": [f"#minecraft:{t}" for t in ("dirt", "sand", "terracotta", "base_stone_overworld", "snow")]
                                      + ["minecraft:gravel", "minecraft:sandstone", "minecraft:red_sandstone", name("ash"), name("ash_rock")]})
    write(DATA / ID / "damage_type/bullet.json", {"message_id": f"{ID}.bullet", "scaling": "never", "exhaustion": 0.1})
    for kind in ("shot", "blast", "flame", "poison", "acid"):
        write(DATA / ID / f"damage_type/{kind}.json", {"message_id": f"{ID}.{kind}", "scaling": "when_caused_by_living_non_player", "exhaustion": 0.1}
              | ({"effects": "burning"} if kind == "flame" else {}))
    types = DATA / "minecraft/tags/damage_type"
    for tag, kinds in {"no_knockback": ("bullet", "shot", "flame", "poison", "acid"), "is_projectile": ("shot", "acid"), "is_explosion": ("blast",),
                       "is_fire": ("flame",), "bypasses_armor": ("flame", "poison"), "bypasses_shield": ("flame", "poison")}.items():
        write(types / f"{tag}.json", {"values": [name(k) for k in kinds]})
    write(DATA / "minecraft/tags/entity_type/arthropod.json", {"values": [name(e) for e in ENEMIES]})


def links():
    """What the machines need to know about blocks of Minecraft and other mods."""
    write(DATA / ID / "tags/block/inserters_reach_all_sides.json", {
        "values": [f"minecraft:{b}" for b in ("furnace", "blast_furnace", "smoker", "brewing_stand")]})
    # Other mods put their own steam and oil into the same tags.
    for fluid in FLUIDS:
        if fluid != "water":
            write(DATA / f"c/tags/fluid/{fluid}.json", {"values": [f"{ID}:{fluid}"]})
    write(DATA / "c/tags/fluid/gaseous.json", {"values": [f"{ID}:{gas}" for gas in ("steam", "hot_steam", "used_steam", "petroleum_gas")]})


def worldgen():
    write(DATA / ID / "worldgen/configured_feature/deposits.json", {"type": f"{ID}:deposits", "config": {}})
    write(DATA / ID / "worldgen/placed_feature/deposits.json", {"feature": f"{ID}:deposits", "placement": []})
    write(DATA / ID / "neoforge/biome_modifier/deposits.json", {
        "type": "neoforge:add_features", "biomes": "#minecraft:is_overworld", "features": f"{ID}:deposits", "step": "underground_ores"})
    ashen_craters()


def ashen_craters():
    """Grey land with craters and dead trees. TerraBlender puts it into the world, but the biome is there without it, too."""
    def placed(file, *placement):
        write(DATA / ID / f"worldgen/placed_feature/{file}.json", {"feature": f"{ID}:{file}", "placement": [*placement, {"type": "minecraft:biome"}]})

    write(DATA / ID / "worldgen/configured_feature/crater.json", {"type": f"{ID}:crater", "config": {}})
    placed("crater", {"type": "minecraft:rarity_filter", "chance": 3}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR_WG"})

    def state(block, **properties):
        return {"type": "minecraft:simple_state_provider", "state": {"Name": block} | ({"Properties": properties} if properties else {})}

    write(DATA / ID / "worldgen/configured_feature/dead_tree.json", {"type": "minecraft:tree", "config": {
        "trunk_provider": state("minecraft:dark_oak_log", axis="y"), "foliage_provider": state("minecraft:air"), "dirt_provider": state(f"{ID}:ash_rock"),
        "trunk_placer": {"type": "minecraft:forking_trunk_placer", "base_height": 4, "height_rand_a": 2, "height_rand_b": 2},
        "foliage_placer": {"type": "minecraft:blob_foliage_placer", "radius": 0, "offset": 0, "height": 0},
        "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 1, "lower_size": 0, "upper_size": 1},
        "decorators": [], "ignore_vines": True, "force_dirt": False}})
    on_ash = {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": [name("ash"), name("ash_rock")]}}
    placed("dead_tree", {"type": "minecraft:rarity_filter", "chance": 2}, {"type": "minecraft:in_square"}, {"type": "minecraft:heightmap", "heightmap": "OCEAN_FLOOR"}, on_ash)
    write(DATA / "minecraft/tags/block/dead_bush_may_place_on.json", {"values": [name("ash"), name("ash_rock")]})
    ores = [f"minecraft:ore_{o}" for o in (
        "dirt gravel granite_upper granite_lower diorite_upper diorite_lower andesite_upper andesite_lower tuff coal_upper coal_lower iron_upper iron_middle iron_small "
        "gold gold_lower redstone redstone_lower diamond diamond_medium diamond_large diamond_buried lapis lapis_buried copper").split()]

    def spawn(kind, weight, least=4, most=4):
        return {"type": f"minecraft:{kind}", "weight": weight, "minCount": least, "maxCount": most}

    write(DATA / ID / "worldgen/biome/ashen_craters.json", {
        "has_precipitation": False, "temperature": 1.2, "downfall": 0.0, "creature_spawn_probability": 0.02,
        "effects": {"sky_color": 0x8E8C8A, "fog_color": 0xA09A94, "water_color": 0x5E6A60, "water_fog_color": 0x2A302C, "grass_color": 0x7A7464, "foliage_color": 0x6E6656,
                    "particle": {"options": {"type": "minecraft:white_ash"}, "probability": 0.008},
                    "mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}},
        "carvers": {"air": ["minecraft:cave", "minecraft:cave_extra_underground"]},
        # The order inside of each step is the one of Minecraft's own biomes, which the game insists on.
        "features": [[f"{ID}:crater"], ["minecraft:lake_lava_underground"], ["minecraft:amethyst_geode"], ["minecraft:monster_room", "minecraft:monster_room_deep"], [], [],
                     [*ores, "minecraft:underwater_magma"], [], ["minecraft:spring_water", "minecraft:spring_lava"],
                     ["minecraft:glow_lichen", "minecraft:patch_dead_bush_badlands", f"{ID}:dead_tree"], []],
        "spawn_costs": {}, "spawners": {
            "monster": [spawn("spider", 100), spawn("zombie", 95), spawn("zombie_villager", 5, 1, 1), spawn("skeleton", 100), spawn("creeper", 100), spawn("slime", 100),
                        spawn("enderman", 10, 1), spawn("witch", 5, 1, 1)],
            "ambient": [spawn("bat", 10, 8, 8)], "underground_water_creature": [spawn("glow_squid", 10, 4, 6)],
            "creature": [], "axolotls": [], "water_creature": [], "water_ambient": [], "misc": []}})
    write(DATA / "minecraft/tags/worldgen/biome/is_overworld.json", {"values": [name("ashen_craters")]})
    write(DATA / "c/tags/worldgen/biome/is_wasteland.json", {"values": [name("ashen_craters")]})
    write(DATA / "c/tags/worldgen/biome/is_dry/overworld.json", {"values": [name("ashen_craters")]})


def test_rooms():
    """Empty rooms for the game tests, as NBT structures."""
    def text(v):
        b = v.encode()
        return struct.pack(">H", len(b)) + b

    def ints(name, values):
        return b"\x09" + text(name) + b"\x03" + struct.pack(">i", len(values)) + b"".join(struct.pack(">i", v) for v in values)

    air = b"\x08" + text("Name") + text("minecraft:air") + b"\x00"
    for file, size in (("empty", [10, 6, 6]), ("large", [15, 12, 15]), ("huge", [21, 20, 21])):
        body = (b"\x0a" + text("") + b"\x03" + text("DataVersion") + struct.pack(">i", 3955) + ints("size", size)
                + b"\x09" + text("palette") + b"\x0a" + struct.pack(">i", 1) + air
                + b"\x09" + text("blocks") + b"\x0a" + struct.pack(">i", 0) + b"\x09" + text("entities") + b"\x0a" + struct.pack(">i", 0) + b"\x00")
        path = DATA / ID / f"structure/{file}.nbt"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(gzip.compress(body, mtime=0))


if __name__ == "__main__":
    for d in (ASSETS, DATA):
        shutil.rmtree(d, ignore_errors=True)
    for step in (belts, inserters, chests, machines, big_machines, nuclear, cards, oil, pipe_fluid, pipes, poles, coupler, defence, nests, skitters, spitters_and_worms, deposits, items, arsenal, language, recipes, technologies, tags_and_loot, enemies, links, worldgen, test_rooms):
        step()
    print(sum(1 for f in ROOT.rglob("*") if f.is_file()), "files")
