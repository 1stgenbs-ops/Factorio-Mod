"""The Ferroworks Field Manual: its item, icon and recipe, and the redrawn void crystals.

The manual's pages are drawn in the game itself (ManualScreen, ManualScene) with real 3D blocks, so no diagram
pictures are made here.

Runs last in assets.py. Needs Pillow."""
import json
import math
import random

from PIL import Image, ImageDraw

# ---- Void crystals: sharp, angled, faceted shards ----

OUTLINE = (14, 8, 26)
DARK = (52, 22, 92)
DEEP = (92, 36, 150)
BODY = (138, 58, 206)
LIT = (186, 96, 240)
BRIGHT = (226, 140, 255)
EDGE = (244, 176, 255)
GLINT = (255, 240, 255)


SHARDS = (DARK, DEEP, BODY, LIT, BRIGHT, EDGE, GLINT)


def _shard(img, base, tip, width):
    """A pointed crystal from base to tip with a lit left facet, a bright ridge and a shaded right facet."""
    bx, by = base
    tx, ty = tip
    dx, dy = tx - bx, ty - by
    length = math.hypot(dx, dy)
    ux, uy = dx / length, dy / length
    nx, ny = -uy, ux
    w, h = img.size
    body, rim = set(), set()
    for y in range(h):
        for x in range(w):
            px, py = x + 0.5 - bx, y + 0.5 - by
            along = (px * ux + py * uy) / length
            across = px * nx + py * ny
            if along < 0 or along > 1.0:
                continue
            half = width * (0.7 + along) if along < 0.3 else width * max(0.0, 1 - (along - 0.3) / 0.7)
            if abs(across) <= half + 0.3:
                body.add((x, y, across / max(half, 0.01), along))
    cells = {(x, y) for x, y, _, _ in body}
    for x, y, _, _ in body:
        for ox in (-1, 0, 1):
            for oy in (-1, 0, 1):
                p = (x + ox, y + oy)
                if p not in cells and 0 <= p[0] < w and 0 <= p[1] < h:
                    rim.add(p)
    for x, y in rim:
        img.putpixel((x, y), OUTLINE + (255,))
    for x, y, side, along in body:
        if along > 0.88:
            c = BRIGHT
        elif side < -0.45:
            c = LIT
        elif side > 0.4:
            c = DEEP
        else:
            c = BODY if along < 0.55 else LIT
        if -0.2 <= side <= 0.15 and 0.25 < along < 0.85:
            c = BRIGHT
        img.putpixel((x, y), c + (255,))


def void_crystal():
    img = Image.new("RGBA", (16, 16))
    _shard(img, (5.0, 13.6), (1.4, 6.0), 1.35)
    _shard(img, (10.8, 13.6), (14.6, 5.2), 1.35)
    _shard(img, (7.6, 14.2), (9.8, 0.8), 1.7)
    # Dark rocky base the shards grow out of.
    for x in range(3, 13):
        for y in (14, 15):
            if y == 15 or img.getpixel((x, y))[3] == 0 or img.getpixel((x, y))[:3] == OUTLINE:
                img.putpixel((x, y), ((30, 16, 48) if y == 15 else (44, 24, 68)) + (255,))
    for x, y in ((3, 14), (12, 14)):
        img.putpixel((x, y), (30, 16, 48, 255))
    for x, y, c in ((9, 2, GLINT), (8, 6, EDGE), (2, 6, GLINT), (14, 5, GLINT)):
        img.putpixel((x, y), c + (255,))
    return img


def _end_stone():
    rng = random.Random(904)
    base = (214, 210, 150)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            f = 1 + rng.uniform(-0.06, 0.06)
            img.putpixel((x, y), tuple(int(c * f) for c in base) + (255,))
    crack = (150, 146, 96)
    for pts in (((0, 3), (2, 4), (3, 6)), ((12, 0), (11, 2), (13, 3)), ((0, 12), (2, 13), (3, 12)), ((14, 14), (15, 12)), ((7, 15), (8, 14))):
        for x, y in pts:
            img.putpixel((x, y), crack + (255,))
    for x, y in ((5, 1), (1, 8), (15, 7), (9, 9)):
        img.putpixel((x, y), (232, 228, 176, 255))
    return img


