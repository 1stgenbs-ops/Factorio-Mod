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
import sys
from pathlib import Path

from PIL import Image, ImageDraw

import armour
import bridges
import combat
import enemies as enemies_look
import giants
import large_machines
import late
import trains
import rockets
import look
import fullpass
import outposts
import ruins
import manual
import robots
import small_machines

ID = "ferroworks"
ROOT = Path(__file__).resolve().parent.parent / "mod/src/main/resources"
ASSETS, DATA = ROOT / "assets" / ID, ROOT / "data"

MACHINES = {
    "transport_belt": "Transport Belt", "fast_transport_belt": "Fast Transport Belt",
    "underground_belt": "Underground Belt", "fast_underground_belt": "Fast Underground Belt",
    "splitter": "Splitter", "fast_splitter": "Fast Splitter",
    "express_transport_belt": "Express Transport Belt", "express_underground_belt": "Express Underground Belt", "express_splitter": "Express Splitter",
    "steel_chest": "Steel Storage Chest", "fluid_pump": "Fluid Pump", "big_pole": "Big Electric Pole", "substation": "Substation",
    "solar_panel": "Solar Panel", "accumulator": "Accumulator",
    "chemical_reactor": "Chemical Reactor Control", "stirrer": "Stirrer",
    "assembly_line": "Assembly Line Control", "line_track": "Line Track", "robot_arm": "Robot Arm",
    "battery_bank": "Battery Bank Control", "battery_cell": "Battery Cell",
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
    "gun_turret": "Gun Turret", "laser_turret": "Laser Turret", "flamethrower_turret": "Flamethrower Turret", "wall": "Reinforced Wall", "bulk_inserter": "Bulk Inserter",
    "steel_casing": "Steel Casing", "firebrick_casing": "Firebrick Casing", "machine_glass": "Machine Glass",
    "blast_furnace": "Blast Furnace Control", "heating_coil": "Heating Coil",
    "distillation_tower": "Distillation Tower Control", "distillation_tray": "Distillation Tray",
    "steam_turbine": "Steam Turbine Control", "turbine_shaft": "Turbine Shaft", "turbine_blade": "Turbine Blade",
    "big_tank": "Big Tank Control",
    "reactor_casing": "Shielded Casing", "nuclear_reactor": "Nuclear Reactor Control", "fuel_channel": "Fuel Channel", "control_rod": "Control Rod",
    "heat_pipe": "Heat Pipe", "heat_exchanger": "Heat Exchanger", "concrete_casing": "Concrete Casing",
    "cooling_tower": "Cooling Tower Control", "cooling_fins": "Cooling Fins", "centrifuge": "Centrifuge",
    "constant_combinator": "Constant Combinator", "arithmetic_combinator": "Arithmetic Combinator", "decider_combinator": "Decider Combinator",
} | late.MACHINES | robots.MACHINES | large_machines.MACHINES | giants.MACHINES | rockets.MACHINES
FLOORS = {"concrete": "Concrete", "hazard_concrete": "Hazard Concrete", "refined_concrete": "Refined Concrete", "refined_hazard_concrete": "Refined Hazard Concrete"}
GROUND = {"ash": "Ash", "ash_rock": "Ash Rock", "rust_soil": "Rust Soil", "rust_rock": "Iron-Stained Rock", "tar": "Tar"}
# title and what is in it, besides an empty one
BARRELS = ("water", "crude_oil", "heavy_oil", "light_oil", "petroleum_gas", "sulfuric_acid", "lubricant")
# name: title, requires, red packs, green packs, units, seconds, unlocks, percent of lab speed, then maybe blue packs, machine recipes, purple and yellow packs
TECHNOLOGIES = {
    "automation": ("Automation", [], 1, 0, 10, 10, ["assembler", "long_inserter"], 0),
    "logistics": ("Logistics", [], 1, 0, 20, 15, ["underground_belt", "splitter"], 0),
    "electric_mining": ("Electric Mining", [], 1, 0, 25, 10, ["electric_drill"], 0),
    "steel_processing": ("Steel Processing", [], 1, 0, 50, 5, ["steel_plate", "steel_chest"], 0),
    "power_coupling": ("Power Coupling", [], 1, 0, 20, 10, ["power_coupler"], 0),
    "gun_turrets": ("Gun Turrets", [], 1, 0, 10, 10, ["gun_turret"], 0),
    "walls": ("Reinforced Walls", [], 1, 0, 10, 10, ["wall"], 0),
    "fast_inserters": ("Fast Inserters", ["automation"], 1, 0, 30, 15, ["fast_inserter"], 0),
    "green_science": ("Green Science", ["automation", "logistics"], 1, 0, 75, 5, ["green_science"], 0),
    "automation_2": ("Automation 2", ["green_science", "steel_processing"], 1, 1, 40, 15, ["assembler_2"], 0),
    "piercing_rounds": ("Piercing Rounds", ["gun_turrets", "green_science", "steel_processing"], 1, 1, 20, 15, ["piercing_magazine"], 0),
    "steel_furnaces": ("Steel Furnaces", ["green_science", "steel_processing"], 1, 1, 50, 15, ["steel_furnace"], 0),
    "lab_speed_1": ("Lab Speed 1", ["green_science"], 1, 1, 60, 20, [], 20),
    "power_distribution": ("Power Distribution", ["green_science", "steel_processing"], 1, 1, 60, 15, ["medium_pole", "big_pole"], 0),
    "logistics_2": ("Logistics 2", ["green_science"], 1, 1, 120, 20, ["fast_transport_belt", "fast_underground_belt", "fast_splitter"], 0),
    "assembly_halls": ("Assembly Halls", ["automation_2"], 1, 1, 60, 20, ["alloy_frame", "assembly_hall"], 0),
    "engines": ("Engines", ["green_science", "steel_processing"], 1, 1, 100, 15, ["engine_unit"], 0),
    "fluid_handling": ("Fluid Handling", ["automation_2", "engines"], 1, 1, 50, 15, ["underground_pipe", "storage_tank", "fluid_pump", "barrel"], 0),
    "oil_gathering": ("Oil Gathering", ["fluid_handling"], 1, 1, 60, 20, ["pumpjack"], 0),
    "oil_processing": ("Oil Processing", ["oil_gathering"], 1, 1, 75, 20, ["oil_refinery", "chemical_plant"], 0, 0, ["chemistry/solid_fuel_from_petroleum_gas"]),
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
    "solar_energy": ("Solar Energy", ["power_distribution"], 1, 1, 250, 30, ["solar_panel"], 0),
    "batteries": ("Batteries", ["sulfur"], 1, 1, 150, 30, ["battery"], 0),
    "accumulators": ("Accumulators", ["batteries", "power_distribution"], 1, 1, 150, 30, ["accumulator"], 0),
    "battery_banks": ("Battery Banks", ["accumulators", "big_machines", "blue_science"], 1, 1, 250, 30, ["battery_bank", "battery_cell"], 0, 1),
    "power_distribution_2": ("Power Distribution 2", ["power_distribution", "blue_science"], 1, 1, 100, 45, ["substation"], 0, 1),
    "lubricant": ("Lubricant", ["advanced_oil"], 1, 1, 50, 30, [], 0, 1, ["chemistry/lubricant"]),
    "electric_engines": ("Electric Engines", ["lubricant"], 1, 1, 50, 30, ["electric_engine_unit"], 0, 1),
    "logistics_3": ("Logistics 3", ["logistics_2", "lubricant"], 1, 1, 300, 15, ["express_transport_belt", "express_underground_belt", "express_splitter"], 0, 1),
    "processing_units": ("Processing Units", ["blue_science"], 1, 1, 300, 30, ["processing_unit"], 0, 1),
    "chemical_reactors": ("Chemical Reactors", ["big_machines", "advanced_oil"], 1, 1, 250, 30, ["chemical_reactor", "stirrer"], 0, 1),
    "assembly_lines": ("Assembly Lines", ["big_machines", "electric_engines", "logistics_3"], 1, 1, 400, 30, ["assembly_line", "line_track", "robot_arm"], 0, 1),
    "lab_speed_2": ("Lab Speed 2", ["lab_speed_1", "blue_science"], 1, 1, 250, 30, [], 30, 1),
    "faster_labs": ("Faster Labs", ["lab_speed_2"], 1, 1, 400, 30, [], 15, 1),
    "stronger_turrets": ("Stronger Turrets", ["piercing_rounds", "blue_science"], 1, 1, 200, 30, [], 0, 1),
    "laser_turrets": ("Laser Turrets", ["gun_turrets", "batteries", "advanced_circuits"], 1, 1, 150, 30, ["laser_turret"], 0, 1),
    "circuit_network": ("Circuit Network", ["advanced_circuits"], 1, 1, 150, 30,
                        ["red_wire", "green_wire", "constant_combinator", "arithmetic_combinator", "decider_combinator"], 0, 1),
    "flamethrower_turrets": ("Flamethrower Turrets", ["gun_turrets", "flamethrower", "engines"], 1, 1, 100, 30, ["flamethrower_turret"], 0, 1),
} | combat.TECHNOLOGIES | armour.TECHNOLOGIES | robots.TECHNOLOGIES | late.TECHNOLOGIES | large_machines.TECHNOLOGIES | giants.TECHNOLOGIES | rockets.TECHNOLOGIES
# These can be researched again and again, for half as much more each time. How much harder turrets hit after each level, in percent.
ENDLESS = {"faster_labs": 0, "stronger_turrets": 20, "richer_mines": 0}
# What stands for a technology that only gives recipes.
ICONS = {"advanced_oil": "oil_refinery", "lubricant": "lubricant_barrel", "stronger_turrets": "gun_turret", "enrichment": "uranium_235", "fuel_recycling": "used_fuel_cell"} | robots.ICONS | late.ICONS | rockets.ICONS
LOCKED = {item for t in TECHNOLOGIES.values() for item in t[6]}
DEPOSITS = {"iron": "raw_iron", "copper": "raw_copper", "coal": "coal", "stone": "cobblestone", "tin": "raw_tin", "uranium": "raw_uranium"}
ITEMS = {
    "pollution_meter": "Pollution Meter", "repair_kit": "Repair Kit", "magazine": "Magazine", "piercing_magazine": "Piercing Magazine",
    "blueprint": "Blueprint", "red_wire": "Red Wire", "green_wire": "Green Wire", "red_science": "Red Science Pack", "green_science": "Green Science Pack", "blue_science": "Blue Science Pack", "raw_tin": "Raw Tin", "stone_brick": "Furnace Brick", "iron_plate": "Iron Plate", "copper_plate": "Copper Plate",
    "tin_plate": "Tin Plate", "bronze_plate": "Bronze Plate", "steel_plate": "Steel Plate", "iron_gear": "Iron Gear",
    "iron_stick": "Iron Stick", "copper_cable": "Copper Wire", "circuit": "Electronic Circuit",
    "plastic": "Plastic Bar", "sulfur": "Sulfur", "solid_fuel": "Solid Fuel", "advanced_circuit": "Advanced Circuit", "engine_unit": "Engine Unit",
    "battery": "Battery", "processing_unit": "Processing Unit", "electric_engine_unit": "Electric Engine Unit", "barrel": "Empty Barrel",
    "raw_uranium": "Raw Uranium", "uranium_235": "Uranium-235", "uranium_238": "Uranium-238", "fuel_cell": "Uranium Fuel Cell", "used_fuel_cell": "Used Fuel Cell",
    "speed_card": "Speed Card 1", "efficiency_card": "Efficiency Card 1", "productivity_card": "Productivity Card 1",
} | combat.ITEMS | armour.ITEMS | robots.ITEMS | late.ITEMS | large_machines.ITEMS | rockets.ITEMS
# title, colour
FLUIDS = {"water": ("Water", (52, 96, 190)), "steam": ("Steam", (222, 224, 230)), "crude_oil": ("Crude Oil", (34, 30, 34)),
          "heavy_oil": ("Heavy Oil", (178, 74, 34)), "light_oil": ("Light Oil", (232, 180, 62)), "petroleum_gas": ("Petroleum Gas", (150, 84, 190)), "hot_steam": ("Superheated Steam", (246, 251, 255)),
          "used_steam": ("Used Steam", (180, 188, 200)), "sulfuric_acid": ("Sulfuric Acid", (216, 224, 74)),
          "lubricant": ("Lubricant", (79, 168, 60))}
ITEMS |= {f"{k}_barrel": f"{FLUIDS[k][0]} Barrel" for k in BARRELS}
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
    for pre, name, step, mark, paint in (("", "", 3, (232, 184, 50), (214, 168, 44)), ("fast_", "fast_", 6, (222, 70, 54), (196, 58, 46)),
                                         ("express_", "express_", 9, (76, 168, 240), (58, 126, 200))):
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
    for name, c, lines in (("wooden_chest", (156, 112, 64), True), ("iron_chest", METAL["iron"], False), ("steel_chest", METAL["steel"], False)):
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
    def gear_face(color, lit, seed):
        img = panel(color, seed)
        draw_gear(ImageDraw.Draw(img), 8, 8, 5, 3.6, 1.6, (196, 196, 200), color)
        return lamp(img, 12, 3, lit)

    a = (96, 120, 150)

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
        img = panel((132, 140, 152), seed)
        d = ImageDraw.Draw(img)
        d.rectangle((2, 2, 13, 13), (30, 32, 38), shade((132, 140, 152), 0.55))
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c != ".":
                    img.putpixel((x + 3, y + 3), (glow if c == "#" else (168, 172, 180)) + (255,))
        save(img, f"block/{name}")
        model(f"block/{name}", {"all": name}, [box((0, 0, 0), (16, 16, 16), "all")])
        variants(name, {"": name})
        item_model(name, name)

    def hole(img, inner):
        d = ImageDraw.Draw(img)
        d.ellipse((4, 4, 11, 11), (92, 94, 100), (60, 60, 66))
        d.ellipse((6, 6, 9, 9), inner)
        return img

    c = (84, 124, 130)
    save(panel(c, 26), "block/offshore_pump")
    save(hole(panel(c, 27), (52, 96, 190)), "block/offshore_pump_port")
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


def sided(name, faces, active, more=(), **textures):
    """A full block with its own picture on every side. active holds the pictures that change while it works. more stands on top of it."""
    for side, img in faces.items():
        save(img, f"block/{name}_{side}")
    for side, img in active.items():
        save(img, f"block/{name}_{side}_on")
    for suffix, on in (("", ()), ("_on", active)):
        model(f"block/{name}{suffix}", {s: f"{name}_{s}" + ("_on" if s in on else "") for s in faces} | textures,
              [box((0, 0, 0), (16, 16, 16), {s: s for s in faces} | {"*": "up"}), *more])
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


