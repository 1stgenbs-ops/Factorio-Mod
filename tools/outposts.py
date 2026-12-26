"""Nether and End dimensional outposts: deposits, void crystals, worldgen, tags, recipe gates and JEI pages.

Runs last in assets.py, after look.py and fullpass.py, so that it can change recipes and add textures."""
import json
import random

from PIL import Image, ImageDraw

import look

NETHER = {"nether_quartz_deposit": "Nether Quartz Deposit", "brimstone_deposit": "Brimstone Deposit", "ancient_debris_vein": "Ancient Debris Vein"}
END = {"void_crystal_deposit": "Void Crystal Deposit"}
# Deposit and the ore tag of what it gives.
ORES = {"nether_quartz_deposit": "quartz", "brimstone_deposit": "sulfur", "ancient_debris_vein": "netherite_scrap", "void_crystal_deposit": "ender"}


def rock(base, seed, cracks):
    img = look.rock(base, seed, 0.8)
    rng = random.Random(seed)
    for _ in range(cracks):
        x, y = rng.randrange(16), rng.randrange(16)
        for i in range(rng.randrange(2, 5)):
            look.put(img, (x + i) % 16, (y + i // 2) % 16, look.shade(base, 0.7))
    return img


def textures(a):
    # Nether quartz: pale crystals with pink tips in dark red netherrack.
    img = rock((92, 36, 36), 901, 4)
    for x, y, h, w in ((3, 7, 6, 1), (8, 5, 4, 0), (12, 8, 6, 1), (5, 14, 4, 1), (10, 15, 4, 0), (14, 15, 3, 0), (1, 14, 3, 0)):
        look.crystal(img, x, y, h, (226, 214, 206), w)
    for x, y in ((3, 2), (12, 3), (5, 11)):
        look.put(img, x, y, (255, 246, 240))
    for x, y in ((4, 5), (13, 6), (6, 13)):
        look.put(img, x, y, (236, 190, 190))
    a.save(img, "block/nether_quartz_deposit")

    # Brimstone: yellow sulfur crusts and small vents in dark basalt.
    img = rock((58, 54, 56), 902, 5)
    c = (226, 206, 52)
    look.chunk(img, [(1, 2), (5, 1), (7, 3), (6, 6), (2, 6)], c)
    look.chunk(img, [(9, 2), (13, 1), (15, 4), (12, 6), (9, 5)], look.shade(c, 0.95))
    look.chunk(img, [(2, 9), (6, 8), (8, 11), (5, 13), (1, 12)], look.shade(c, 1.04))
    look.chunk(img, [(10, 9), (14, 8), (15, 12), (12, 14), (9, 12)], c)
    for x, y in ((4, 4), (11, 3), (4, 10), (12, 11)):
        look.put(img, x, y, (255, 246, 150))
    for x, y in ((8, 7), (7, 15), (15, 7)):
        look.put(img, x, y, (240, 120, 30))
    a.save(img, "block/brimstone_deposit")

    # Ancient debris: dark brown lumps with a metallic rim in blackstone.
    img = rock((44, 38, 40), 903, 4)
    c = (92, 62, 52)
    look.chunk(img, [(1, 2), (6, 1), (7, 4), (5, 6), (1, 5)], c, 1.6, 0.5)
    look.chunk(img, [(9, 3), (14, 2), (15, 6), (12, 7), (9, 6)], look.shade(c, 1.05), 1.6, 0.5)
    look.chunk(img, [(3, 9), (8, 8), (9, 12), (6, 14), (2, 13)], c, 1.6, 0.5)
    look.chunk(img, [(11, 10), (15, 9), (15, 13), (12, 15), (10, 13)], look.shade(c, 0.95), 1.6, 0.5)
    for x, y in ((3, 2), (11, 3), (5, 9), (13, 10)):
        look.put(img, x, y, (176, 124, 100))
    a.save(img, "block/ancient_debris_vein")

    # Void crystal: glowing purple crystals in dark obsidian.
    img = rock((26, 20, 36), 904, 3)
    c = (150, 70, 220)
    for x, y, h, w in ((3, 7, 6, 1), (8, 4, 4, 0), (12, 8, 7, 1), (5, 14, 4, 1), (10, 15, 4, 0), (14, 15, 3, 0), (1, 14, 3, 0)):
        look.crystal(img, x, y, h, c, w)
    for x, y in ((3, 2), (12, 2), (5, 11), (8, 1)):
        look.put(img, x, y, (236, 190, 255))
    a.save(img, "block/void_crystal_deposit")

    for name in (*NETHER, *END):
        a.write(a.ASSETS / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{a.ID}:block/{name}"}})
        a.write(a.ASSETS / f"blockstates/{name}.json", {"variants": {"": a.ref(name)}})
        a.item_model(name, name)

    # The void crystal item: a cluster of purple shards with a dark outline.
    img = Image.new("RGBA", (16, 16))
    look.crystal(img, 8, 13, 12, (150, 70, 220), 2)
    look.crystal(img, 4, 14, 7, (124, 54, 190), 1)
    look.crystal(img, 12, 14, 8, (170, 90, 236), 1)
    for x, y in ((8, 2), (7, 5), (12, 7), (4, 8)):
        look.put(img, x, y, (240, 206, 255))
    look.outline(img)
    a.save(img, "item/void_crystal")
    a.write(a.ASSETS / "models/item/void_crystal.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{a.ID}:item/void_crystal"}})


def add_ingredient(a, category, file, ingredient, count):
    path = a.DATA / a.ID / f"recipe/{category}/{file}.json"
    data = json.loads(path.read_text())
    data["ingredients"].append(a.ingredient(ingredient, count))
    a.write(path, data)


def recipes(a):
    # Nether gates.
    add_ingredient(a, "crafting", "processing_unit", "minecraft:quartz", 5)
    add_ingredient(a, "crafting", "rocket_fuel", "minecraft:blaze_powder", 1)
    add_ingredient(a, "crafting", "nuclear_reactor", "minecraft:netherite_ingot", 4)
    # The rocket silo: netherite, and the two boss drops once each.
    add_ingredient(a, "crafting", "rocket_silo", "minecraft:netherite_ingot", 10)
    add_ingredient(a, "crafting", "rocket_silo", "minecraft:nether_star", 1)
    add_ingredient(a, "crafting", "rocket_silo", "minecraft:dragon_breath", 4)
    # Repeatable endgame parts need void crystals from the outer End.
    add_ingredient(a, "crafting", "rocket_control_unit", "void_crystal", 2)
    add_ingredient(a, "crafting", "satellite", "void_crystal", 20)
    add_ingredient(a, "crafting", "satellite", "minecraft:ender_eye", 4)


def data(a):
    ID = a.ID
    for deposit, ore in ORES.items():
        a.write(a.DATA / f"c/tags/block/ores/{ore}.json", {"values": [f"{ID}:{deposit}"]})
    a.write(a.DATA / "c/tags/block/ores.json", {"values": [f"#c:ores/{d}" for d in a.DEPOSITS] + [f"#c:ores/{o}" for o in ORES.values()]})
    # Every tag that a recipe asks for holds a vanilla or Ferroworks item, so no recipe is ever uncraftable.
    a.write(a.DATA / "c/tags/item/gems/ender.json", {"values": [f"{ID}:void_crystal"]})
    gems = a.DATA / "c/tags/item/gems.json"
    values = json.loads(gems.read_text())["values"] if gems.exists() else []
    a.write(gems, {"values": values + ["#c:gems/ender"]})
    for tag in ("mineable/pickaxe", "needs_diamond_tool"):
        path = a.DATA / f"minecraft/tags/block/{tag}.json"
        values = json.loads(path.read_text())["values"]
        a.write(path, {"values": values + [f"{ID}:{d}" for d in ORES]})

    a.write(a.DATA / ID / "worldgen/configured_feature/outposts.json", {"type": f"{ID}:outposts", "config": {}})
    a.write(a.DATA / ID / "worldgen/placed_feature/outposts.json", {"feature": f"{ID}:outposts", "placement": []})
    for where in ("nether", "end"):
        a.write(a.DATA / ID / f"neoforge/biome_modifier/outposts_{where}.json", {
            "type": "neoforge:add_features", "biomes": f"#minecraft:is_{where}", "features": f"{ID}:outposts", "step": "underground_ores"})

    lang = a.ASSETS / "lang/en_us.json"
    t = json.loads(lang.read_text())
    t |= {f"block.{ID}.{k}": v for k, v in (NETHER | END).items()}
    t[f"item.{ID}.void_crystal"] = "Void Crystal"
    t["config.ferroworks.ancient_debris_yield"] = "Ancient debris in veins"
    t["config.ferroworks.ancient_debris_frequency"] = "Ancient debris veins"
    t[f"jei.{ID}.info.nether_outpost"] = (
        "Nether quartz deposits, brimstone deposits and ancient debris veins lie in the floors of the Nether, in every Nether biome, "
        "never on top of the bedrock roof or in the lava sea. Put drills on them: they give quartz, sulfur and ancient debris. "
        "Processing units need quartz, rocket fuel needs blaze powder, and nuclear reactors and the rocket silo need netherite. "
        "How much ancient debris the veins hold can be changed in the server config.")
    t[f"jei.{ID}.info.end_outpost"] = (
        "Void crystal deposits lie on the outer End islands, more than 500 blocks from the middle of the End, on solid end stone away from the edges. "
        "Drills on them give void crystals. Every rocket control unit needs 2 void crystals and every satellite 20, so bring them back from an End outpost, "
        "for example with a cross-dimensional link from another mod. The rocket silo itself needs a nether star and 4 dragon's breath, once.")
    a.write(lang, t)


def write_all(a):
    textures(a)
    recipes(a)
    data(a)