def void_crystal_deposit():
    img = _end_stone()
    _shard(img, (4.0, 12.5), (1.5, 5.5), 1.7)
    _shard(img, (12.0, 11.0), (14.5, 3.5), 1.7)
    _shard(img, (8.0, 14.0), (8.8, 2.0), 2.2)
    _shard(img, (12.5, 15.5), (10.5, 11.0), 1.3)
    for x, y, c in ((8, 4, GLINT), (2, 6, GLINT), (14, 5, EDGE), (9, 8, EDGE)):
        img.putpixel((x, y), c + (255,))
    return img




def book_icon():
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    # Dark steel cover with a spine and page edges.
    d.rectangle((2, 1, 13, 14), fill=(52, 58, 68), outline=(20, 22, 26))
    d.line([(3, 2), (12, 2)], (96, 104, 118))
    d.line([(3, 2), (3, 13)], (78, 86, 98))
    d.rectangle((4, 13, 13, 14), fill=(214, 214, 206))
    d.line([(12, 3), (12, 12)], (190, 190, 182))
    d.line([(4, 1), (4, 14)], (34, 38, 46))
    # Hazard stripe band across the cover.
    for x in range(5, 12):
        for y in range(4, 7):
            d.point((x, y), (232, 184, 36) if ((x + y) // 2) % 2 == 0 else (24, 24, 26))
    d.rectangle((5, 4, 11, 6), outline=None)
    # Gear emblem.
    d.rectangle((7, 8, 9, 11), fill=(200, 206, 214))
    d.rectangle((6, 9, 10, 10), fill=(200, 206, 214))
    d.point((8, 9), (52, 58, 68))
    d.point((8, 10), (52, 58, 68))
    return img


MANUAL = {
    "contents": "Contents",
    "contents.title": "Table of Contents",
    "contents.page": "Contents (%s/%s)",
    "view": "3D view",
    "hint": "Drag to turn, scroll to zoom",
    "spin.on": "Spin",
    "spin.off": "Still",
    "reset": "Reset",
    "all": "All",
    "layer.all": "All",
    "flow": "Flow",
    "keys": "Key blocks",
    "used": "Blocks used",
    "chapter.mining": "Mining",
    "chapter.logistics": "Belts & Inserters",
    "chapter.smelting": "Smelting",
    "chapter.power": "Power",
    "chapter.production": "Production",
    "chapter.oil": "Oil & Chemicals",
    "chapter.multiblocks": "Multiblocks",
    "chapter.nuclear": "Nuclear Power",
    "chapter.robots": "Logistics Robots",
    "chapter.rails": "Trains",
    "chapter.circuits": "Circuit Network",
    "chapter.defence": "Defence",
    "chapter.equipment": "Armour & Weapons",
    "chapter.worlds": "Ruins & Other Worlds",
    "chapter.space": "Space",
    "drilling.title": "Drilling & Ores",
    "drilling.head": "Only drills get ore out:",
    "drilling.1": "Deposits: iron, copper, coal, stone, tin, uranium.",
    "drilling.2": "Drills reach ore up to 15 blocks down.",
    "drilling.3": "Burner Drills burn fuel. Electric ones need power.",
    "drilling.4": "Uranium needs an electric drill and sulfuric acid.",
    "belts.title": "Belts & Inserters",
    "belts.head": "Move items around the factory:",
    "belts.1": "Belts: yellow, red fast, blue express.",
    "belts.2": "Underground belts pass under 4, 6 or 8 blocks.",
    "belts.3": "Splitters divide or merge lanes.",
    "belts.4": "Inserters take from behind, put in front.",
    "smelting.title": "Smelting & Furnaces",
    "smelting.head": "Ore becomes plates:",
    "smelting.1": "Stone and steel furnaces burn fuel.",
    "smelting.2": "Five furnaces join into a 2x2x2 furnace bank.",
    "smelting.3": "Electric furnaces need power, not fuel.",
    "smelting.4": "Large Electric Furnace: 3x3x3, like 4 of them.",
    "steam_power.title": "Early Power: Steam",
    "steam_power.head": "Your first electricity:",
    "steam_power.1": "Offshore Pump stands on water.",
    "steam_power.2": "Boiler burns coal, turns water into steam.",
    "steam_power.3": "Steam Engine turns steam into power.",
    "steam_power.4": "Poles spread it: small, medium, big, substation.",
    "solar.title": "Solar & Accumulators",
    "solar.head": "Power from sunlight:",
    "solar.1": "Solar Panels work in daylight, under open sky.",
    "solar.2": "Nothing at night or under a roof.",
    "solar.3": "Accumulators store extra power for the night.",
    "solar.4": "Grid uses sun first, then steam, batteries last.",
    "assemblers.title": "Assemblers & Research",
    "assemblers.head": "Machines that craft and research:",
    "assemblers.1": "Assemblers craft parts. Mk 2 and Mk 3 are faster.",
    "assemblers.2": "Labs use power and science packs.",
    "assemblers.3": "Press G to choose a technology.",
    "assemblers.4": "Packs: red, green, blue, purple, yellow, space.",
    "modules.title": "Modules & Beacons",
    "modules.head": "Upgrade cards change machines:",
    "modules.1": "Speed Cards: faster, but more power.",
    "modules.2": "Efficiency Cards: less power.",
    "modules.3": "Productivity Cards: extra output, slower.",
    "modules.4": "Beacons share cards up to 3 blocks away.",
    "oil.title": "Oil & Refining",
    "oil.head": "From seep to plastic:",
    "oil.1": "Pumpjacks pull crude oil from oil seeps.",
    "oil.2": "Pipes and pumps carry fluids. Tanks store them.",
    "oil.3": "Refineries make heavy oil, light oil, gas.",
    "oil.4": "Chemical Plants: plastic, sulfur, batteries, acid.",
    "multiblocks.title": "Multiblocks & Holograms",
    "multiblocks.head": "Big machines build themselves:",
    "multiblocks.1": "They form by themselves. No wrench needed.",
    "multiblocks.2": "Controller: bottom middle of the front.",
    "multiblocks.3": "Steel Casing on edges, Input and Output in walls.",
    "multiblocks.4": "Inspector shows a hologram of missing blocks.",
    "reactor_core.title": "Nuclear 1: Reactor Core",
    "reactor_core.head": "Smallest reactor: 7 wide, 10 tall.",
    "reactor_core.1": "Fuel Channels stand in columns inside.",
    "reactor_core.2": "Control Rods hang under the roof.",
    "reactor_core.3": "Input Block: fuel cells and water.",
    "reactor_core.4": "Output: steam, or heat to a Heat Pipe.",
    "steam_turbines.title": "Nuclear 2: Steam & Turbines",
    "steam_turbines.head": "Two ways to make power:",
    "steam_turbines.1": "Direct: water in, steam out to the Turbine.",
    "steam_turbines.2": "Or Heat Pipe to an Exchanger.",
    "steam_turbines.3": "Exchanger steam leaves from the top.",
    "steam_turbines.4": "Pole beside the Turbine control block. It runs only when the grid needs power.",
    "safety.title": "Nuclear 3: Cooling & Meltdowns",
    "safety.head": "Watch the core temperature:",
    "safety.1": "500°C: superheated steam starts.",
    "safety.2": "600-950°C: auto rods lower.",
    "safety.3": "1,000°C: safety shutdown.",
    "safety.4": "1,200°C: meltdown, if ferroworksMeltdown is on.",
    "robots.title": "Logistics & Robots",
    "robots.head": "Robots carry and build:",
    "robots.1": "Roboports need power and robots inside.",
    "robots.2": "Logistic robots move items between chests.",
    "robots.3": "Construction robots build blueprints, repair.",
    "robots.4": "Chests: provider, storage, buffer, requester.",
    "trains.title": "Trains & Rail Networks",
    "trains.head": "Move goods far:",
    "trains.1": "Lay rails. Put locomotives and wagons on them.",
    "trains.2": "Name train stops beside the track.",
    "trains.3": "Rail signals split the track into blocks.",
    "trains.4": "Inserters reach wagons only at a train stop.",
    "circuits.title": "Circuit Network",
    "circuits.head": "Signals on red and green wires:",
    "circuits.1": "Right-click two blocks with a wire to connect.",
    "circuits.2": "Chests, tanks and poles send their contents.",
    "circuits.3": "Constant, arithmetic, decider combinators.",
    "circuits.4": "Signals switch machines and inserters on or off.",
    "defence.title": "Defense & Turrets",
    "defence.head": "Skitters follow your pollution:",
    "defence.1": "Walls hold them back.",
    "defence.2": "Gun Turrets shoot magazines, 18 blocks.",
    "defence.3": "Laser Turrets beam with power, 24 blocks.",
    "defence.4": "Flamethrower Turrets spray oil, 12 blocks.",
    "armour.title": "Armor, Equipment & Weapons",
    "armour.head": "Protect yourself:",
    "armour.1": "Light and Heavy Armour cover the whole body.",
    "armour.2": "Modular Armour: 5x5 grid. Press K.",
    "armour.3": "Power Armour grids: 6x8, MK2 10x10.",
    "armour.4": "Shields, exoskeletons, roboports, guns, grenades.",
    "ruins.title": "Abandoned Ruins & Loot",
    "ruins.head": "Old factories to salvage:",
    "ruins.1": "Overworld: mining outposts, compounds, portals.",
    "ruins.2": "Nether: extraction bunkers and relay portals.",
    "ruins.3": "Chests hold plates, circuits, science, parts.",
    "ruins.4": "Factory ruins sometimes hold cards or turrets.",
    "outposts.title": "Dimensional Outposts",
    "outposts.head": "Deposits in other worlds:",
    "outposts.1": "Nether: quartz deposits, brimstone for sulfur.",
    "outposts.2": "Ancient debris veins are rarer.",
    "outposts.3": "Void crystals: outer End islands.",
    "outposts.4": "Outer End: over 500 blocks from 0, 0.",
    "rocket_silo.title": "Rocket Silo & Space Science",
    "rocket_silo.head": "The road to space:",
    "rocket_silo.1": "Silo: 5x4x5, open 3x3 bay in the roof.",
    "rocket_silo.2": "Each part: light structure, fuel, control unit.",
    "rocket_silo.3": "100 parts make a rocket.",
    "rocket_silo.4": "Launch a satellite: 1,000 space science packs.",
}


def write_all(a):
    ID = a.ID
    # The old baked diagram pictures are gone; the manual renders real blocks now.
    old = a.ASSETS / "textures/gui/manual"
    if old.exists():
        for png in old.glob("*.png"):
            png.unlink()
        old.rmdir()
    a.save(book_icon(), "item/field_manual")
    a.item_model("field_manual")
    a.save(void_crystal(), "item/void_crystal")
    a.save(void_crystal_deposit(), "block/void_crystal_deposit")

    # One book and one iron gear, by hand and in assemblers.
    a.write(a.DATA / ID / "recipe/table/field_manual.json", {
        "type": "minecraft:crafting_shapeless", "category": "misc",
        "ingredients": [{"item": "minecraft:book"}, {"item": f"{ID}:iron_gear"}],
        "result": {"id": f"{ID}:field_manual", "count": 1}})
    a.write(a.DATA / ID / "recipe/crafting/field_manual.json", {
        "type": f"{ID}:machine", "category": "crafting", "seconds": 1,
        "ingredients": [{"item": "minecraft:book", "count": 1}, {"item": f"{ID}:iron_gear", "count": 1}],
        "results": [{"item": f"{ID}:field_manual", "count": 1}]})

    lang = a.ASSETS / "lang/en_us.json"
    t = json.loads(lang.read_text())
    # Pages that were taken out leave no old words behind.
    t = {k: v for k, v in t.items() if not k.startswith(f"manual.{ID}.")}
    t[f"item.{ID}.field_manual"] = "Ferroworks Field Manual"
    t[f"message.{ID}.help.field_manual"] = "Right-click to open the illustrated guide"
    t |= {f"manual.{ID}.{k}": v for k, v in MANUAL.items()}
    a.write(lang, t)