def hull_trim():
    """The frame of a hull alone and in white, so that the game can paint it over the frame of a wall in the colour of the machine."""
    for picture, sides in enumerate(("ltrb", "tb", "lr", "")):
        img = Image.new("RGBA", (16, 16))
        d = ImageDraw.Draw(img)
        for i, c in enumerate(((238, 238, 238), (214, 214, 214))):
            j = 15 - i
            if "l" in sides:
                d.line([(i, 0), (i, 15)], shade(c, 1.06) + (255,))
            if "r" in sides:
                d.line([(j, 0), (j, 15)], shade(c, 0.86) + (255,))
        for i, c in enumerate(((238, 238, 238), (214, 214, 214))):
            j = 15 - i
            a, b = (i, j) if sides == "ltrb" else (0, 15)
            if "t" in sides:
                d.line([(a, i), (b, i)], shade(c, 1.07) + (255,))
            if "b" in sides:
                d.line([(a, j), (b, j)], shade(c, 0.76) + (255,))
        for x in range(16):
            for y in range(16):
                near = max(min(x, 15 - x), min(y, 15 - y))
                if picture == 3 and near < 2:
                    img.putpixel((x, y), ((238, 214)[near],) * 3 + (255,))
                elif picture == 0 and x in (1, 14) and y in (1, 14):
                    # The rivets of the wall stay.
                    img.putpixel((x, y), (0, 0, 0, 0))
        save(img, "block/hull_trim" + (f"_{picture}" if picture else ""))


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
    hull_trim()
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
    for name in (*FLOORS, "ash", "ash_rock"):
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


def big_machines_2():
    """Chemical reactor, assembly line and battery bank."""
    bronze = METAL["bronze"]

    def flask(img, d, lit):
        c = (96, 222, 120) if lit else (66, 122, 82)
        d.rectangle((7, 4, 8, 6), (196, 212, 222))
        d.polygon([(7, 7), (8, 7), (11, 11), (4, 11)], c, (196, 212, 222))
        if lit:
            d.point((7, 9), (214, 255, 220))

    def conveyor(img, d, lit):
        c = (255, 206, 88) if lit else (134, 118, 76)
        d.line([(4, 11), (11, 11)], (150, 158, 170))
        for x in (4, 7, 10):
            d.rectangle((x, 9, x + 1, 10), c)
        d.line([(5, 4), (8, 4), (8, 7)], (206, 214, 224))
        d.point((7, 7), (206, 214, 224))
        d.point((9, 7), (206, 214, 224))

    def charge(img, d, lit):
        d.rectangle((5, 5, 10, 11), (36, 42, 50), (150, 158, 170))
        d.rectangle((7, 4, 8, 4), (150, 158, 170))
        for y in (6, 8, 10):
            d.line([(6, y), (9, y)], (88, 240, 208) if lit else (52, 92, 92))

    control("chemical_reactor", "steel_casing", bronze, flask)
    control("assembly_line", "steel_casing", bronze, conveyor)
    control("battery_bank", "steel_casing", bronze, charge)

    # A shaft with six paddles. In a finished reactor the game draws it, because it turns.
    c = (190, 198, 206)
    img = noise(16, c, 0.03, 150)
    d = ImageDraw.Draw(img)
    d.line([(0, 0), (0, 15)], shade(c, 1.12))
    d.line([(15, 0), (15, 15)], shade(c, 0.72))
    save(img, "block/stirrer")
    save(noise(16, bronze, 0.04, 151), "block/stirrer_hub")
    paddles = [box((x, y, 7.5), (x + 5, y + 4, 8.5), "metal") for x in (0.5, 10.5) for y in (2, 10)]
    paddles += [box((7.5, y, z), (8.5, y + 4, z + 5), "metal") for z in (0.5, 10.5) for y in (2, 10)]
    model("block/stirrer", {"metal": "stirrer", "hub": "stirrer_hub"}, [box((7, 0, 7), (9, 16, 9), "metal"), box((6, 5.5, 6), (10, 10.5, 10), "hub"),
        box((2, 7.5, 7.5), (14, 8.5, 8.5), "hub"), box((7.5, 7.5, 2), (8.5, 8.5, 14), "hub"), *paddles])

    # Rollers between two rails.
    save(noise(16, (88, 94, 106), 0.05, 152), "block/line_track")
    img = noise(16, (52, 54, 60), 0.05, 153)
    d = ImageDraw.Draw(img)
    for y in range(1, 16, 4):
        d.rectangle((0, y, 15, y + 1), (150, 156, 166))
        d.line([(0, y + 2), (15, y + 2)], (34, 36, 40))
        d.line([(7, y), (8, y)], (240, 190, 70))
    save(img, "block/line_track_top")
    model("block/line_track", {"side": "line_track", "top": "line_track_top"}, [
        box((2, 3, 0), (14, 6, 16), {"up": "top", "*": "side"}), box((1, 3, 0), (2, 7, 16), "side"), box((14, 3, 0), (15, 7, 16), "side"),
        *(box((x, 0, z), (x + 2, 3, z + 2), "side") for x in (2, 12) for z in (2, 12))])

    # The arm itself moves, so the game draws it on this foot.
    save(panel((232, 158, 44), 154), "block/robot_arm")
    save(panel((66, 70, 80), 155), "block/robot_arm_foot")
    foot = [box((2, 0, 2), (14, 3, 14), "foot"), box((4, 3, 4), (12, 9, 12), "body"), box((5.5, 9, 5.5), (10.5, 12, 10.5), "foot")]
    model("block/robot_arm", {"body": "robot_arm", "foot": "robot_arm_foot"}, foot)
    model("block/robot_arm_item", {"body": "robot_arm", "foot": "robot_arm_foot"}, foot + [
        box((6.5, 12, 6.5), (9.5, 21, 9.5), "body"), box((6.5, 19, -1), (9.5, 22, 9.5), "body"), box((7, 15, -1), (9, 19, 1), "foot")])

    # Cells with a slot in the middle of each side, in which the game lets the charge rise.
    img = noise(16, (58, 66, 78), 0.04, 156)
    d = ImageDraw.Draw(img)
    for x in (0, 15):
        d.line([(x, 0), (x, 15)], (104, 114, 128))
    for y in (0, 15):
        d.line([(0, y), (15, y)], (36, 42, 50))
    for y in (3, 6, 9, 12):
        for x in (2, 11):
            d.line([(x, y), (x + 2, y)], (42, 48, 58))
    d.rectangle((6, 0, 9, 15), (16, 20, 24), (92, 102, 116))
    d.rectangle((7, 0, 8, 15), (22, 30, 34))
    save(img, "block/battery_cell")
    img = noise(16, (74, 84, 98), 0.04, 157)
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, 15, 15), None, (104, 114, 128))
    for x, c in ((3, (206, 70, 58)), (10, (70, 128, 206))):
        d.rectangle((x, 6, x + 2, 9), c, shade(c, 0.6))
    save(img, "block/battery_cell_top")
    model("block/battery_cell", {"side": "battery_cell", "top": "battery_cell_top"}, [box((0, 0, 0), (16, 16, 16), {"up": "top", "down": "top", "*": "side"})])
    for name in ("stirrer", "line_track", "robot_arm", "battery_cell"):
        variants(name, {"": name})
    for name in ("stirrer", "line_track", "battery_cell"):
        item_model(name, name)
    item_model("robot_arm", "robot_arm_item", display={"gui": {"rotation": [30, 225, 0], "translation": [0, -2, 0], "scale": [0.48, 0.48, 0.48]}})


def sun_and_batteries():
    # Dark blue glass in a light frame, tilted a little.
    img = noise(16, (30, 46, 92), 0.08, 160)
    d = ImageDraw.Draw(img)
    for v in (0, 5, 10, 15):
        d.line([(v, 0), (v, 15)], (168, 178, 192))
        d.line([(0, v), (15, v)], (168, 178, 192))
    for x in (1, 6, 11):
        for y in (1, 6, 11):
            d.line([(x + 1, y), (x + 1, y + 3)], (60, 86, 146))
            d.line([(x, y + 2), (x + 2, y)], (92, 126, 192))
    save(img, "block/solar_panel")
    save(noise(16, (132, 140, 152), 0.05, 161), "block/solar_panel_frame")
    model("block/solar_panel", {"glass": "solar_panel", "frame": "solar_panel_frame"}, [
        box((0, 5, 0), (16, 7, 16), {"up": "glass", "*": "frame"}), box((6, 1, 6), (10, 5, 10), "frame"), box((3, 0, 3), (13, 1, 13), "frame")])
    variants("solar_panel", {"": "solar_panel"})
    item_model("solar_panel", "solar_panel")

    c = (104, 112, 124)
    top = panel(c, 162)
    d = ImageDraw.Draw(top)
    for x, k in ((3, METAL["copper"]), (9, METAL["tin"])):
        d.ellipse((x, 5, x + 3, 9), k, shade(k, 0.6))
    save(top, "block/accumulator_top")
    for charge in range(5):
        img = panel(c, 163)
        d = ImageDraw.Draw(img)
        d.rectangle((5, 2, 10, 13), (24, 28, 34), shade(c, 0.6))
        for i in range(4):
            y = 11 - i * 3
            d.rectangle((6, y, 9, y + 1), (88, 240, 208) if i < charge else (44, 54, 60))
        save(img, f"block/accumulator_{charge}")
        posts = [box((x, 13, 6), (x + 3, 16, 9), "post") for x in (3, 10)]
        model(f"block/accumulator_{charge}", {"side": f"accumulator_{charge}", "top": "accumulator_top", "post": "stirrer_hub"},
              [box((1, 0, 1), (15, 13, 15), {"up": "top", "down": "top", "*": "side"}), *posts])
    write(ASSETS / "blockstates/accumulator.json", {"variants": {f"charge={i}": ref(f"accumulator_{i}") for i in range(5)}})
    item_model("accumulator", "accumulator_2")

    # A box between two pipes, with arrows that light up while it pumps.
    c = (84, 112, 150)
    for suffix, glow in (("", (62, 76, 92)), ("_on", (110, 220, 150))):
        img = panel(c, 164)
        d = ImageDraw.Draw(img)
        d.rectangle((3, 2, 12, 13), (30, 34, 42), shade(c, 0.6))
        for y in (3, 8):
            for i in range(4):
                d.line([(7 - i, y + i), (8 + i, y + i)], glow)
        save(img, f"block/fluid_pump_top{suffix}")
        model(f"block/fluid_pump{suffix}", {"side": "fluid_pump", "top": f"fluid_pump_top{suffix}", "pipe": "pipe", "end": "fluid_pump_end"}, [
            box((2, 2, 3), (14, 14, 13), {"up": "top", "north": "end", "south": "end", "*": "side"}),
            box((5, 5, 0), (11, 11, 16), "pipe"), box((4.5, 4.5, 0), (11.5, 11.5, 1.5), "pipe"), box((4.5, 4.5, 14.5), (11.5, 11.5, 16), "pipe")])
    img = panel(c, 165)
    d = ImageDraw.Draw(img)
    for x in (5, 8, 11):
        d.line([(x, 4), (x, 11)], shade(c, 0.55))
    save(img, "block/fluid_pump")
    save(port(panel(c, 166), None), "block/fluid_pump_end")
    variants("fluid_pump", {"active=false": "fluid_pump", "active=true": "fluid_pump_on"})
    item_model("fluid_pump", "fluid_pump")

    c = (134, 142, 150)
    img = panel(c, 169)
    d = ImageDraw.Draw(img)
    for x in range(3, 13, 2):
        d.line([(x, 3), (x, 10)], shade(c, 0.55))
    d.rectangle((6, 12, 9, 13), (232, 190, 60))
    save(img, "block/substation")
    save(panel(shade(c, 0.85), 170), "block/substation_top")
    coils = [box((x, 9, z), (x + 3, 14, z + 3), "coil") for x in (2, 11) for z in (2, 11)]
    model("block/substation", {"side": "substation", "top": "substation_top", "coil": "power_coupler_core", "tip": "insulator"}, [
        box((1, 0, 1), (15, 9, 15), {"up": "top", "*": "side"}), *coils, box((6.5, 9, 6.5), (9.5, 16, 9.5), "tip")])
    variants("substation", {"": "substation"})
    item_model("substation", "substation")


def wild_ground():
    """Rust Flats and Tar Basin."""
    c = (170, 98, 54)
    img = noise(16, c, 0.09, 171)
    rng = random.Random(172)
    for _ in range(16):
        img.putpixel((rng.randrange(16), rng.randrange(16)), (rng.choice([(206, 128, 66), (138, 66, 36)])) + (255,))
    save(img, "block/rust_soil")
    img = noise(16, (138, 84, 62), 0.07, 173)
    d = ImageDraw.Draw(img)
    for x, y, n, k in ((0, 2, 9, (172, 88, 44)), (7, 5, 8, (112, 66, 52)), (2, 8, 7, (190, 104, 50)), (0, 11, 12, (112, 66, 52)), (9, 13, 6, (172, 88, 44))):
        d.line([(x, y), (x + n, y)], k)
        d.line([(x + 1, y + 1), (x + n - 2, y + 1)], shade(k, 0.86))
    save(img, "block/rust_rock")
    # Slow swells on black.
    frames, turn = 16, 2 * math.pi
    img = Image.new("RGBA", (16, 16 * frames))
    for t in range(frames):
        for y in range(16):
            for x in range(16):
                a, b, c = x / 16 * turn, y / 16 * turn, t / frames * turn
                v = math.sin(a + 1.4 * math.sin(b + c)) + 0.7 * math.sin(2 * b + a - c)
                shine = max(0, v - 1.5) * 60
                k = 16 + 5 * v + shine
                img.putpixel((x, y + 16 * t), (round(k + 1), round(k), round(k + 4 + shine * 0.3), 255))
    save(img, "block/tar")
    write(ASSETS / "textures/block/tar.png.mcmeta", {"animation": {"frametime": 9, "interpolate": True}})
    for name in ("rust_soil", "rust_rock", "tar"):
        parent = {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}:block/{name}"}}
        if name == "tar":
            parent = {"parent": "minecraft:block/block", "textures": {"all": f"{ID}:block/tar", "particle": f"{ID}:block/tar"}, "elements": [box((0, 0, 0), (16, 15, 16), "all")]}
        write(ASSETS / f"models/block/{name}.json", parent)
        write(ASSETS / f"blockstates/{name}.json", {"variants": {"": [ref(name, y) for y in TURN.values()]}})
        item_model(name, name)


