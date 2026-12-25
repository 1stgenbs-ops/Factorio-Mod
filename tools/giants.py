"""The part of assets.py that belongs to machinery that is more than one block in size but a single item: the giant pumpjack, and
gear wheels with their axles.

The data on top is merged into the tables of assets.py. The functions get that module as `a`, because it cannot be imported from here.
What moves is drawn by the game, see GiantPumpjack.java and GearRenderer.java.
"""
import math

from PIL import Image, ImageDraw

GEARS = {"axle": 0, "small_gear_wheel": 8, "gear_wheel": 24, "giant_gear_wheel": 40}
MACHINES = {"giant_pumpjack": "Giant Pumpjack", "axle": "Axle", "small_gear_wheel": "Small Gear Wheel", "gear_wheel": "Gear Wheel", "giant_gear_wheel": "Giant Gear Wheel"}
# Blocks that come with a machine. Whoever breaks one of them gets the machine back.
BROUGHT = {"giant_outlet": "giant_pumpjack", "giant_skid": "giant_pumpjack", "giant_mast": "giant_pumpjack"}
TECHNOLOGIES = {
    "gear_trains": ("Gear Trains", ["automation"], 1, 0, 20, 10, ["gear_wheel", "axle", "small_gear_wheel", "giant_gear_wheel"], 0),
    "giant_pumpjacks": ("Giant Pumpjacks", ["large_pumpjacks", "blue_science"], 1, 1, 200, 30, ["giant_pumpjack"], 0, 1),
}
MADE = [
    ("axle", 2, 0.5, {"iron_stick": 4}),
    ("small_gear_wheel", 1, 0.5, {"iron_gear": 1, "iron_stick": 1}),
    ("gear_wheel", 1, 1, {"iron_gear": 4, "iron_stick": 2}),
    ("giant_gear_wheel", 1, 2, {"iron_gear": 10, "iron_stick": 4}),
    ("giant_pumpjack", 1, 20, {"engine_unit": 10, "advanced_circuit": 10, "steel_plate": 50, "iron_gear": 40, "pipe": 20, "concrete": 20}),
]
GUIDE = {
    "gears": ("Well Oiled", "Research Gear Trains and place a gear wheel. Hold another one against its side, and their teeth meet", "gear_wheel", "assembler",
              "place", "small_gear_wheel", "gear_wheel", "giant_gear_wheel"),
    "giant_pumpjack": ("There Will Be Oil", "Place a giant pumpjack on an oil seep", "giant_pumpjack", "blue_science", "place", "giant_pumpjack"),
}
RED, CREAM, DARK, BRONZE = (190, 64, 48), (232, 221, 196), (78, 84, 92), (210, 154, 76)


def language(id):
    t = {f"block.{id}.{k}": MACHINES[v] for k, v in BROUGHT.items()}
    return t | {f"message.{id}.{k}": v for k, v in {
        "help.giant_pumpjack": "Pumps like 8 pumpjacks with a fifth less power. It is 3 blocks wide, 9 long and 7 high, and goes down in one piece: put it on an oil seep, and it reaches away from you. "
                               "Oil comes out beside the well",
        "help.axle": "Carries the turning of gear wheels on, in a straight line",
        "help.gear_wheel": "Turns when its axle touches a running machine, or with a redstone signal. Hold it against the side of another wheel, and it goes where their teeth meet",
        "gear.stuck": "Jammed: these wheels would have to turn in two ways at once", "gear.clash": "It would cut into another gear wheel",
        "gear.blocked": "Something is where this wheel would meet the other one",
        "gear.axle": "Turns together with %s others", "gear.wheel": "%s teeth, turns together with %s others",
        "needs_room": "Something is in the way at %s %s %s", "cell.skid": "base", "cell.mast": "mast", "big.worth.giant": "As good as %s pumpjacks"}.items()}


# ---- Pictures ----


def paint(a, color, seed):
    """Painted steel, with a few scratches."""
    img = a.noise(16, color, 0.025, seed)
    d = ImageDraw.Draw(img)
    for i in range(5):
        x, y = (seed * 7 + i * 5) % 14, (seed * 3 + i * 7) % 16
        d.line([(x, y), (x + 1 + i % 2, y)], a.shade(color, 0.9 if i % 2 else 1.06))
    return img


def brushed(a, color, seed):
    img = a.noise(16, color, 0.03, seed)
    d = ImageDraw.Draw(img)
    for y in range(0, 16, 4):
        d.line([(0, y), (15, y)], a.shade(color, 0.93))
    return img


def stripes():
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), (228, 180, 44, 255) if (x + y) % 8 < 4 else (44, 44, 48, 255))
    return img


