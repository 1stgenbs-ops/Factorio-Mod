"""The part of assets.py that belongs to combat: spitters, worms, guns and what they shoot.

The data on top is merged into the tables of assets.py. The functions get that module as `a`, because it cannot be imported from here.
"""
import math

from PIL import Image, ImageDraw

# The same columns as in assets.py.
TECHNOLOGIES = {
    "military": ("Military", [], 1, 0, 10, 15, ["submachine_gun", "shotgun", "shotgun_shells"], 0),
    "military_2": ("Military 2", ["military", "piercing_rounds"], 1, 1, 20, 15, ["grenade"], 0),
    "military_3": ("Military 3", ["military_2", "blue_science"], 1, 1, 100, 60, ["combat_shotgun", "poison_capsule", "slowdown_capsule"], 0, 1),
    "military_4": ("Military 4", ["military_3", "explosives"], 1, 1, 150, 45, ["cluster_grenade", "piercing_shells"], 0, 1),
    "explosives": ("Explosives", ["sulfur"], 1, 1, 100, 15, ["explosives"], 0),
    "flamethrower": ("Flamethrower", ["military_2", "oil_processing"], 1, 1, 50, 30, ["flamethrower", "flame_fuel"], 0),
    "rocketry": ("Rocketry", ["explosives", "flamethrower"], 1, 1, 120, 15, ["rocket_launcher", "rocket"], 0),
    "explosive_rocketry": ("Explosive Rocketry", ["rocketry", "military_3"], 1, 1, 100, 30, ["explosive_rocket"], 0, 1),
    "uranium_rounds": ("Uranium Rounds", ["uranium_processing", "military_4"], 1, 1, 1000, 45, ["uranium_magazine"], 0, 1),
}
ITEMS = {
    "uranium_magazine": "Uranium Magazine", "pistol": "Pistol", "submachine_gun": "Submachine Gun", "shotgun": "Shotgun", "combat_shotgun": "Combat Shotgun",
    "rocket_launcher": "Rocket Launcher", "flamethrower": "Flamethrower", "shotgun_shells": "Shotgun Shells", "piercing_shells": "Piercing Shotgun Shells",
    "rocket": "Rocket", "explosive_rocket": "Explosive Rocket", "flame_fuel": "Flamethrower Fuel", "grenade": "Grenade", "cluster_grenade": "Cluster Grenade",
    "poison_capsule": "Poison Capsule", "slowdown_capsule": "Slowdown Capsule", "explosives": "Explosives",
}
# Recipes of assemblers: output, count, seconds, ingredients
MADE = [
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
]
SIZES = ("small", "medium", "big", "giant")
ENEMIES = [f"{size}_{kind}" for kind in ("skitter", "spitter", "worm") for size in SIZES]


def spitters_and_worms(a):
    save, shade, skin = a.save, a.shade, a.skin
    acid, bone, flesh = (190, 222, 52), (226, 214, 184), (150, 60, 66)
    for i, (kind, (shell, spot)) in enumerate(a.SKITTERS.items()):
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
        skin_color = tuple((c * 2 + b) // 3 for c, b in zip(shell, (206, 160, 140)))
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
    save(a.noise(16, acid, 0.16, 180), "entity/acid")
    for enemy in ENEMIES:
        a.write(a.ASSETS / f"models/item/{enemy}_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})


def arsenal(a):
    """Guns as small models with the barrel to the north, and pictures of what goes into them."""
    ID, box, noise, save, shade = a.ID, a.box, a.noise, a.save, a.shade

    save(noise(16, (74, 78, 86), 0.07, 190), "item/gun_metal")
    save(noise(16, (42, 44, 50), 0.07, 191), "item/gun_dark")
    save(noise(16, (134, 90, 54), 0.12, 192), "item/gun_wood")
    save(noise(16, (92, 104, 66), 0.06, 193), "item/gun_green")
    save(noise(16, (196, 70, 44), 0.06, 194), "item/gun_red")
    save(noise(16, (222, 176, 66), 0.06, 195), "item/gun_brass")

    def shape(name, elements, scale=1.0, back=0.0):
        textures = {k: f"{ID}:item/gun_{k}" for k in ("metal", "dark", "wood", "green", "red", "brass")}
        s = scale
        a.write(a.ASSETS / f"models/item/{name}.json", {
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
    a.write(a.ASSETS / "particles/tracer.json", {"textures": [f"{ID}:tracer"]})
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            # Four long rays, four short ones and a bright middle.
            u, v = abs(x - 7.5), abs(y - 7.5)
            light = max(1.3 - math.hypot(u, v) / 4, 1.1 - (min(u, v) * 1.6 + max(u, v)) / 8, 0.9 - (abs(u - v) * 1.2 + u + v) / 9)
            if light > 0.05:
                light = min(1, light * 1.5)
                img.putpixel((x, y), (255, int(170 + 80 * light), int(60 + 170 * light * light), int(255 * light)))
    save(img, "particle/flash")
    a.write(a.ASSETS / "particles/flash.json", {"textures": [f"{ID}:flash"]})


def language(ID):
    t = {}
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
    return t


def recipes(a):
    a.fluid_recipe("explosives", "chemistry", 4, {"minecraft:coal": 1, "sulfur": 1}, {"water": 10}, {"explosives": 2}, {})
    a.fluid_recipe("flame_fuel", "chemistry", 6, {"steel_plate": 5}, {"crude_oil": 100}, {"flame_fuel": 1}, {}, False)
    p, g = "iron_plate", "iron_gear"
    a.table_recipe("pistol", 1, ["PPC", " CP"], P=p, C="copper_plate")
    a.table_recipe("submachine_gun", 1, ["GPP", "CGP", " CG"], P=p, G=g, C="copper_plate")
    a.table_recipe("shotgun", 1, ["PPG", "CCW"], P=p, G=g, C="copper_plate", W="minecraft:stripped_oak_log")
    a.table_recipe("shotgun_shells", 1, ["CC", "PP"], P=p, C="copper_plate")
    a.table_recipe("grenade", 1, [" P ", "OOO", "POP"], P=p, O="minecraft:coal")


def damage(a):
    """The kinds of damage, and who counts as an insect."""
    for kind in ("shot", "blast", "flame", "poison", "acid"):
        a.write(a.DATA / a.ID / f"damage_type/{kind}.json", {"message_id": f"{a.ID}.{kind}", "scaling": "when_caused_by_living_non_player", "exhaustion": 0.1}
              | ({"effects": "burning"} if kind == "flame" else {}))
    types = a.DATA / "minecraft/tags/damage_type"
    for tag, kinds in {"no_knockback": ("bullet", "shot", "flame", "poison", "acid"), "is_projectile": ("shot", "acid"), "is_explosion": ("blast",),
                       "is_fire": ("flame",), "bypasses_armor": ("flame", "poison"), "bypasses_shield": ("flame", "poison")}.items():
        a.write(types / f"{tag}.json", {"values": [a.name(k) for k in kinds]})
    a.write(a.DATA / "minecraft/tags/entity_type/arthropod.json", {"values": [a.name(e) for e in ENEMIES]})


def write_all(a):
    for step in (spitters_and_worms, arsenal, recipes, damage):
        step(a)