def cards():
    signs = {"speed": ((86, 170, 240), ["#...#...", "##..##..", ".##..##.", "..##..##", ".##..##.", "##..##..", "#...#..."]),
             "efficiency": ((104, 206, 92), ["....##..", "...##...", "..##....", ".######.", "....##..", "...##...", "..##...."]),
             "productivity": ((246, 168, 56), ["...##...", "...##...", "...##...", "########", "...##...", "...##...", "...##..."])}
    # The better ones have a frame of a finer metal.
    frames = ((58, 64, 74), (112, 124, 140), (176, 138, 58))
    for kind, (color, rows), level in ((k, sign, level) for k, sign in signs.items() for level in (1, 2, 3)):
        img = Image.new("RGBA", (16, 16))
        d = ImageDraw.Draw(img)
        d.rectangle((1, 0, 14, 14), (26, 30, 36))
        d.rectangle((2, 1, 13, 13), frames[level - 1])
        d.line((2, 1, 13, 1), shade(frames[level - 1], 1.5))
        d.line((2, 1, 2, 13), shade(frames[level - 1], 1.35))
        d.rectangle((3, 2, 12, 10), (34, 38, 46))
        for y, row in enumerate(rows):
            for x, c in enumerate(row):
                if c == "#":
                    img.putpixel((4 + x, 3 + y), color + (255,))
        # One light for each level.
        for i in range(3):
            d.rectangle((4 + i * 3, 12, 5 + i * 3, 12), color if i < level else (24, 26, 32))
        for x in range(3, 13, 2):
            d.point((x, 15), (232, 190, 84))
        save(img, f"item/{kind}_card" + (f"_{level}" if level > 1 else ""))


def oil():
    c = (150, 152, 146)

    img = noise(16, (150, 158, 168), 0.04, 69)
    for y in range(16):
        for x, f in ((2, 0.72), (3, 1.14), (4, 1.2), (5, 1.0), (6, 0.74), (9, 0.72), (10, 1.14), (11, 1.2), (12, 0.78)):
            img.putpixel((x, y), shade(img.getpixel((x, y)), f * (0.7 if y % 4 == 0 else 1)) + (255,))
    save(img, "block/refinery_column")

    def tower(lit):
        img = panel(c, 70)
        d = ImageDraw.Draw(img)
        for x, y in ((3, 3), (9, 3), (3, 9), (9, 9)):
            d.ellipse((x, y, x + 3, y + 3), (84, 86, 90), (52, 52, 56))
        return fire(img, (6, 6, 9, 9), True) if lit else img

    sided("oil_refinery", {"north": port(panel(c, 71), "light_oil"), "east": port(panel(c, 72), "petroleum_gas"), "south": port(panel(c, 73), "crude_oil"),
                           "west": port(panel(c, 74), "heavy_oil"), "down": port(panel(c, 75), "water"), "up": tower(False)}, {"up": tower(True)},
          # Two columns of different height, and the stack in which gas burns.
          [box((2.5, 16, 2.5), (6.5, 23, 6.5), "column"), box((2.5, 16, 9), (6.5, 20.5, 13), "column"), box((2, 18, 2), (7, 19, 7), "pipe"), box((4, 19, 6), (5, 20, 10), "pipe"),
           box((11.75, 16, 11.75), (13.25, 24.5, 13.25), "pipe"), box((11.25, 23, 11.25), (13.75, 24.6, 13.75), "column")], column="refinery_column", pipe="pipe")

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
    # Stains with ragged edges that go on in the next block.
    spots = [(rng.uniform(0, 16), rng.uniform(0, 16), rng.uniform(1.4, 3.4)) for _ in range(6)]
    for y in range(16):
        for x in range(16):
            v = max(1 - math.hypot((x - sx + 8) % 16 - 8, (y - sy + 8) % 16 - 8) / r for sx, sy, r in spots) + rng.uniform(-0.18, 0.18)
            if v > 0:
                soil.putpixel((x, y), shade((42, 37, 35) if v < 0.3 else (29, 26, 28), rng.uniform(0.9, 1.1)) + (255,))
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
        write(ASSETS / f"blockstates/{name}.json", {"variants": {"": [ref(name, y) for y in TURN.values()] if name == "oily_ground" else ref(name)}})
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


def circuits():
    """Circuit wires and combinators: dark steel boxes with a screen and status lights."""
    steel = (62, 67, 76)
    body = look.frame(steel, 77, 2)
    save(body, "block/combinator")
    top = look.frame((52, 57, 66), 78, 1, rivets=False)
    save(top, "block/combinator_top")
    for name, c in (("combinator_screen", (30, 60, 70)), ("combinator_red", (217, 59, 59)), ("combinator_green", (53, 184, 75)),
                    ("combinator_led_off", (40, 44, 50)), ("combinator_led", (250, 210, 70)), ("combinator_arrow", (200, 206, 214))):
        img = Image.new("RGBA", (16, 16), c + (255,))
        d = ImageDraw.Draw(img)
        if name == "combinator_screen":
            for y in range(3, 14, 3):
                d.line((2, y, 13, y), (70, 190, 200))
        save(img, "block/" + name)
    for kind, mark in (("constant_combinator", "combinator_led"), ("arithmetic_combinator", "combinator_red"), ("decider_combinator", "combinator_green")):
        for suffix, led in (("", "combinator_led_off"), ("_on", "combinator_led")):
            els = [box((1, 0, 1), (15, 3, 15), {"up": "top", "*": "base"}),
                   box((2, 3, 2), (14, 10, 14), {"up": "top", "north": "screen", "*": "base"}),
                   # Input at the back, output at the front.
                   box((6, 3, 14), (10, 6, 15.5), mark),
                   box((6, 3, 0.5), (10, 6, 2), "arrow"),
                   look.glow(box((12, 10, 3), (13.5, 11, 4.5), "led")) if suffix else box((12, 10, 3), (13.5, 11, 4.5), "led"),
                   box((3, 10, 4), (8, 11, 12), "screen")]
            model("block/" + kind + suffix, {"base": "combinator", "top": "combinator_top", "screen": "combinator_screen", "arrow": "combinator_arrow",
                                             "led": led, mark: mark}, els)
        variants(kind, {"active=false": kind, "active=true": kind + "_on"})
        item_model(kind, kind)
    for name, c in (("red_wire", (217, 59, 59)), ("green_wire", (53, 184, 75))):
        img = Image.new("RGBA", (16, 16))
        d = ImageDraw.Draw(img)
        dark = tuple(int(v * 0.55) for v in c)
        # A coil of wire with two ends.
        d.ellipse((2, 3, 13, 14), dark + (255,), (20, 22, 26, 255))
        d.ellipse((4, 5, 11, 12), c + (255,), dark + (255,))
        d.ellipse((6, 7, 9, 10), (0, 0, 0, 0))
        d.line((12, 4, 15, 1), c + (255,), 2)
        d.line((1, 13, 3, 15), dark + (255,), 2)
        save(img, "item/" + name)
        item_model(name)


def circuit_recipes():
    by_hand("red_wire", 2, {"copper_cable": 1, "minecraft:redstone": 1})
    by_hand("green_wire", 2, {"copper_cable": 1, "circuit": 1})
    table_recipe("constant_combinator", 1, [" C ", "CRC", "SSS"], C="circuit", R="minecraft:redstone", S="steel_plate")
    table_recipe("arithmetic_combinator", 1, [" C ", "CAC", "SSS"], C="circuit", A="advanced_circuit", S="steel_plate")
    table_recipe("decider_combinator", 1, [" C ", "CAC", "SSS"], C="circuit", A="advanced_circuit", S="steel_plate")


def special_turrets():
    """Laser turrets and flamethrower turrets: a base, a ring that turns, and the part that shoots is drawn by the game."""
    steel = (70, 76, 86)
    base = look.frame(steel, 60, 2)
    look.rect(base, 3, 12, 12, 13, (60, 150, 210))
    save(base, "block/laser_turret")
    top = look.frame((58, 64, 76), 61, 1, rivets=False)
    d = ImageDraw.Draw(top)
    d.ellipse((3, 3, 12, 12), (40, 70, 100), (30, 40, 56))
    d.ellipse((5, 5, 10, 10), (90, 190, 240), (50, 110, 160))
    save(top, "block/laser_turret_top")
    body = [box((1, 0, 1), (15, 3, 15), {"up": "top", "*": "base"}),
            box((3, 3, 3), (13, 6, 13), {"up": "top", "*": "base"}),
            box((4, 6, 4), (12, 9, 12), {"up": "lens", "*": "base"}),
            # Capacitor cells on the corners.
            box((1.5, 3, 1.5), (4, 8, 4), "cell"), box((12, 3, 1.5), (14.5, 8, 4), "cell"),
            box((1.5, 3, 12), (4, 8, 14.5), "cell"), box((12, 3, 12), (14.5, 8, 14.5), "cell")]
    for suffix, lens in (("", "laser_lens_off"), ("_on", "laser_lens")):
        tex = {"base": "laser_turret", "top": "laser_turret_top", "lens": lens, "cell": "laser_cell"}
        els = [look.glow(e) if suffix and e["faces"].get("up", {}).get("texture") == "#lens" else e for e in body]
        model("block/laser_turret" + suffix, tex, els)
    variants("laser_turret", {"active=false": "laser_turret", "active=true": "laser_turret_on"})
    model("block/laser_turret_item", {"base": "laser_turret", "top": "laser_turret_top", "lens": "laser_lens", "cell": "laser_cell", "arm": "arm"},
          body + [box((5.5, 9, 5.5), (10.5, 13, 10.5), "base"), box((6.5, 10, 1), (9.5, 12.5, 6), "arm"),
                  look.glow(box((6.8, 10.3, 0.4), (9.2, 12.2, 1.1), "lens"))])
    item_model("laser_turret", "laser_turret_item")

    tank = look.frame((120, 72, 40), 62, 2)
    for y in (5, 9):
        look.rect(tank, 2, y, 13, y, (70, 42, 26))
    save(tank, "block/flamethrower_turret")
    top = look.frame((104, 64, 38), 63, 1, rivets=False)
    ImageDraw.Draw(top).ellipse((4, 4, 11, 11), (60, 60, 64), (40, 40, 42))
    save(top, "block/flamethrower_turret_top")
    body = [box((1, 0, 1), (15, 2, 15), {"up": "top", "*": "frame"}),
            # The tank of oil.
            box((2, 2, 4), (14, 10, 14), {"up": "top", "*": "tank"}),
            box((1.5, 3, 3.5), (14.5, 4, 14.5), "frame"), box((1.5, 8, 3.5), (14.5, 9, 14.5), "frame"),
            # Pipe collars on every side, where pipes connect.
            box((6, 3, 0), (10, 7, 2), "collar"), box((6, 3, 14), (10, 7, 16), "collar"),
            box((0, 3, 6), (2, 7, 10), "collar"), box((14, 3, 6), (16, 7, 10), "collar"),
            # The swivel.
            box((5, 10, 5), (11, 12, 11), {"up": "top", "*": "frame"})]
    for suffix, flame in (("", "pilot_off"), ("_on", "pilot_flame")):
        tex = {"tank": "flamethrower_turret", "top": "flamethrower_turret_top", "frame": "machine_frame", "collar": "pipe", "pilot": flame}
        els = body + [box((7, 12, 6), (9, 13.5, 8), "pilot")]
        if suffix:
            els[-1] = look.glow(els[-1])
        model("block/flamethrower_turret" + suffix, tex, els)
    variants("flamethrower_turret", {"active=false": "flamethrower_turret", "active=true": "flamethrower_turret_on"})
    model("block/flamethrower_turret_item", {"tank": "flamethrower_turret", "top": "flamethrower_turret_top", "frame": "machine_frame",
                                            "collar": "pipe", "pilot": "pilot_flame", "arm": "arm"},
          body + [box((6, 12, 5), (10, 14.5, 10), "frame"), box((6.8, 12.4, 0.5), (9.2, 14, 5), "arm"),
                  look.glow(box((7.2, 14, 1), (8.8, 15.2, 2.2), "pilot"))])
    item_model("flamethrower_turret", "flamethrower_turret_item")

    for name, c in (("laser_lens", (120, 220, 255)), ("laser_lens_off", (40, 70, 96)), ("laser_beam", (150, 225, 255)),
                    ("pilot_flame", (255, 170, 50)), ("pilot_off", (70, 50, 40)), ("laser_cell", (48, 96, 150))):
        img = Image.new("RGBA", (16, 16), c + (255,))
        look.rect(img, 0, 0, 15, 0, look.shade(c, 1.3))
        look.rect(img, 0, 15, 15, 15, look.shade(c, 0.7))
        save(img, f"block/{name}")


