"""The part of assets.py that belongs to machinery that is more than one block in size but a single item: the giant pumpjack.

The data on top is merged into the tables of assets.py. The functions get that module as `a`, because it cannot be imported from here.
What moves is drawn by the game, see GiantPumpjack.java.
"""
MACHINES = {"giant_pumpjack": "Giant Pumpjack"}
# Blocks that come with a machine. Whoever breaks one of them gets the machine back.
BROUGHT = {"giant_outlet": "giant_pumpjack", "giant_skid": "giant_pumpjack", "giant_mast": "giant_pumpjack"}
TECHNOLOGIES = {
    "giant_pumpjacks": ("Giant Pumpjacks", ["large_pumpjacks", "blue_science"], 1, 1, 200, 30, ["giant_pumpjack"], 0, 1),
}
MADE = [
    ("giant_pumpjack", 1, 20, {"engine_unit": 10, "advanced_circuit": 10, "steel_plate": 50, "iron_gear": 40, "pipe": 20, "concrete": 20}),
]
GUIDE = {
    "giant_pumpjack": ("There Will Be Oil", "Place a giant pumpjack on an oil seep", "giant_pumpjack", "blue_science", "place", "giant_pumpjack"),
}
GREEN, DEEP, AMBER, DARK, PAD = (74, 127, 112), (53, 89, 79), (221, 164, 54), (75, 82, 91), (158, 158, 152)


def language(id):
    t = {f"block.{id}.{k}": MACHINES[v] for k, v in BROUGHT.items()}
    return t | {f"message.{id}.{k}": v for k, v in {
        "help.giant_pumpjack": "Pumps like 8 pumpjacks with a fifth less power. It is 3 blocks wide, 5 long and 4 high, and goes down in one piece: put it on an oil seep, and it reaches away from you. "
                               "Oil comes out beside the well",
        "needs_room": "Something is in the way at %s %s %s", "cell.skid": "base", "cell.mast": "mast", "big.worth.giant": "As good as %s pumpjacks"}.items()}


# ---- Pictures ----


def pumpjack(a):
    box = a.box
    # Even paint, so that parts of any size and direction go together. The game gives it its colour.
    a.save(a.noise(16, (242, 242, 242), 0.014, 603), "block/giant_paint")
    for name, color in (("green", GREEN), ("deep", DEEP), ("amber", AMBER), ("dark", DARK)):
        a.save(a.noise(16, color, 0.014, 604), f"block/giant_{name}")
    a.save(a.noise(16, PAD, 0.025, 605), "block/giant_pad")
    a.save(a.port(a.noise(16, GREEN, 0.014, 606), "crude_oil"), "block/giant_port")
    looks = {k: f"giant_{k}" for k in ("green", "deep", "amber", "dark", "pad", "port")} | {"pipe": "pipe"}
    slab = box((0, 0, 0), (16, 4, 16), "pad")

    a.model("block/giant_skid", looks, [slab])
    a.model("block/giant_outlet", looks, [
        slab, box((3, 4, 3), (13, 13, 13), {"up": "green", "down": "green", "*": "port"}),
        box((5, 5, 0), (11, 11, 3), "pipe"), box((0, 5, 5), (3, 11, 11), "pipe"), box((13, 5, 5), (16, 11, 11), "pipe")])
    # The well: a pipe to either side, and the seal through which the rod goes.
    a.model("block/giant_pumpjack", looks, [
        slab, box((4, 4, 4), (12, 5.5, 12), "dark"), box((5.5, 5.5, 5.5), (10.5, 12, 10.5), "green"), box((4.5, 11, 4.5), (11.5, 12.5, 11.5), "dark"),
        box((6.5, 12.5, 6.5), (9.5, 14.5, 9.5), "amber"), box((0, 5, 5), (5.5, 11, 11), "pipe"), box((10.5, 5, 5), (16, 11, 11), "pipe")])
    a.write(a.ASSETS / "models/block/giant_mast.json", {"textures": {"particle": f"{a.ID}:block/giant_green"}})
    a.variants("giant_pumpjack", {"active=false": "giant_pumpjack", "active=true": "giant_pumpjack"})
    for name in BROUGHT:
        a.variants(name, {"": name})

    # The whole machine, small enough for a hand. 3.2 texels for each block, and x is from its middle.
    def small(x0, y0, z0, x1, y1, z1, tex, turn=None, about=None):
        def to(x, y, z):
            return 8 + x * 3.2, y * 3.2 + 1.5, 8 + (z - 2.5) * 3.2
        extra = {"rotation": {"origin": list(to(*about)), "axis": "x", "angle": turn}} if turn else {}
        return box(tuple(round(v, 3) for v in to(x0, y0, z0)), tuple(round(v, 3) for v in to(x1, y1, z1)), tex, **extra)

    bearing = (0, 2.75, 2.5)
    parts = [small(-1.5, 0, 0, 1.5, 0.25, 5, "pad"), small(-0.32, 0.25, 0.18, 0.32, 0.85, 0.82, "green"), small(-0.09, 0.85, 0.42, 0.09, 2.7, 0.58, "dark"),
             small(-0.42, 0.25, 3.42, 0.42, 1.6, 4.38, "green"), small(-0.32, 0.25, 4.4, 0.32, 0.8, 4.85, "dark"),
             small(-0.16, 2.52, 1.2, 0.16, 2.98, 4.06, "green"), small(-1.02, 2.65, 3.8, 1.02, 2.85, 4, "dark"), small(-0.55, 2.6, 2.35, 0.55, 2.9, 2.65, "dark")]
    for turn in (-22.5, 0, 22.5):
        parts.append(small(-0.23, 2.36, 0.5, 0.23, 3.14, 1.3, "amber", turn, bearing))
    for x in (-0.46, 0.28):
        for turn in (-22.5, 22.5):
            parts.append(small(x, 0.25, 2.38, x + 0.18, 2.75, 2.62, "green", turn, bearing))
    for s in (-1, 1):
        parts += [small(s * 0.93 - 0.08, 1.2, 3.82, s * 0.93 + 0.08, 2.75, 3.98, "green"), small(s * 0.69 - 0.11, 0.55, 3.45, s * 0.69 + 0.11, 1.4, 4.35, "amber")]
    a.model("item/giant_pumpjack", looks, parts, gui_light="side", display={
        "gui": {"rotation": [20, 125, 0], "translation": [0, 0, 0], "scale": [0.85, 0.85, 0.85]},
        "ground": {"translation": [0, 3, 0], "scale": [0.4, 0.4, 0.4]}, "fixed": {"rotation": [0, 90, 0], "scale": [0.8, 0.8, 0.8]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.4, 0.4, 0.4]}, "firstperson_lefthand": {"rotation": [0, 225, 0], "scale": [0.4, 0.4, 0.4]}})


def write_all(a):
    pumpjack(a)
    for block, item in BROUGHT.items():
        a.write(a.DATA / a.ID / f"loot_table/blocks/{block}.json", {"type": "minecraft:block", "pools": [{
            "rolls": 1, "entries": [{"type": "minecraft:item", "name": a.name(item)}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