def deck(a):
    """Plates with a pattern on which nobody slips."""
    img = a.noise(16, DARK, 0.04, 611)
    d = ImageDraw.Draw(img)
    for y in range(1, 16, 4):
        for x in range(1, 16, 4):
            if (x + y) // 4 % 2:
                d.line([(x, y), (x + 1, y)], a.shade(DARK, 1.35))
            else:
                d.line([(x, y), (x, y + 1)], a.shade(DARK, 1.35))
    return img


def wheel_icon(teeth):
    """The picture of a gear wheel in the inventory, drawn large and then made smaller."""
    size, big = 32, 256
    img = Image.new("RGBA", (big, big))
    d = ImageDraw.Draw(img)
    # Fewer teeth than in the world, so that one can tell them apart.
    shown, reach = {8: (8, 88), 24: (12, 108), 40: (18, 126)}[teeth]
    c, root = big / 2, reach * (0.74 if teeth == 8 else 0.84)
    edge = tuple(round(v * 0.55) for v in BRONZE)

    def ring(radius, grow, color):
        points = []
        for i in range(shown):
            for at, far in ((-0.30, 0), (-0.17, 1), (0.17, 1), (0.30, 0)):
                w = (i + at) * math.tau / shown
                f = (reach if far else root) - grow
                points.append((c + f * math.cos(w), c + f * math.sin(w)))
        d.polygon(points, color)

    ring(reach, 0, edge)
    ring(reach, 9, BRONZE)
    if teeth > 8:
        inner = root * (0.68 if teeth == 24 else 0.74)
        d.ellipse((c - inner - 7, c - inner - 7, c + inner + 7, c + inner + 7), edge)
        d.ellipse((c - inner, c - inner, c + inner, c + inner), (0, 0, 0, 0))
        spokes = 4 if teeth == 24 else 6
        for i in range(spokes):
            w = i * math.tau / spokes
            d.line([(c, c), (c + (inner + 6) * math.cos(w), c + (inner + 6) * math.sin(w))], (92, 98, 106), 26)
            d.line([(c, c), (c + (inner + 2) * math.cos(w), c + (inner + 2) * math.sin(w))], (146, 152, 160), 12)
    hub = 34
    d.ellipse((c - hub, c - hub, c + hub, c + hub), (92, 98, 106))
    d.ellipse((c - hub + 9, c - hub + 9, c + hub - 9, c + hub - 9), (164, 170, 178))
    d.ellipse((c - 11, c - 11, c + 11, c + 11), (54, 58, 64))
    small = img.resize((size, size), Image.LANCZOS)
    # Items have no pixels that one can half see through.
    for y in range(size):
        for x in range(size):
            r, g, b, alpha = small.getpixel((x, y))
            small.putpixel((x, y), (r, g, b, 255) if alpha > 120 else (0, 0, 0, 0))
    return small


def axle_icon():
    img = Image.new("RGBA", (32, 32))
    d = ImageDraw.Draw(img)
    d.line([(5, 26), (26, 5)], (58, 62, 70), 7)
    d.line([(5, 25), (25, 5)], (146, 152, 160), 4)
    d.line([(5, 24), (24, 5)], (196, 202, 208), 1)
    for x, y in ((5, 26), (26, 5)):
        d.ellipse((x - 3, y - 3, x + 3, y + 3), (92, 98, 106), (46, 50, 56))
    return img


def gears(a):
    a.save(brushed(a, (236, 236, 236), 601), "block/gear_bronze")
    a.write(a.ASSETS / "models/block/turning.json", {"textures": {"particle": f"{a.ID}:block/gear_bronze_dust"}})
    a.save(paint(a, BRONZE, 602), "block/gear_bronze_dust")
    for name, teeth in GEARS.items():
        a.variants(name, {"": "turning"})
        a.save(wheel_icon(teeth) if teeth else axle_icon(), f"item/{name}")
        a.item_model(name)