def deposits():
    """Nuggets with a lit top and a shadow, in dark rock, so that the ore stands out from far away."""
    colors = {"iron": (212, 178, 158), "copper": (222, 116, 66), "coal": (34, 33, 38), "stone": (214, 196, 156), "tin": (216, 226, 220), "uranium": (122, 220, 70)}
    for i, (kind, _) in enumerate(DEPOSITS.items()):
        rock = (112, 112, 113) if kind not in ("stone", "coal") else (136, 124, 104) if kind == "stone" else (128, 126, 122)
        img, c = noise(16, rock, 0.08, 30 + i), colors[kind]
        for n, (cx, cy, w) in enumerate(((3, 2, 3), (10, 1, 4), (6, 6, 3), (13, 6, 3), (1, 9, 3), (9, 10, 4), (4, 13, 3), (13, 13, 3))):
            for x in range(w):
                for y in range(3):
                    if (y == 0 and x == w - 1) or (y == 2 and x == 0):
                        continue
                    k = shade(c, (1.2 if kind != "coal" else 1.9, 1, 0.66)[y] * (0.8 if x == w - 1 else 1) * (0.94 + 0.03 * ((n * 5 + i) % 5)))
                    img.putpixel(((cx + x) % 16, (cy + y) % 16), k + (255,))
            for x in range(1, w):
                img.putpixel(((cx + x) % 16, (cy + 3) % 16), shade(rock, 0.58) + (255,))
        name = f"{kind}_deposit"
        save(img, f"block/{name}")
        write(ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{ID}:block/{name}"}})
        write(ASSETS / f"blockstates/{name}.json", {"variants": {"": ref(name)}})
        item_model(name, name)


# ---- Items ----

def pixels(rows, colors):
    """A picture from rows of digits, each of which stands for one of the colours."""
    colors = [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for c in colors.split()]
    img = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".":
                img.putpixel((x, y), colors[int(c)])
    return img


IRON_GEAR = [
    "......0000......", "......4444......",
    "..004004400300..", "..044444433330..",
    "..444334422333..", "..043440033230..",
    "0404340..0322020", "044440....022220",
    "044440....022220", "0403230..0222020",
    "..032330022220..", "..333222222222..",
    "..033322222220..", "..003002200200..",
    "......2222......", "......0000......"]
IRON_STICK = [
    "..........000...", ".........03210..",
    "........03210...", ".......03210.00.",
    "......03210.0320", ".....03210.03210",
    "....03210.03210.", "...03210.03210..",
    "..03210.03210...", ".03210.03210....",
    "03210.03210.....", "0210.03210......",
    ".00.03210.......", "...03210........",
    "...0210.........", "....00.........."]
COPPER_WIRE = [
    "................", "..0000....0000..",
    ".04420....04420.", ".04220000002220.",
    ".04205653102220.", ".04206533102220.",
    ".04205311302220.", ".04205653102220.",
    ".04206533102220.", ".04205311302220.",
    ".04205653102220.", ".04206533102220.",
    ".04220000002220.", ".02220..5.02220.",
    "..0000..35.0000.", ".........355...."]
MAGAZINE = [
    "................", "...776.444450...",
    "..7766.4445540..", "...000000000000.",
    "...032222222210.", "...032888888210.",
    "...032888888210.", "...03222222210..",
    "...03202020210..", "..03222222210...",
    "..03202020210...", "..0322222210....",
    ".03202020210....", ".0322222210.....",
    ".0000000000.....", "................"]
URANIUM_235 = [
    ".......2........", "....2..4...2....",
    ".....200000.....", "....007655002...",
    "...00765555300..", "..0076655553300.",
    "..0766555553310.", ".205655555333102",
    "4405555555333104", ".205555553331102",
    "..0355553333110.", "..0033533331100.",
    "...00333331100..", "....001111100...",
    ".....2000002....", "....2...4...2..."]
URANIUM_238 = [
    "................", "................",
    "......00000.....", "....00433330....",
    "...0443332220...", "..043332222210..",
    "..0332222211110.", ".04322200221110.",
    ".03222022022110.", ".03222222221110.",
    ".02222112211110.", ".0021111111110..",
    "..001111111000..", "...000000000....",
    "................", "................"]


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

    # A thick sheet, seen from above. Each metal has a stamp of its own, so that the colour is not all that tells them apart.
    # u and v go from 0 to 1 along the sheet and across it.
    stamps = {"iron": lambda u, v: abs(u - v) < 0.07, "copper": lambda u, v: 0.2 < max(abs(u - 0.5), abs(v - 0.5)) < 0.31,
              "tin": lambda u, v: 0.2 < v < 0.8 and (abs(u - 0.34) < 0.07 or abs(u - 0.66) < 0.07), "bronze": lambda u, v: 0.16 < math.hypot(u - 0.5, v - 0.5) < 0.3,
              "steel": lambda u, v: 0.1 < u < 0.9 and 0.1 < v < 0.9 and (int(u * 10) + int(v * 7)) % 3 == 0}
    plate = {"iron": (184, 192, 202), "copper": (216, 114, 68), "tin": (220, 228, 218), "bronze": (200, 150, 60), "steel": (98, 110, 130)}
    for metal, c in plate.items():
        img, d = blank()
        for low in (3, 2, 1, 0):
            for y in range(16):
                for x in range(16):
                    dx, dy = x + 0.5 - 0.4, y + 0.5 - 7.6 - low
                    u, v = (dx * 4.6 - dy * 6.6) / 69, (dx * 4.8 + dy * 8.4) / 69
                    if not (0 <= u <= 1 and 0 <= v <= 1):
                        continue
                    f = 0.4 if low == 3 else 0.62 if low == 2 else 0.74
                    if low == 0:
                        f = 1.32 if v < 0.12 else 1.18 if u < 0.09 else 0.8 if v > 0.88 or u > 0.92 else 0.74 if stamps[metal](u, v) else 1.02
                    img.putpixel((x, y), shade(c, f) + (255,))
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
    save(pixels(IRON_GEAR, "3f444d 595f6b 868c96 b0b6c0 d6dae2"), "item/iron_gear")
    save(pixels(IRON_STICK, "3f444d 838a96 b2b8c2 e4e8ee"), "item/iron_stick")
    save(pixels(COPPER_WIRE, "3d2716 7a2f12 8a5a30 c9582a b07a45 f08a4c ffc08a"), "item/copper_cable")
    img, d = blank()
    d.rectangle((2, 3, 13, 12), (62, 142, 66), (36, 88, 42))
    d.rectangle((6, 6, 9, 9), (44, 44, 50), (24, 24, 28))
    for x in (4, 11):
        d.line([(x, 5), (x, 10)], METAL["copper"])
    d.line([(4, 5), (6, 7)], (214, 190, 80))
    d.line([(9, 8), (11, 10)], (214, 190, 80))
    save(img, "item/circuit")
    for kind, c in (("red", (206, 62, 56)), ("green", (72, 176, 82)), ("blue", (66, 128, 214)), ("purple", (164, 78, 204)), ("yellow", (234, 196, 58))):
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
    for name, tip, dark, stripe in (("magazine", "d47a3c", "9a4a22", "e8b84a"), ("piercing_magazine", "d83a34", "8c1f1c", "d83a34"), ("uranium_magazine", "a6f552", "4a9a1e", "a6f552")):
        save(pixels(MAGAZINE, f"1e2224 3b4245 59625f 7a8581 c8952e f5cf6b {dark} {tip} {stripe}"), f"item/{name}")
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
    save(pixels(URANIUM_235, "2c5a14 4a9a1e 5f9a34 6fce2c 93e04a a6f552 e0ff9e f4ffd8"), "item/uranium_235")
    save(pixels(URANIUM_238, "16211a 314036 465a4b 647a69 8fa394"), "item/uranium_238")
    for name, k in (("fuel_cell", (142, 244, 82)), ("used_fuel_cell", (74, 82, 70))):
        img, d = blank()
        d.rectangle((4, 1, 11, 14), (132, 138, 148), (72, 76, 86))
        d.line([(5, 2), (5, 13)], (178, 184, 194))
        d.rectangle((6, 4, 9, 11), k, shade(k, 0.5))
        for y in (6, 9):
            d.line([(6, y), (9, y)], shade(k, 0.6))
        save(img, f"item/{name}")
    img, d = blank()
    d.rectangle((4, 4, 11, 14), (70, 78, 90), (40, 46, 54))
    d.rectangle((5, 5, 10, 7), METAL["copper"])
    d.rectangle((6, 2, 9, 3), (196, 204, 212), (120, 126, 134))
    d.line([(5, 8), (5, 13)], (112, 122, 136))
    d.line([(6, 10), (9, 10)], (88, 240, 208))
    d.line([(7, 9), (7, 11)], (88, 240, 208))
    save(img, "item/battery")
    img, d = blank()
    d.rectangle((2, 2, 13, 13), (44, 84, 176), (24, 46, 108))
    d.rectangle((5, 5, 10, 10), (40, 42, 50), (190, 198, 210))
    d.rectangle((7, 7, 8, 8), (120, 220, 255))
    for v in (4, 7, 10):
        for a, b in (((v, 3), (v, 4)), ((v, 11), (v, 12)), ((3, v), (4, v)), ((11, v), (12, v))):
            d.line([a, b], (232, 196, 86))
    save(img, "item/processing_unit")
    img, d = blank()
    d.rectangle((2, 5, 11, 12), (92, 104, 122), (52, 60, 72))
    for x in (4, 6, 8):
        d.line([(x, 6), (x, 11)], METAL["copper"])
    d.rectangle((12, 8, 14, 9), (206, 212, 220))
    d.rectangle((4, 13, 9, 13), (52, 60, 72))
    d.rectangle((4, 3, 7, 4), (232, 190, 60), (150, 118, 40))
    save(img, "item/electric_engine_unit")
    for name in ("barrel", *(f"{k}_barrel" for k in BARRELS)):
        img, d = blank()
        c = (138, 146, 158)
        d.rectangle((3, 2, 12, 14), c, shade(c, 0.5))
        d.line([(4, 3), (4, 13)], shade(c, 1.3))
        d.line([(11, 3), (11, 13)], shade(c, 0.75))
        if name != "barrel":
            k = FLUIDS[name.removesuffix("_barrel")][1]
            d.rectangle((4, 6, 11, 10), k)
            d.line([(4, 6), (4, 10)], tuple(min(255, v + 50) for v in k))
            d.rectangle((5, 1, 10, 2), k, shade(k, 0.6))
        for y in (5, 11):
            d.line([(3, y), (12, y)], shade(c, 0.6))
        save(img, f"item/{name}")
    for name in ITEMS:
        item_model(name)


# What it is: subtitle, and sounds of Minecraft with their volume and pitch, one of which is played at a time.
SOUNDS = {
    "machine.furnace": ("Furnace crackles", [("block.furnace.fire_crackle", 0.6, 0.9)]),
    "machine.electric_furnace": ("Electric furnace hums", [("block.beacon.ambient", 0.16, 1.7)]),
    "machine.boiler": ("Boiler hisses", [("block.blastfurnace.fire_crackle", 0.6, 0.7), ("block.lava.extinguish", 0.07, 0.6)]),
    "machine.drill": ("Drill grinds", [("block.stone.break", 0.35, 0.6), ("block.deepslate.break", 0.35, 0.7), ("block.grindstone.use", 0.07, 0.6)]),
    "machine.steam_engine": ("Steam engine chugs", [("block.piston.extend", 0.16, 0.6), ("block.piston.contract", 0.16, 0.55)]),
    "machine.oil_refinery": ("Refinery bubbles", [("block.bubble_column.upwards_ambient", 0.3, 0.6), ("block.blastfurnace.fire_crackle", 0.6, 0.6)]),
    "machine.chemical_plant": ("Chemical plant bubbles", [("block.brewing_stand.brew", 0.35, 0.8)]),
    "machine.centrifuge": ("Centrifuge whirs", [("block.beacon.ambient", 0.3, 2.0)]),
    "machine.assembler": ("Assembler clanks", [("block.piston.extend", 0.1, 1.7), ("block.piston.contract", 0.1, 1.6), ("block.iron_trapdoor.close", 0.12, 1.8), ("block.chain.place", 0.25, 1.2)]),
    "machine.lab": ("Lab bubbles", [("block.brewing_stand.brew", 0.18, 1.5), ("block.amethyst_block.resonate", 0.2, 1.2)]),
    "machine.pumpjack": ("Pumpjack creaks", [("block.piston.contract", 0.2, 0.5), ("block.chain.step", 0.5, 0.5)]),
    "machine.fluid_pump": ("Pump runs", [("block.beacon.ambient", 0.2, 1.4)]),
    "enemy.skitter.ambient": ("Skitter hisses", [("entity.spider.ambient", 0.7, 0.55), ("entity.ravager.ambient", 0.25, 1.5)]),
    "enemy.skitter.hurt": ("Skitter shrieks", [("entity.spider.hurt", 0.8, 0.6), ("entity.zoglin.hurt", 0.4, 1.4)]),
    "enemy.skitter.death": ("Skitter dies", [("entity.spider.death", 0.9, 0.55), ("entity.ravager.hurt", 0.4, 1.3)]),
    "enemy.skitter.attack": ("Skitter bites", [("entity.phantom.bite", 0.8, 0.7), ("entity.hoglin.attack", 0.5, 1.2)]),
    "enemy.skitter.step": ("Skitter runs", [("entity.spider.step", 0.25, 0.8)]),
    "enemy.spitter.ambient": ("Spitter gurgles", [("entity.spider.ambient", 0.6, 0.7), ("entity.drowned.ambient_water", 0.4, 0.7)]),
    "enemy.spitter.hurt": ("Spitter shrieks", [("entity.spider.hurt", 0.8, 0.75), ("entity.drowned.hurt", 0.5, 0.8)]),
    "enemy.spitter.death": ("Spitter dies", [("entity.spider.death", 0.9, 0.7), ("entity.drowned.death", 0.5, 0.7)]),
    "enemy.spitter.attack": ("Spitter spits", [("entity.llama.spit", 1.0, 0.65)]),
    "enemy.spitter.step": ("Spitter runs", [("entity.spider.step", 0.2, 0.9)]),
    "enemy.worm.ambient": ("Worm rumbles", [("entity.ravager.ambient", 0.7, 0.55), ("entity.hoglin.ambient", 0.6, 0.5)]),
    "enemy.worm.hurt": ("Worm bellows", [("entity.ravager.hurt", 0.8, 0.65), ("entity.hoglin.hurt", 0.7, 0.55)]),
    "enemy.worm.death": ("Worm dies", [("entity.ravager.death", 1.0, 0.55)]),
    "enemy.worm.attack": ("Worm spits", [("entity.llama.spit", 1.0, 0.5)]),
    "enemy.worm.step": ("Worm stirs", [("block.gravel.step", 0.3, 0.6)]),
} | robots.SOUNDS


def sounds():
    write(ASSETS / "sounds.json", {name: {"subtitle": f"subtitles.{ID}.{name}", "sounds": [
        {"name": f"minecraft:{event}", "type": "event", "volume": volume, "pitch": pitch} for event, volume, pitch in events]} for name, (_, events) in SOUNDS.items()})


# What machines say about themselves, see Reason.java. %s is an item or a fluid.
STATES = {
    "working": "Working", "shooting": "Shooting", "watching": "Watching for enemies", "idle": "Idle", "no_input": "Waiting for ingredients",
    "output_full": "Output is full", "no_sun": "No sunlight", "not_needed": "Ready, no power is needed", "steam_full": "Full, nobody uses the steam",
    "fluid_full": "No room for more fluid", "nothing_to_smelt": "Nothing to smelt", "nothing_to_take": "Nothing to pick up",
    "nothing_to_pump": "Nothing to pump", "ore_full": "No room for the ore", "missing": "Needs %s", "missing_fluid": "Needs %s",
    "full_of": "Full of %s", "full_of_fluid": "Full of %s", "no_room": "No room for %s"}

# The same for what does not pass by itself, with a hint for the player. %s in a hint is the key of the research screen.
TROUBLES = {
    "no_pole": ("No pole in reach", "Place a power pole near it"),
    "no_power": ("No power", "Nothing in its network makes any"),
    "low_power": ("Low power", "Works slowly. Make more power"),
    "no_fuel": ("No fuel", "Put in coal, wood or other fuel"),
    "no_recipe": ("No recipe", "Choose what it should make"),
    "no_research": ("No research chosen", "Press %s and choose one"),
    "no_cards": ("No cards inside", "Put in speed or efficiency cards"),
    "nothing_in_reach": ("No machine in reach", "Place it near some with upgrades"),
    "no_ammo": ("No magazines", "Put in some, or use an inserter"),
    "no_water": ("No water", "Connect an offshore pump"),
    "no_steam": ("No steam", "Connect a boiler that works"),
    "no_ore": ("No ore under this drill", "Move it above a deposit"),
    "no_oil": ("No oil under this pumpjack", "Use one in the air to find some"),
    "no_acid": ("Needs sulfuric acid", "Uranium takes it from a pipe"),
    "no_source": ("Nothing behind it", "Place a belt, chest or machine"),
    "no_target": ("Nothing in front of it", "Place a belt, chest or machine"),
    "no_resources": ("Nothing left here", "Move it somewhere else"),
    "incomplete": ("Not complete", "Click it with an empty blueprint"),
    "not_joined": ("Not formed yet", "The blocks are not complete yet"),
    "no_input_block": ("Needs an input block", "Put one in its wall"),
    "no_output_block": ("Needs an output block", "Put one in its wall"),
    "no_input_for": ("No input block for %s", "Put another one in its wall"),
    "no_output_for": ("No output block for %s", "Put another one in its wall"),
    "overheated": ("Shut down, too hot", "It can start again below 800 °C"),
    "too_cold": ("Not hot enough", "Steam comes from 500 °C on")}


def language():
    t = {"itemGroup.ferroworks": "Ferroworks"}
    t |= {f"subtitles.{ID}.{k}": v[0] for k, v in SOUNDS.items()}
    t |= {f"block.{ID}.{k}": v for k, v in MACHINES.items()}
    t |= {f"block.{ID}.{k}_deposit": f"{k.title()} Deposit" for k in DEPOSITS}
    t |= {f"item.{ID}.{k}": v for k, v in ITEMS.items()}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "needs_water": "The pump has to stand on water",
        "network": "Using %s kW of %s kW, demand met: %s%%", "filter": "Only moves %s (%s)",
        "fluid": "%s: %s of %s", "limit": "Automation fills %s of %s", "recipe": "%s s at speed 1"}.items()}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "moves": "Moves %s kW", "makes": "Makes %s kW of %s kW", "chest": "Automation fills %s of %s slots", "rounds": "%s shots left", "charge": "Capacitor: %s%%",
        "only": "Only moves %s", "makes_item": "Makes: %s", "researches": "Researches: %s", "ore_left": "Ore left: %s",
        "oil_rate": "Yield %s%%, %s crude oil per second", "draws": "Uses %s kW", "draws_part": "Wants %s kW, gets %s%% of it",
        "health": "Damaged, %s%% left", "recipe.needs": "Needs research: %s", "recipe.after": "Research: %s", "recipe.other": "Another machine makes this"}.items()}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "engine": "%s, makes %s of %s kW", "per_minute": "%s per minute", "per_minute.short": "%s/min", "uses": "uses %s", "needs_each": "needs %s",
        "reaches": "Reaches %s blocks", "left": "%s left", "lasts": "Lasts %s", "yield": "Yield %s%%", "moves.all": "Moves everything", "moves.only": "Only moves",
        "moves.help": "Click with an item to move only that", "moves.clear": "Click with an empty hand to move everything"}.items()}
    t |= {f"message.{ID}.fact.{k}": v for k, v in {
        "items": "%s items per second", "under": "Passes under up to %s blocks", "reach": "Reaches %s blocks", "slots": "%s slots", "speed": "Speed %s",
        "ore": "%s ore per minute", "area": "Mines %s × %s blocks", "wire": "Wires up to %s blocks long", "supplies": "Power for %s × %s blocks",
        "makes": "Makes up to %s", "holds": "Holds %s units", "fluid": "%s units per second", "uses": "Uses %s", "burns": "Burns %s of fuel",
        "cards": "Room for %s upgrade cards", "pollution": "Pollution: %s per minute",
        "replaces": "Right-click a simpler one to replace it"}.items()}
    t |= {f"message.{ID}.recipes.{k}": v for k, v in {
        "ready": "Ready to make", "none": "Nothing here before some research", "no_match": "Nothing by that name",
        "later": "%s more after research", "show": "Show", "hide": "Hide", "search": "Search", "all": "All", "needs": "Needs %s",
        "here": "Makes %s per minute here", "group.all": "All recipes", "group.transport": "Belts, inserters, chests and pipes",
        "group.machines": "Machines", "group.power": "Power", "group.parts": "Parts", "group.science": "Science and upgrades",
        "group.combat": "Combat"}.items()}
    t |= {f"recipes.{ID}.{k}": v for k, v in {"crafting": "Assembling", "smelting": "Smelting", "alloying": "Alloying",
                                              "oil_processing": "Oil Processing", "chemistry": "Chemistry",
                                              "centrifuging": "Centrifuging"}.items()}
    t |= {f"config.jade.plugin_{ID}": "Ferroworks", f"config.jade.plugin_{ID}.machine": "State of machines", f"config.jade.plugin_{ID}.deposit": "Ore left in deposits"}
    t |= {f"block.{ID}.nest": "Skitter Nest", f"block.{ID}.nest_crust": "Nest Crust"}
    t |= {f"message.{ID}.direction.{d}": d.replace("_", "-") for d in ("north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west")}
    for k, (title, about, *_) in GUIDE.items():
        t |= {f"advancement.{ID}.{k}": title, f"advancement.{ID}.{k}.about": about}
    t |= combat.language(ID) | armour.language(ID) | late.language(ID) | robots.language(ID) | large_machines.language(ID) | giants.language(ID) | rockets.language(ID)
    t |= {f"message.{ID}.attack.sent": "%s enemies are on their way", f"message.{ID}.attack.no_way": "There is no way over land from there"}
    t |= {f"message.{ID}.warning": "Skitters are coming from the %s",
          f"message.{ID}.attack": "Under attack: %s, %s blocks to the %s, at %s, %s, %s", f"message.{ID}.attack.here": "Under attack: %s, right here",
          f"message.{ID}.meter.air": "Pollution: %s", f"message.{ID}.meter.scale": "%s blocks", f"message.{ID}.meter.north": "N", f"message.{ID}.meter.nest": "Nest you have seen",
          f"message.{ID}.meter.you": "You", f"message.{ID}.meter.pollution": "Pollution", f"message.{ID}.meter.clean": "none", f"message.{ID}.meter.here": "Here: %s",
          f"message.{ID}.meter.about": "Nests that it reaches send Skitters",
          f"message.{ID}.meter.nests": "Nests: %s", f"message.{ID}.meter.evolution": "Enemy evolution: %s%%",
          "gamerule.ferroworksNests": "Skitter nests in new land", "gamerule.ferroworksAttacks": "Skitters attack factories that pollute their nests",
          f"death.attack.{ID}.bullet": "%1$s was shot by a turret"}
    t |= {f"gamerule.ferroworks{k}": v for k, v in {
        "OreFrequency": "Ore patches in new land, in percent", "OreSize": "Size of ore patches in new land, in percent",
        "OreRichness": "Ore in untouched deposits, in percent", "OilFrequency": "Oil fields in new land, in percent",
        "OilRichness": "Yield of oil fields, in percent", "NestFrequency": "Nests in new land, in percent",
        "NestDistance": "Blocks around the start without nests", "Meltdown": "Nuclear reactors can melt down",
        "WeaponDamage": "Weapons burn, break and blow up blocks", "WeaponsHitMachines": "Weapons also damage machines and chests"}.items()}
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
        "weapons": "Weapons Break Blocks", "weapons.help": "Whether flamethrowers set fire to wood, explosions leave craters and bullets break glass",
        "weapons_machines": "Weapons Hit Machines", "weapons_machines.help": "Whether your own weapons also damage machines and chests. If not, a factory is safe from stray rockets",
        "attacks": "Attacks", "attacks.help": "Whether nests send groups to factories that pollute their land"}.items()}
    t["key.ferroworks.research"] = "Research"
    t |= {"config.ferroworks.research_line": "Show research while playing", "config.ferroworks.research_line.tooltip": "Shows the technology in work in the upper left corner",
          "ferroworks.configuration.title": "Ferroworks", "ferroworks.configuration.section.ferroworks.client.toml": "Your settings", "ferroworks.configuration.section.ferroworks.client.toml.title": "Your settings"}
    t |= {f"technology.{ID}.{k}": v[0] for k, v in TECHNOLOGIES.items()}
    t |= {f"message.{ID}.research.{k}": v for k, v in {
        "title": "Research", "start": "Start", "queue": "Add to queue", "cancel": "Cancel", "done": "Finished", "cost": "Needs",
        "gives": "Gives", "time": "%s with your %s labs", "time_yours": "%s with your lab", "time_one": "%s in one lab", "level": "%s, level %s",
        "lab_speed": "Labs work %s%% faster", "turret_damage": "Turrets hit %s%% harder", "finished": "Research finished: %s", "choose": ". Press %s to choose the next one",
        "queue_all": "Queue all %s", "first": "Needs first: %s", "line": "Show while playing", "line.help": "Shows the technology in work in the upper left corner",
        "locked": "Not researched yet", "unknown": "There is no technology called %s"}.items()}
    t |= {f"key.{ID}.{k}": v for k, v in {"turn": "Turn Blueprint or Machine", "copy": "Copy Settings of a Machine", "paste": "Paste Settings"}.items()}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "turn.same": "This works the same from every side", "turn.big": "Take a wall block out first. A finished machine cannot turn",
        "settings.none": "Nothing to copy here", "settings.empty": "Copy the settings of another machine first",
        "settings.copied": "Copied the settings of: %s", "settings.pasted": "Same settings now as: %s",
        "settings.other": "These settings are for another kind of machine: %s", "settings.cards": "Same settings now, but %s upgrade cards are missing"}.items()}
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
        "deposit.by_hand": "Only a drill gets ore out of a deposit. Breaking it gives nothing",
        "uranium.by_hand": "Uranium has to be mined by an electric drill that gets sulfuric acid", "uranium.none": "No uranium found near here",
        "uranium.near": "The nearest uranium is %s blocks to the %s, at x %s, z %s",
        "chance": "%s, %s of the time", "exchanger": "%s, %s °C", "temperature": "%s °C", "makes_heat": "Makes %s MW of %s MW",
        "cells": "Fuel cells: %s, used ones: %s", "cools": "Cools %s of %s steam per second", "power.heat": "Makes %s of %s as heat",
        "melted": "The nuclear reactor at %s, %s, %s has melted down",
        "rods.auto": "Rods up %s%%, auto", "rods.held": "Rods up %s%%", "rods.button": "Auto", "rods.restart": "Start again", "rods.tripped": "Shut down, too hot",
        "rods.help.auto": "The rods move by themselves and make as much heat as is used", "rods.help.hold": "Keep the rods here. The further up, the more heat",
        "rods.help.fine": "Hold shift for small steps with the buttons", "rods.help.restart": "Works again as soon as it is colder than 800 °C",
        "temperature.boils": "Heat exchangers make steam from 500 °C on", "temperature.stops": "At 1000 °C the reactor shuts itself down",
        "help.reactor_casing": "Edges and walls of a nuclear reactor. No other casing keeps the radiation in",
        "help.nuclear_reactor": "Makes heat from fuel cells. Give it water and it makes superheated steam, or touch it with heat pipes. Place it, choose a size, click it with an empty blueprint to add the rest. It forms by itself when the last block is in place",
        "help.fuel_channel": "A column of them holds the fuel. Each column makes more heat for each column beside it",
        "help.control_rod": "Goes under the roof above each column of fuel channels",
        "help.heat_pipe": "Carries heat from a reactor to heat exchangers. It glows when it is hotter than 500 °C",
        "help.heat_exchanger": "Makes superheated steam. Heat comes in at the front or the bottom, water at the other sides, and steam leaves at the top",
        "help.concrete_casing": "The wall of a cooling tower",
        "help.cooling_tower": "Turns the used steam of turbines back into water. Place it, choose a size, click it with an empty blueprint to add the rest. It forms by itself when the last block is in place",
        "help.cooling_fins": "Fill the lower part of a cooling tower. Each one cools 60 steam per second",
        "help.centrifuge": "Sorts and enriches uranium. Use it in the air to find uranium"}.items()}
    t |= {f"block.{ID}.oil_seep": "Oil Seep", f"block.{ID}.oily_ground": "Oily Ground"}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "needs_oil": "The pumpjack has to stand on an oil seep. Use it in the air to find one",
        "pumpjack": "%s. Yield %s%%, %s crude oil per second", "oil.none": "There is no oil in this world",
        "oil.near": "The nearest oil is %s blocks to the %s, at x %s, z %s", "help.pumpjack": "Use it in the air to find oil",
        "help.drill": "Mines ore up to 15 blocks below it, the farthest first",
        "port.alone": "Belongs in a larger machine: in its wall, or anywhere on the walls of a larger machine",
        "port.takes": "Takes in %s. %s", "port.gives": "Lets out %s. %s", "port.takes_only": "Takes in %s", "port.gives_only": "Lets out %s",
        "help.splitter": "Two side by side make one splitter. Click a half with an item to let only that out there, or with an empty hand to let it go first",
        "splitter.alone": "Needs a second splitter block beside it", "splitter.only": "Only %s leaves here", "splitter.both": "%s. %s",
        "splitter.0": "Both sides take turns", "splitter.1": "Fills this side first", "splitter.2": "Empties this side first",
        "splitter.3": "Fills and empties this side first",
        "help.input_block": "Goes anywhere on the walls of a larger machine, furnace banks and assembly halls included. Inserters and pipes bring here what the machine needs. In a big machine, sneak and right-click with an empty hand to choose the fluid",
        "help.output_block": "Goes anywhere on the walls of a larger machine, furnace banks and assembly halls included. Inserters and pipes take from here what the machine makes",
        "help.assembly_hall": "A 3 × 3 × 3 assembly hall, the footprint of an assembling machine. Casing, glass or ports on the walls, this control block at the bottom in the middle of the front, and an empty middle. Ports may go anywhere on the walls. It forms by itself. Inserters only reach it through input and output blocks",
        "help.coupler": "Joins the electric network to the cables of other mods. Right-click to turn it round",
        "coupler.takes": "Takes power in from cables", "coupler.gives": "Gives spare power of the steam engines away",
        "coupler.no_pole": "It has to stand in the area of an electric pole",
        "help.tunnel": "Reaches 10 blocks. Place the second one while walking away from the first",
        "help.oil_refinery": "Crude oil goes in at the back, water at the bottom. Seen from the front, light oil comes out at the front, petroleum gas on the left, heavy oil on the right",
        "help.chemical_plant": "Oil and gas go in at the back, water at the bottom. Fluids come out at the top",
        "help.casing": "Edges and walls of big machines. Start with a control block, which shows where everything goes",
        "help.machine_glass": "Takes the place of casing in the walls of a big machine, but not on its edges",
        "help.blast_furnace": "Smelts like many electric furnaces with a fifth less power. Place it, choose a size, click it with an empty blueprint to add the rest. It forms by itself when the last block is in place",
        "help.heating_coil": "8 of them make a ring in a blast furnace, as good as 8 electric furnaces",
        "help.distillation_tower": "Refines oil like many refineries with a fifth less power. Place it, choose a size, click it with an empty blueprint to add the rest. It forms by itself when the last block is in place",
        "help.distillation_tray": "9 of them make a layer in a distillation tower, as good as one refinery",
        "help.steam_turbine": "Makes power from steam like many steam engines. Place it, choose a size, click it with an empty blueprint to add the rest. It forms by itself when the last block is in place",
        "help.turbine_shaft": "A line of them from the front to the back is the axis of a steam turbine",
        "help.turbine_blade": "A full ring of them around the shaft of a steam turbine is as good as 12 steam engines, or 24 in the wide one",
        "help.big_tank": "Holds 25,000 units of a fluid in each block of space. Place it, choose a size, click it with an empty blueprint to add the rest. It forms by itself when the last block is in place. Whoever breaks it pours the fluid away",
        "help.bulk_inserter": "Carries up to 8 items at once",
        "gauge.in_block": "Goes in through input blocks", "gauge.out_block": "Comes out of output blocks",
        "gauge": "%s, %s%% full", "gauge.unused": "Not used by this recipe", "gauge.boiler_in": "Goes in at the back and the sides", "gauge.boiler_out": "Comes out at the top", "gauge.in": "Goes in %s", "gauge.out": "Comes out %s",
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
        "worth.tank": "Holds %s units", "empty.vessel": "Needs at least one stirrer", "worth.vessel": "As good as %s chemical plants",
        "empty.line": "Needs at least one station of two robot arms", "worth.line": "As good as %s Assemblers Mk 2",
        "empty.bank": "Needs at least one full layer of battery cells", "worth.bank": "As good as %s accumulators", "needed": "Still needed:", "blueprint": "Click the control block with an empty blueprint to see and add them"}.items()}
    t |= {f"message.{ID}.cell.{k}": v for k, v in {
        "edge": "casing", "wall": "casing, glass, input or output block", "control": "control block", "open": "nothing", "coil": "heating coil",
        "tray": "distillation tray", "shaft": "turbine shaft", "blade": "turbine blade", "shield_edge": "shielded casing",
        "shield_wall": "shielded casing, glass, input or output block", "fuel": "fuel channel", "rod": "control rod", "fin": "cooling fins",
        "stirrer": "stirrer", "track": "line track", "arm": "robot arm", "cell": "battery cell"}.items()}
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
    t |= {f"message.{ID}.{k}": v for k, v in {
        "battery": "%s of %s MJ", "battery.charges": "%s of %s MJ, takes in %s kW", "battery.gives": "%s of %s MJ, gives %s kW",
        "network.sun": "Sunlight gives %s kW", "network.batteries": "Batteries hold %s of %s MJ",
        "power.charges": "Takes in %s of %s", "power.gives": "Gives %s of %s", "power.rests": "At rest. Takes in or gives up to %2$s",
        "help.solar_panel": "Makes up to 60 kW by day under the open sky. Rain takes some of it",
        "help.accumulator": "Stores 5 MJ of spare power and gives it back when the network runs short, for the night after solar panels",
        "help.fluid_pump": "Moves fluid one way, from the pipe behind it to the pipe in front, 1,200 units a second. Needs power",
        "help.assembler_2": "Takes one fluid at the back, for recipes that need it",
        "help.chemical_reactor": "Does the work of 12 or more chemical plants with a fifth less power. Place it, choose a size, click it with an empty blueprint to add the rest. It forms by itself when the last block is in place",
        "help.stirrer": "Hangs in the middle of a chemical reactor. Each one is as good as 4 chemical plants",
        "help.assembly_line": "Does the work of 12 Assemblers Mk 2 for each station, with a fifth less power. Place it, choose a length, click it with an empty blueprint to add the rest. It forms by itself when the last block is in place",
        "help.line_track": "Lies along the middle of an assembly line and carries what is being made",
        "help.robot_arm": "Two of them, on both sides of the track, make a station of an assembly line",
        "help.battery_bank": "Stores power like many accumulators. Place it, choose a size, click it with an empty blueprint to add the rest. It forms by itself when the last block is in place",
        "help.battery_cell": "Fills a battery bank. Each one is as good as an accumulator, and only full layers count"}.items()}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "help.wire": "Right-click one block, then another, to join them with this wire, or to take the wire away. Sneak and right-click to take away all wires of this colour",
        "wire.start": "Now right-click the other block", "wire.start.in": "Input side: now right-click the other block", "wire.start.out": "Output side: now right-click the other block",
        "wire.joined": "Wire joined", "wire.removed": "Wire taken away", "wire.cancel": "No wire", "wire.far": "Too far for a wire",
        "wire.cannot": "Circuit wires do not join this block", "wire.cut": "Took away %s wires", "wire.none": "No wires of this colour here",
        "circuit.title": "Circuit Network", "circuit.on": "On", "circuit.off": "Off", "circuit.input": "If", "circuit.output": "Out",
        "circuit.number": "Number", "circuit.signal": "Signal", "circuit.count": "Count", "circuit.one": "1",
        "circuit.choose": "Choose", "circuit.search": "Type to search", "circuit.clear": "Clear",
        "circuit.condition.on": "Circuit condition: on", "circuit.condition.off": "Circuit condition: off",
        "circuit.enabled": "Circuit condition met", "circuit.disabled": "Switched off by the circuit",
        "circuit.signals.in": "Input signals", "circuit.signals.out": "Output signals", "circuit.signals.none": "None", "circuit.signals.more": "and %s more",
        "circuit.red": "Red circuit wire", "circuit.green": "Green circuit wire", "circuit.both": "Red and green circuit wires",
        "circuit.in": "In: %s", "circuit.out": "Out: %s", "circuit.signals": "Signals: %s",
        "signal.each": "Each", "signal.anything": "Anything", "signal.everything": "Everything",
        "help.constant_combinator": "Gives out the signals that you set, on the red and green wires joined to it",
        "help.arithmetic_combinator": "Takes signals in at the back and gives the result of +, -, *, /, %, shifts or logic out at the front, one tick later",
        "help.decider_combinator": "Takes signals in at the back and, when the condition is met, gives out 1 or the input count at the front, one tick later"}.items()}
    t |= {"status." + ID + ".disabled": "Switched off by the circuit"}
    t |= {f"jei.{ID}.info.{k}": v for k, v in {
        "deposit": "Deposits of iron, copper, coal, stone, tin and uranium lie on the surface. Only drills get ore out of them, "
                   "hundreds of items from each block, the farthest ones first. A drill can stand up to 15 blocks above a deposit, for example on a platform. Breaking a deposit takes longer than obsidian, gives nothing, and the ore in it is lost. Uranium needs an electric drill and sulfuric acid.",
        "ports": "Each side of an oil refinery or chemical plant takes or gives its own fluid. Seen from the front: the back takes crude oil, or oil or gas; "
                 "the bottom takes water. A refinery gives light oil out at the front, petroleum gas on the left and heavy oil on the right. "
                 "A chemical plant gives its fluid out at the top. The window of the machine shows all six sides.",
        "circuit": "Red and green wires carry signals: item and fluid counts from chests and tanks, the charge of accumulators, and whatever combinators give out. "
                   "Right-click two blocks with a wire to join them, and again to take the wire away. Poles pass signals on. Arithmetic and decider combinators take signals in at the back "
                   "and give them out at the front, one tick later. Inserters, pumps, drills and crafting machines can be switched on and off by a circuit condition.",
        "wrench": "Larger machines are built out of single blocks and form by themselves when the last block is in place. The multiblock inspector is optional: right-click to show or hide a hologram of missing and wrong blocks, "
                  "or to hear what is missing and where. A machine that loses a block stands still until the block is back. "
                  "Copies made with a blueprint need no wrench."}.items()}
        "deposit": "Ore deposits on the surface never run out with a drill on them. Uranium needs a drill and sulfuric acid.",
        "ports": "Each side takes or gives its own fluid. Refinery: crude oil in the back, water below; light oil out front, gas left, heavy oil right. Chemical plant fluid leaves at the top.",
        "circuit": "Red and green wires carry signals between chests, tanks, poles and combinators. Right-click two blocks to connect them, and use signals to switch machines on and off.",
        "wrench": "Big machines form by themselves once every block is in place. Right-click one with this wrench to show a hologram of what is missing."}.items()}
    t |= {f"message.{ID}.{k}": v for k, v in {
        "energy": "Power grid: %s%% of demand met", "energy.none": "Not connected to a power grid",
        "ports.title": "Sides", "ports.none": "Not used", "ports.help": "Seen from the front. Pipes connect to the side shown",
        "face.front": "Front", "face.back": "Back", "face.left": "Left", "face.right": "Right", "face.top": "Top", "face.bottom": "Bottom",
        "research.zoom": "Zoom %s%%", "research.zoom.help": "Mouse wheel zooms, drag moves, Shift and the wheel move up and down",
        "research.zoom.reset": "Reset zoom"}.items()}
    t |= {f"biome.{ID}.rust_flats": "Rust Flats", f"biome.{ID}.tar_basin": "Tar Basin"}
    t |= {f"recipe.{ID}.{r.replace('/', '.')}": r.split("/")[1].replace("_", " ").capitalize() for v in TECHNOLOGIES.values() for r in (v[9] if len(v) > 9 else [])}
    t |= {f"status.{ID}.{k}": v for k, v in STATES.items()}
    for k, (state, help) in TROUBLES.items():
        t |= {f"status.{ID}.{k}": state, f"status.{ID}.{k}.help": help}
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
                "minecraft:stripped_oak_log": "stripped_logs", "minecraft:blue_dye": "dyes/blue", "minecraft:red_dye": "dyes/red", "minecraft:green_dye": "dyes/green", "minecraft:quartz": "gems/quartz", "minecraft:netherite_ingot": "ingots/netherite", "c:ingots/tin": "ingots/tin", "c:ingots/bronze": "ingots/bronze", "c:ingots/steel": "ingots/steel"}


def ingredient(item, count=None):
    tag = TAGS.get(item) or VANILLA_TAGS.get(item)
    r = {"tag": f"c:{tag}"} if tag else {"item": name(item)}
    return r if count is None else r | {"count": count}


# Productivity cards help with parts of other things, but not with machines or with plates from ingots, which could go in circles.
PARTS = {"iron_gear", "iron_stick", "copper_cable", "circuit", "plastic", "sulfur", "advanced_circuit", "engine_unit", "red_science",
         "green_science", "blue_science", "solid_fuel", "fuel_cell",
         "battery", "processing_unit", "electric_engine_unit"} | robots.PARTS | late.PARTS | rockets.PARTS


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


# What players can make at a crafting table: how many come out, and what goes in. Assemblers ask for the same.
BY_HAND = {}
# The seconds that an assembler takes for them.
SECONDS = {"rail": 0.5, "train_stop": 0.5, "rail_signal": 0.5, "locomotive": 1, "cargo_wagon": 1, "fluid_wagon": 1, "constant_combinator": 1, "arithmetic_combinator": 1, "decider_combinator": 1, "red_wire": 0.5, "green_wire": 0.5, "iron_gear": 0.5, "iron_stick": 0.5, "copper_cable": 0.5, "circuit": 0.5, "pipe": 0.5, "transport_belt": 0.5, "underground_belt": 1, "splitter": 1,
           "burner_inserter": 0.5, "inserter": 0.5, "long_inserter": 0.5, "wooden_chest": 0.5, "iron_chest": 0.5, "stone_furnace": 0.5, "burner_drill": 2, "electric_drill": 2,
           "alloy_kiln": 2, "assembler": 0.5, "lab": 2, "red_science": 5, "alloy_frame": 1, "blueprint": 1, "assembly_hall": 5, "boiler": 0.5, "steam_engine": 0.5,
           "offshore_pump": 0.5, "small_pole": 0.5, "magazine": 1, "gun_turret": 8, "laser_turret": 10, "flamethrower_turret": 10, "wall": 0.5, "repair_kit": 0.5, "pollution_meter": 2, **combat.SECONDS, **robots.SECONDS, **large_machines.SECONDS}