def pumpjack(a):
    box = a.box
    a.save(paint(a, (240, 240, 240), 603), "block/giant_paint")
    a.save(brushed(a, (226, 228, 232), 604), "block/giant_steel")
    a.save(stripes(), "block/giant_stripes")
    a.save(deck(a), "block/giant_deck")
    a.save(paint(a, RED, 605), "block/giant_red")
    a.save(paint(a, CREAM, 606), "block/giant_cream")
    a.save(brushed(a, DARK, 607), "block/giant_dark")
    side = a.noise(16, DARK, 0.04, 612)
    d = ImageDraw.Draw(side)
    d.line([(0, 8), (15, 8)], a.shade(DARK, 1.4))
    d.line([(0, 15), (15, 15)], a.shade(DARK, 0.6))
    for x in (2, 7, 12):
        d.point((x, 11), a.shade(DARK, 1.6))
    a.save(side, "block/giant_side")
    a.save(a.port(paint(a, RED, 608), "crude_oil"), "block/giant_port")
    looks = {"dark": "giant_dark", "deck": "giant_deck", "side": "giant_side", "red": "giant_red", "cream": "giant_cream", "port": "giant_port", "pipe": "pipe"}
    base = {"up": "deck", "down": "dark", "*": "side"}

    a.model("block/giant_skid", looks, [box((0, 0, 0), (16, 8, 16), base)])
    a.model("block/giant_outlet", looks, [
        box((0, 0, 0), (16, 3, 16), base), box((3, 3, 3), (13, 13, 13), {"up": "red", "down": "red", "*": "port"}),
        box((5, 5, 0), (11, 11, 3), "pipe"), box((0, 5, 5), (3, 11, 11), "pipe"), box((13, 5, 5), (16, 11, 11), "pipe")])
    # The well: a pipe to either side, two valves, and the seal through which the rod goes.
    a.model("block/giant_pumpjack", looks, [
        box((0, 0, 0), (16, 3, 16), base), box((4, 3, 4), (12, 5, 12), "dark"), box((5.5, 5, 5.5), (10.5, 11, 10.5), "red"), box((4.5, 11, 4.5), (11.5, 12, 11.5), "dark"),
        box((6.5, 12, 6.5), (9.5, 15.5, 9.5), "cream"), box((0, 6, 6), (5.5, 10, 10), "pipe"), box((10.5, 6, 6), (16, 10, 10), "pipe"),
        box((2, 10, 7.5), (3, 12, 8.5), "dark"), box((1, 12, 6.5), (4, 12.7, 9.5), "red"), box((13, 10, 7.5), (14, 12, 8.5), "dark"), box((12, 12, 6.5), (15, 12.7, 9.5), "red")])
    a.write(a.ASSETS / "models/block/giant_mast.json", {"textures": {"particle": f"{a.ID}:block/giant_cream"}})
    a.variants("giant_pumpjack", {"active=false": "giant_pumpjack", "active=true": "giant_pumpjack"})
    for name in BROUGHT:
        a.variants(name, {"": name})

    # The whole machine, small enough for a hand. 3.2 texels for each block.
    def small(x0, y0, z0, x1, y1, z1, tex, turn=None, about=None):
        def to(x, y, z):
            return 8 + (x - 1.5) * 3.2, y * 3.2 - 3, 8 + (z - 4.5) * 3.2
        extra = {"rotation": {"origin": list(to(*about)), "axis": "x", "angle": turn}} if turn else {}
        return box(tuple(round(v, 3) for v in to(x0, y0, z0)), tuple(round(v, 3) for v in to(x1, y1, z1)), tex, **extra)

    parts = [small(0, 0, 0, 3, 0.5, 9, base), small(1.2, 0.5, 0.2, 1.8, 1, 0.8, "red"), small(1.42, 1, 0.42, 1.58, 4.6, 0.58, "dark"),
             small(1, 0.5, 6.95, 2, 2.7, 8.05, "red"), small(1.1, 0.5, 8.2, 1.9, 1.3, 8.9, "dark"),
             small(1.38, 4.8, 1, 1.62, 5.25, 7.7, "red"), small(1.2, 4.1, 0.5, 1.8, 5.9, 1.3, "cream"), small(0.4, 4.9, 7.4, 2.6, 5.1, 7.6, "dark"),
             small(1.1, 4.7, 4.3, 1.9, 4.95, 4.7, "dark")]
    for x in (0.7, 2.1):
        for turn in (-22.5, 22.5):
            parts.append(small(x, 0.3, 4.4, x + 0.2, 4.9, 4.6, "cream", turn, (x, 4.9, 4.5)))
    for x in (0.4, 2.4):
        parts += [small(x, 2.2, 7.42, x + 0.15, 5, 7.58, "cream"), small(x + 0.02, 1.2, 6.6, x + 0.2, 2.3, 7.6, "red")]
    a.model("item/giant_pumpjack", looks, parts, gui_light="side", display={
        "gui": {"rotation": [20, 125, 0], "translation": [0, -0.5, 0], "scale": [0.5, 0.5, 0.5]},
        "ground": {"translation": [0, 3, 0], "scale": [0.3, 0.3, 0.3]}, "fixed": {"rotation": [0, 90, 0], "scale": [0.5, 0.5, 0.5]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.3, 0.3, 0.3]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.2, 0.2, 0.2]}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.2, 0.2, 0.2]}})


def write_all(a):
    gears(a)
    pumpjack(a)
    for block, item in BROUGHT.items():
        a.write(a.DATA / a.ID / f"loot_table/blocks/{block}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": a.name(item)}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