def by_hand(result, count, parts):
    less = math.gcd(count, *parts.values())
    BY_HAND[result] = (count // less, {item: n // less for item, n in parts.items()})


def table_recipe(result, count, rows, **keys):
    by_hand(result, count, {item: "".join(rows).count(k) for k, item in keys.items()})
    write(DATA / ID / f"recipe/table/{result}.json", {
        "type": f"{ID}:researched" if result in LOCKED else "minecraft:crafting_shaped", "category": "misc", "pattern": rows,
        "key": {k: ingredient(v) for k, v in keys.items()}, "result": {"id": name(result), "count": count}})


def recipes():
    for ore, plate in (("minecraft:raw_iron", "iron_plate"), ("minecraft:raw_copper", "copper_plate"), ("raw_tin", "tin_plate")):
        machine_recipe(plate, "smelting", 3.2, {ore: 1}, plate)
        # The crushers of other mods get more than one dust out of an ore.
        write(DATA / ID / f"recipe/smelting/{plate}_from_dust.json", {
            "type": f"{ID}:machine", "category": "smelting", "seconds": 3.2, "ingredients": [{"tag": f"c:dusts/{plate[:-6]}"}],
            "results": [{"item": name(plate)}], "part": True})
    machine_recipe("stone_brick", "smelting", 3.2, {"minecraft:cobblestone": 2}, "stone_brick")
    machine_recipe("steel_plate", "smelting", 16, {"iron_plate": 5}, "steel_plate")
    machine_recipe("bronze_plate", "alloying", 6.4, {"copper_plate": 3, "tin_plate": 1}, "bronze_plate", 4)
    made = [  # output, count, seconds, ingredients
        ("fast_transport_belt", 1, 0.5, {"iron_gear": 5, "transport_belt": 1}), ("fast_underground_belt", 2, 2, {"iron_gear": 40, "underground_belt": 2}),
        ("fast_splitter", 2, 2, {"splitter": 2, "iron_gear": 10, "circuit": 10}), ("fast_inserter", 1, 0.5, {"circuit": 2, "iron_plate": 2, "inserter": 1}),
        ("steel_furnace", 1, 3, {"steel_plate": 6, "stone_brick": 10}), ("assembler_2", 1, 0.5, {"assembler": 1, "circuit": 3, "iron_gear": 5, "steel_plate": 2}),
        ("green_science", 1, 6, {"inserter": 1, "transport_belt": 1}),
        ("power_coupler", 1, 1, {"circuit": 5, "copper_cable": 10, "iron_plate": 10}),
        ("medium_pole", 1, 0.5, {"iron_stick": 4, "steel_plate": 2, "copper_plate": 2}),
        ("piercing_magazine", 2, 6, {"magazine": 2, "steel_plate": 1, "copper_plate": 2}),
        ("engine_unit", 1, 10, {"steel_plate": 1, "iron_gear": 1, "pipe": 2}),
        ("underground_pipe", 2, 0.5, {"pipe": 10, "iron_plate": 5}), ("storage_tank", 1, 3, {"iron_plate": 20, "steel_plate": 5}),
        ("pumpjack", 1, 5, {"steel_plate": 5, "iron_gear": 10, "circuit": 5, "pipe": 10}),
        ("oil_refinery", 1, 8, {"steel_plate": 15, "iron_gear": 10, "stone_brick": 10, "circuit": 10, "pipe": 10}),
        ("chemical_plant", 1, 5, {"steel_plate": 5, "iron_gear": 5, "circuit": 5, "pipe": 5}),
        ("advanced_circuit", 1, 6, {"circuit": 2, "plastic": 2, "copper_cable": 4}),
        ("blue_science", 2, 24, {"engine_unit": 2, "advanced_circuit": 3, "sulfur": 1}),
        ("electric_furnace", 1, 5, {"steel_plate": 10, "advanced_circuit": 5, "stone_brick": 10}),
        *combat.MADE, *armour.MADE, *robots.MADE, *late.MADE, *large_machines.MADE, *giants.MADE, *rockets.MADE,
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
        ("steel_chest", 1, 0.5, {"steel_plate": 8}), ("barrel", 1, 1, {"steel_plate": 1}),
        ("fluid_pump", 1, 2, {"engine_unit": 1, "steel_plate": 1, "pipe": 1}),
        ("big_pole", 1, 0.5, {"iron_stick": 8, "steel_plate": 5, "copper_plate": 5}),
        ("substation", 1, 0.5, {"steel_plate": 10, "advanced_circuit": 5, "copper_cable": 12}),
        ("solar_panel", 1, 10, {"copper_plate": 5, "circuit": 15, "steel_plate": 5}),
        ("accumulator", 1, 10, {"iron_plate": 2, "battery": 5}), ("battery_cell", 1, 10, {"steel_plate": 2, "battery": 5}),
        ("battery_bank", 1, 10, {"blueprint": 1, "advanced_circuit": 10, "steel_plate": 20, "copper_cable": 50}),
        ("stirrer", 1, 8, {"chemical_plant": 2, "engine_unit": 2, "steel_plate": 10, "pipe": 10}),
        ("chemical_reactor", 1, 10, {"blueprint": 1, "advanced_circuit": 10, "steel_plate": 20, "pipe": 20}),
        ("robot_arm", 1, 8, {"assembler_2": 3, "electric_engine_unit": 4, "steel_plate": 10, "advanced_circuit": 5}),
        ("line_track", 1, 1, {"express_transport_belt": 1, "steel_plate": 4, "iron_gear": 4}),
        ("assembly_line", 1, 10, {"blueprint": 1, "processing_unit": 5, "steel_plate": 20, "iron_gear": 20}),
    ]
    fluid_recipe("concrete", "chemistry", 10, {"stone_brick": 5, "minecraft:raw_iron": 1}, {"water": 100}, {"concrete": 10}, {}, False)
    fluid_recipe("refined_concrete", "chemistry", 15, {"concrete": 20, "steel_plate": 2}, {"water": 100}, {"refined_concrete": 10}, {}, False)
    fluid_recipe("sulfuric_acid", "chemistry", 1, {"sulfur": 5, "iron_plate": 1}, {"water": 100}, {}, {"sulfuric_acid": 50})
    fluid_recipe("lubricant", "chemistry", 1, {}, {"heavy_oil": 10}, {}, {"lubricant": 10})
    fluid_recipe("battery", "chemistry", 4, {"iron_plate": 1, "copper_plate": 1}, {"sulfuric_acid": 20}, {"battery": 1}, {})
    fluid_recipe("processing_unit", "crafting", 10, {"circuit": 20, "advanced_circuit": 2}, {"sulfuric_acid": 5}, {"processing_unit": 1}, {})
    fluid_recipe("electric_engine_unit", "crafting", 10, {"engine_unit": 1, "circuit": 2}, {"lubricant": 15}, {"electric_engine_unit": 1}, {})
    fluid_recipe("express_transport_belt", "crafting", 0.5, {"iron_gear": 10, "fast_transport_belt": 1}, {"lubricant": 20}, {"express_transport_belt": 1}, {}, False)
    fluid_recipe("express_underground_belt", "crafting", 2, {"iron_gear": 64, "fast_underground_belt": 2}, {"lubricant": 40}, {"express_underground_belt": 2}, {}, False)
    # A splitter of Factorio is two blocks here.
    fluid_recipe("express_splitter", "crafting", 2, {"fast_splitter": 2, "iron_gear": 10, "advanced_circuit": 10}, {"lubricant": 80}, {"express_splitter": 2}, {}, False)
    for fluid in BARRELS:
        fluid_recipe(f"fill_{fluid}_barrel", "chemistry", 0.2, {"barrel": 1}, {fluid: 50}, {f"{fluid}_barrel": 1}, {}, False)
        fluid_recipe(f"empty_{fluid}_barrel", "chemistry", 0.2, {f"{fluid}_barrel": 1}, {}, {"barrel": 1}, {fluid: 50}, False)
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
    fluid_recipe("rocket_fuel", "crafting", 15, {"solid_fuel": 10}, {light: 10}, {"rocket_fuel": 1}, {})
    # 12 and 100 MJ. Coal has 4.
    write(DATA / "neoforge/data_maps/item/furnace_fuels.json", {"values": {name("solid_fuel"): {"burn_time": 4800}, name("rocket_fuel"): {"burn_time": 40000}}})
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
    table_recipe("laser_turret", 1, ["BAB", "SCS", "SSS"], B="battery", A="advanced_circuit", S="steel_plate", C="circuit")
    table_recipe("flamethrower_turret", 1, ["GPG", "SES", "SPS"], G=g, P="pipe", S="steel_plate", E="engine_unit")
    table_recipe("wall", 1, ["BBB", "BB "], B="stone_brick")
    circuit_recipes()
    table_recipe("repair_kit", 1, ["CGC"], C=c, G=g)
    table_recipe("pollution_meter", 1, [" S ", "PCP", " P "], S="iron_stick", P=p, C=c)
    table_recipe("red_science", 1, ["G", "P"], G=g, P="copper_plate")
    table_recipe("small_pole", 2, ["WSW", " S ", " S "], W=w, S="minecraft:stick")
    large_machines.by_hand(sys.modules[__name__])
    for out, n, one in (("iron_stick", 2, p), ("copper_cable", 2, "copper_plate")):
        by_hand(out, n, {one: 1})
        write(DATA / ID / f"recipe/table/{out}.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
              "ingredients": [ingredient(one)], "result": {"id": name(out), "count": n}})
    by_hand("blueprint", 1, {"minecraft:paper": 2, "minecraft:blue_dye": 1})
    # Old saves may still hold the earlier train rail item. One of them makes one rail.
    write(DATA / ID / "recipe/table/rail_from_train_rail.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
          "ingredients": [{"item": f"{ID}:train_rail"}], "result": {"id": f"{ID}:rail", "count": 1}})
    write(DATA / ID / "recipe/table/blueprint.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
          "ingredients": [{"item": "minecraft:paper"}, {"item": "minecraft:paper"}, {"tag": "c:dyes/blue"}], "result": {"id": name("blueprint"), "count": 1}})
    # Tin smelts in vanilla furnaces too, so the first bronze needs no special start.
    write(DATA / ID / "recipe/table/tin_plate.json", {"type": "minecraft:smelting", "category": "misc", "cookingtime": 200,
          "experience": 0.5, "ingredient": ingredient("raw_tin"), "result": {"id": name("tin_plate")}})


def assembler_recipes():
    """What assemblers make of the things that players can make by hand, once all of those are known."""
    for out, (count, parts) in BY_HAND.items():
        machine_recipe(out, "crafting", SECONDS[out], parts, out, count)


def technologies():
    for file, (_, requires, red, green, units, seconds, unlocks, lab_speed, *more) in TECHNOLOGIES.items():
        blue, recipes, purple, yellow, *space = more + [0, [], 0, 0][len(more):]
        science = {name(k): n for k, n in (("red_science", red), ("green_science", green), ("blue_science", blue), ("purple_science", purple), ("yellow_science", yellow), ("space_science_pack", space[0] if space else 0)) if n}
        write(DATA / ID / f"{ID}/technology/{file}.json", {
            "icon": name(ICONS.get(file) or (unlocks[0] if unlocks else "lab")), "requires": [name(r) for r in requires], "science": science, "units": units,
            "seconds": seconds, "unlocks": [name(u) for u in unlocks]} | ({"mining": (late.MINING | rockets.MINING)[file]} if file in late.MINING or file in rockets.MINING else {}) | ({"endless": True} if file in ENDLESS or file in rockets.MINING or file in rockets.SPEED or file in rockets.DAMAGE else {}) | ({"turret_damage": (ENDLESS | rockets.DAMAGE)[file]} if ENDLESS.get(file) or file in rockets.DAMAGE else {}) | ({"lab_speed": lab_speed} if lab_speed else {}) | ({"robot_speed": (robots.SPEED | rockets.SPEED)[file]} if file in robots.SPEED or file in rockets.SPEED else {}) | ({"robot_cargo": robots.CARGO[file]} if file in robots.CARGO else {}) | ({"recipes": [name(r) for r in recipes]} if recipes else {}))


# The guide in the advancements: title, what to do, icon, what comes before, and how it is reached. "place" and "have" are followed
# by the items that count. Steps without them are awarded by Guide.java.
GUIDE = {
    "root": ("Ferroworks", "Build a factory that builds everything. Every step here tells you what to do next", "assembler", None, "start"),
    "burner_drill": ("Breaking Ground", "Place a burner drill on a field of ore and put coal in it", "burner_drill", "root", "place", "burner_drill"),
    "iron_plate": ("Red Hot", "Smelt raw iron into iron plates in a stone furnace", "iron_plate", "burner_drill", "have", "iron_plate"),
    "belt": ("Moving Along", "Place a transport belt in front of a drill, so that it carries the ore away", "transport_belt", "iron_plate", "place", "transport_belt"),
    "inserter": ("A Helping Arm", "Place an inserter from a belt to a furnace. It takes from behind and puts down in front", "burner_inserter", "belt",
                 "place", "burner_inserter", "inserter"),
    "power": ("Full Steam", "Put an offshore pump, a boiler with coal and a steam engine in a row, and a pole beside them", "steam_engine", "inserter"),
    "red_science": ("The First Flask", "Make a red science pack out of a copper plate and an iron gear", "red_science", "power", "have", "red_science"),
    "research": ("Bright Ideas", "Give a lab power and red science packs, press G and research Automation", "lab", "red_science"),
    "assembler": ("Hands Free", "Place an assembler and let it make iron gears for you", "assembler", "research", "place", "assembler"),
    "gun_turret": ("Stand Guard", "Research Gun Turrets and place one with magazines. Skitters follow the pollution", "gun_turret", "research", "place", "gun_turret"),
    "nest": ("Pest Control", "Destroy a Skitter nest. The pollution meter shows those you have seen", "nest", "gun_turret"),
    "green_science": ("Going Green", "Research Green Science and make the pack out of an inserter and a transport belt", "green_science", "assembler", "have", "green_science"),
    "steel": ("Harder Than Iron", "Research Steel Processing and smelt iron plates into steel", "steel_plate", "green_science", "have", "steel_plate"),
    "big_machine": ("Think Big", "Research Assembly Halls, place the control block, click it with an empty blueprint to add the rest; it forms by itself", "assembly_hall", "steel"),
    "pumpjack": ("Black Gold", "Research Oil Gathering and place a pumpjack on an oil seep. Use it in the air to find one", "pumpjack", "green_science", "place", "pumpjack"),
    "advanced_circuit": ("Fine Print", "Refine oil, turn its gas into plastic and make an advanced circuit", "advanced_circuit", "pumpjack", "have", "advanced_circuit"),
    "blue_science": ("Out of the Blue", "Research Blue Science and make the pack. It opens the way to nuclear power", "blue_science", "advanced_circuit", "have", "blue_science"),
    "nuclear_reactor": ("Handle With Care", "Complete a nuclear reactor", "nuclear_reactor", "blue_science"),
} | armour.GUIDE | late.GUIDE | robots.GUIDE | large_machines.GUIDE | giants.GUIDE


def guide():
    for k, (_, _, icon, before, *how) in GUIDE.items():
        if how[:1] == ["place"]:
            wants = {i: {"trigger": "minecraft:placed_block", "conditions": {"location": [{"condition": "minecraft:block_state_property", "block": name(i)}]}} for i in how[1:]}
        elif how[:1] == ["have"]:
            wants = {i: {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": name(i)}]}} for i in how[1:]}
        else:
            wants = {"done": {"trigger": "minecraft:tick" if how else "minecraft:impossible"}}
        show = {"icon": {"id": name(icon)}, "title": {"translate": f"advancement.{ID}.{k}"}, "description": {"translate": f"advancement.{ID}.{k}.about"}}
        if before is None:
            show |= {"background": f"{ID}:textures/block/steel_casing.png", "show_toast": False, "announce_to_chat": False}
        elif k in ("big_machine", "blue_science", "yellow_science"):
            show["frame"] = "goal"
        elif k == "nuclear_reactor":
            show["frame"] = "challenge"
        write(DATA / ID / f"advancement/guide/{k}.json", ({"parent": f"{ID}:guide/{before}"} if before else {}) | {
            "display": show, "criteria": wants, "requirements": [list(wants)]})


def tags_and_loot():
    write(DATA / ID / "loot_table/gameplay/nest.json", {"type": "minecraft:chest", "pools": [
        {"rolls": {"type": "minecraft:uniform", "min": 2, "max": 4}, "entries": [
            {"type": "minecraft:item", "name": item, "weight": weight, "functions": [{"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 1, "max": most}}]}
            for item, weight, most in (("minecraft:slime_ball", 4, 3), (name("sulfur"), 4, 4), ("minecraft:string", 2, 3), ("minecraft:bone", 2, 3), ("minecraft:emerald", 1, 1))]},
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "minecraft:diamond"}], "conditions": [{"condition": "minecraft:random_chance", "chance": 0.1}]}]})
    for item, tag in TAGS.items():
        write(DATA / f"c/tags/item/{tag}.json", {"values": [name(item)]})
        kind = tag.split("/")[0]
        path = DATA / f"c/tags/item/{kind}.json"
        values = json.loads(path.read_text())["values"] if path.exists() else []
        write(path, {"values": values + [f"#c:{tag}"]})
    blocks = [name(m) for m in (*MACHINES, *giants.BROUGHT) if m != "wooden_chest"] + [f"{ID}:{d}_deposit" for d in DEPOSITS] + [name(b) for b in (*FLOORS, "ash_rock", "rust_rock")]
    write(DATA / "minecraft/tags/block/mineable/pickaxe.json", {"values": blocks})
    write(DATA / "minecraft/tags/block/needs_diamond_tool.json", {"values": [f"{ID}:{d}_deposit" for d in DEPOSITS]})
    write(DATA / "minecraft/tags/block/mineable/axe.json", {"values": [name("wooden_chest"), name("nest"), name("nest_crust")]})
    write(DATA / "minecraft/tags/block/mineable/shovel.json", {"values": [name("oily_ground"), name("ash"), name("rust_soil"), name("tar")]})
    for m in [*MACHINES, "oily_ground", *FLOORS, *GROUND]:
        write(DATA / ID / f"loot_table/blocks/{m}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": name(m)}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def enemies():
    """What enemies break, where nests grow and what kills by turret."""
    tags = DATA / ID / "tags/block"
    write(tags / "enemies_break.json", {"values": [f"#minecraft:{t}" for t in (
        "planks", "wooden_stairs", "wooden_slabs", "wooden_doors", "wooden_fences", "fence_gates", "wooden_trapdoors", "doors", "walls", "wool", "beds")]
        # Not #c:chests or #c:barrels: those hold the storage of other mods too, which enemies should not grief.
        + ["#c:glass_blocks", "#c:glass_panes", "#c:player_workstations/crafting_tables", "#c:player_workstations/furnaces"]
        + [name(c) for c in ("wooden_chest", "iron_chest", "steel_chest", "passive_provider_chest", "active_provider_chest",
                             "logistic_storage_chest", "buffer_chest", "requester_chest")]})
    write(tags / "nest_ground.json", {"values": [f"#minecraft:{t}" for t in ("dirt", "sand", "terracotta", "base_stone_overworld", "snow")]
                                      + ["minecraft:gravel", "minecraft:sandstone", "minecraft:red_sandstone", name("ash"), name("ash_rock"), name("rust_rock"), name("oily_ground")]})
    write(DATA / ID / "damage_type/bullet.json", {"message_id": f"{ID}.bullet", "scaling": "never", "exhaustion": 0.1})


def links():
    """What the machines need to know about blocks of Minecraft and other mods."""
    write(DATA / ID / "tags/block/inserters_reach_all_sides.json", {
        "values": [f"minecraft:{b}" for b in ("furnace", "blast_furnace", "smoker", "brewing_stand")]})
    # Other mods put their own steam and oil into the same tags.
    for fluid in FLUIDS:
        if fluid != "water":
            write(DATA / f"c/tags/fluid/{fluid}.json", {"values": [f"{ID}:{fluid}"]})
    # Mekanism makes 75 times as much of its steam from the same heat. One for one, our engines would run on nothing.
    write(DATA / ID / "tags/fluid/not_ours.json", {"values": [{"id": "mekanism:steam", "required": False}]})
    # Mineral deposits count as ores for the scanners and machines of other mods.
    write(DATA / "c/tags/block/ores.json", {"values": [f"#c:ores/{d}" for d in DEPOSITS]})
    for d in DEPOSITS:
        write(DATA / f"c/tags/block/ores/{d}.json", {"values": [f"{ID}:{d}_deposit"]})
    write(DATA / "c/tags/fluid/gaseous.json", {"values": [f"{ID}:{gas}" for gas in ("steam", "hot_steam", "used_steam", "petroleum_gas")]})


def worldgen():
    write(DATA / ID / "worldgen/configured_feature/deposits.json", {"type": f"{ID}:deposits", "config": {}})
    write(DATA / ID / "worldgen/placed_feature/deposits.json", {"feature": f"{ID}:deposits", "placement": []})
    write(DATA / ID / "neoforge/biome_modifier/deposits.json", {
        "type": "neoforge:add_features", "biomes": "#minecraft:is_overworld", "features": f"{ID}:deposits", "step": "underground_ores"})
    biomes()


def biomes():
    """Wild land. TerraBlender puts it into the world, but the biomes are there without it, too."""
    def placed(file, *placement):
        write(DATA / ID / f"worldgen/placed_feature/{file}.json", {"feature": f"{ID}:{file}", "placement": [*placement, {"type": "minecraft:biome"}]})

    def configured(file, kind, config):
        write(DATA / ID / f"worldgen/configured_feature/{file}.json", {"type": kind, "config": config})

    def state(block, **properties):
        return {"type": "minecraft:simple_state_provider", "state": {"Name": block} | ({"Properties": properties} if properties else {})}

    def height(kind):
        return {"type": "minecraft:heightmap", "heightmap": kind}

    def one_in(chance):
        return {"type": "minecraft:rarity_filter", "chance": chance}

    square = {"type": "minecraft:in_square"}
    configured("crater", f"{ID}:crater", {})
    placed("crater", one_in(3), square, height("OCEAN_FLOOR_WG"))
    configured("tar_pool", f"{ID}:tar_pool", {})
    placed("tar_pool", {"type": "minecraft:count", "count": 3}, square, height("OCEAN_FLOOR_WG"))
    configured("rust_boulder", "minecraft:forest_rock", {"state": {"Name": name("rust_rock")}})
    placed("rust_boulder", one_in(3), square, height("OCEAN_FLOOR"))
    def tree(ground):
        return {
            "trunk_provider": state("minecraft:dark_oak_log", axis="y"), "foliage_provider": state("minecraft:air"), "dirt_provider": state(name(ground)),
            "trunk_placer": {"type": "minecraft:forking_trunk_placer", "base_height": 4, "height_rand_a": 2, "height_rand_b": 2},
            "foliage_placer": {"type": "minecraft:blob_foliage_placer", "radius": 0, "offset": 0, "height": 0},
            "minimum_size": {"type": "minecraft:two_layers_feature_size", "limit": 1, "lower_size": 0, "upper_size": 1},
            "decorators": [], "ignore_vines": True, "force_dirt": False}

    configured("dead_tree", "minecraft:tree", tree("ash_rock"))
    configured("tar_tree", "minecraft:tree", tree("oily_ground"))

    def on(*blocks):
        return {"type": "minecraft:block_predicate_filter", "predicate": {"type": "minecraft:matching_blocks", "offset": [0, -1, 0], "blocks": [name(b) for b in blocks]}}

    placed("dead_tree", one_in(2), square, height("OCEAN_FLOOR"), on("ash", "ash_rock"))
    placed("tar_tree", {"type": "minecraft:count", "count": 2}, square, height("OCEAN_FLOOR"), on("oily_ground", "minecraft:mud"))
    write(DATA / "minecraft/tags/block/dead_bush_may_place_on.json", {"values": [name("ash"), name("ash_rock"), name("rust_soil"), name("oily_ground"), "minecraft:mud"]})
    # Dry grass grows on it.
    write(DATA / "minecraft/tags/block/dirt.json", {"values": [name("rust_soil")]})
    ores = [f"minecraft:ore_{o}" for o in (
        "dirt gravel granite_upper granite_lower diorite_upper diorite_lower andesite_upper andesite_lower tuff coal_upper coal_lower iron_upper iron_middle iron_small "
        "gold gold_lower redstone redstone_lower diamond diamond_medium diamond_large diamond_buried lapis lapis_buried copper").split()]

    def spawn(kind, weight, least=4, most=4):
        return {"type": f"minecraft:{kind}", "weight": weight, "minCount": least, "maxCount": most}

    def biome(file, temperature, downfall, effects, raw, rocks, plants, animals=()):
        write(DATA / ID / f"worldgen/biome/{file}.json", {
            "has_precipitation": downfall > 0, "temperature": temperature, "downfall": downfall, "creature_spawn_probability": 0.02,
            "effects": effects | {"mood_sound": {"sound": "minecraft:ambient.cave", "tick_delay": 6000, "block_search_extent": 8, "offset": 2.0}},
            "carvers": {"air": ["minecraft:cave", "minecraft:cave_extra_underground"]},
            # The order inside of each step is the one of Minecraft's own biomes, which the game insists on.
            "features": [raw, ["minecraft:lake_lava_underground"], ["minecraft:amethyst_geode", *rocks], ["minecraft:monster_room", "minecraft:monster_room_deep"], [], [],
                         [*ores, "minecraft:underwater_magma"], [], ["minecraft:spring_water", "minecraft:spring_lava"],
                         ["minecraft:glow_lichen", *plants], []],
            "spawn_costs": {}, "spawners": {
                "monster": [spawn("spider", 100), spawn("zombie", 95), spawn("zombie_villager", 5, 1, 1), spawn("skeleton", 100), spawn("creeper", 100), spawn("slime", 100),
                            spawn("enderman", 10, 1), spawn("witch", 5, 1, 1)],
                "ambient": [spawn("bat", 10, 8, 8)], "underground_water_creature": [spawn("glow_squid", 10, 4, 6)],
                "creature": [*animals], "axolotls": [], "water_creature": [], "water_ambient": [], "misc": []}})

    biome("ashen_craters", 1.2, 0.0, {
        "sky_color": 0x8E8C8A, "fog_color": 0xA09A94, "water_color": 0x5E6A60, "water_fog_color": 0x2A302C, "grass_color": 0x7A7464, "foliage_color": 0x6E6656,
        "particle": {"options": {"type": "minecraft:white_ash"}, "probability": 0.008}},
        [f"{ID}:crater"], [], ["minecraft:patch_dead_bush_badlands", f"{ID}:dead_tree"])
    biome("rust_flats", 1.6, 0.0, {
        "sky_color": 0xA8B4C0, "fog_color": 0xDCB48C, "water_color": 0x8A6A44, "water_fog_color": 0x4A3420, "grass_color": 0xEAB860, "foliage_color": 0xC89A50},
        [], [f"{ID}:rust_boulder"], ["minecraft:patch_grass_plain", "minecraft:patch_dead_bush"], [spawn("rabbit", 4, 2, 3), spawn("armadillo", 6, 2, 3)])
    biome("tar_basin", 0.9, 0.4, {
        "sky_color": 0x6E7272, "fog_color": 0x4C4E4A, "water_color": 0x2E2C26, "water_fog_color": 0x0E0D0B, "grass_color": 0x4E4C34, "foliage_color": 0x46442E,
        "particle": {"options": {"type": "minecraft:ash"}, "probability": 0.004}},
        [f"{ID}:tar_pool"], [], ["minecraft:patch_dead_bush", f"{ID}:tar_tree"])
    write(DATA / "minecraft/tags/worldgen/biome/is_overworld.json", {"values": [name(b) for b in ("ashen_craters", "rust_flats", "tar_basin")]})
    write(DATA / "c/tags/worldgen/biome/is_wasteland.json", {"values": [name(b) for b in ("ashen_craters", "rust_flats", "tar_basin")]})
    write(DATA / "c/tags/worldgen/biome/is_dry/overworld.json", {"values": [name(b) for b in ("ashen_craters", "rust_flats")]})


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
    for step in (belts, inserters, chests, machines, big_machines, nuclear, big_machines_2, sun_and_batteries, wild_ground, cards, oil, pipe_fluid, pipes, coupler, defence, special_turrets, circuits, deposits, items, sounds, language, recipes, technologies, guide, tags_and_loot, enemies, links, worldgen, test_rooms):
        step()
    small_machines.write_all(sys.modules[__name__])
    enemies_look.write_all(sys.modules[__name__])
    combat.write_all(sys.modules[__name__])
    armour.write_all(sys.modules[__name__])
    robots.write_all(sys.modules[__name__])
    late.write_all(sys.modules[__name__])
    large_machines.write_all(sys.modules[__name__])
    trains.write_all(sys.modules[__name__])
    rockets.write_all(sys.modules[__name__])
    giants.write_all(sys.modules[__name__])
    assembler_recipes()
    bridges.write_all(sys.modules[__name__])
    look.write_all(sys.modules[__name__])
    fullpass.write_all(sys.modules[__name__])
    outposts.write_all(sys.modules[__name__])
    ruins.write_all(sys.modules[__name__])
    manual.write_all(sys.modules[__name__])
    print(sum(1 for f in ROOT.rglob("*") if f.is_file()), "files")
