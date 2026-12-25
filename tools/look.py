"""The part of assets.py that gives machines, deposits and items a sharper industrial look, and the headline machines a shape of their own.

It runs after every other part, and draws over the pictures they made. The functions get assets.py as `a`, because it cannot be imported from here.
Light comes from the top left, as in the rest of the mod.
"""
import json
import math
import random

from PIL import Image, ImageDraw

GLOW = {"shade": False, "neoforge_data": {"block_light": 15, "sky_light": 15}}

STEEL = (118, 126, 138)
DARK = (58, 63, 72)
INK = (22, 24, 28)


def shade(c, f):
    return tuple(max(0, min(255, round(v * f))) for v in c[:3])


def mix(a, b, t):
    return tuple(round(p + (q - p) * t) for p, q in zip(a[:3], b[:3]))


def put(img, x, y, c):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((int(x), int(y)), tuple(c[:3]) + (255,))


def rect(img, x0, y0, x1, y1, c):
    for y in range(int(y0), int(y1) + 1):
        for x in range(int(x0), int(x1) + 1):
            put(img, x, y, c)


def brushed(color, seed, spread=0.035, vertical=False):
    """Sheet metal with a faint grain along one direction."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    lines = [rng.uniform(-spread, spread) for _ in range(16)]
    for y in range(16):
        for x in range(16):
            g = lines[x if vertical else y] + rng.uniform(-spread, spread) * 0.6
            img.putpixel((x, y), shade(color, 1 + g) + (255,))
    return img


def bevel(img, x0, y0, x1, y1, color, light=1.32, dark=0.55, width=1):
    """A raised edge: lit on the top and left, dark on the bottom and right."""
    for w in range(width):
        f_l, f_d = (light, dark) if w == 0 else (1 + (light - 1) * 0.45, 1 - (1 - dark) * 0.45)
        for x in range(x0 + w, x1 - w + 1):
            put(img, x, y0 + w, shade(color, f_l))
            put(img, x, y1 - w, shade(color, f_d))
        for y in range(y0 + w, y1 - w + 1):
            put(img, x0 + w, y, shade(color, f_l * 0.97))
            put(img, x1 - w, y, shade(color, f_d * 1.06))


def sunk(img, x0, y0, x1, y1, color, dark=0.5, light=1.25):
    """A recessed edge: dark on the top and left, lit on the bottom and right."""
    bevel(img, x0, y0, x1, y1, color, dark, light)


def bolt(img, x, y, color):
    put(img, x, y, shade(color, 1.45))
    put(img, x + 1, y + 1, shade(color, 0.45))


def bolts(img, color, pts=((1, 1), (14, 1), (1, 14), (14, 14))):
    for x, y in pts:
        bolt(img, x, y, color)


def louvres(img, x0, y0, x1, y1, color, step=2):
    """Slanted slots cut into a wall, each with a lit lip under it."""
    for y in range(y0, y1 + 1, step):
        for x in range(x0, x1 + 1):
            put(img, x, y, shade(color, 0.38))
        if y + 1 <= y1:
            for x in range(x0, x1 + 1):
                put(img, x, y + 1, shade(color, 1.22))


def led(img, x, y, color, lit=True):
    if lit:
        put(img, x, y, shade(color, 1.35))
        put(img, x + 1, y, color)
        put(img, x, y + 1, color)
        put(img, x + 1, y + 1, shade(color, 0.7))
    else:
        c = mix(color, (30, 30, 34), 0.72)
        rect(img, x, y, x + 1, y + 1, c)
        put(img, x, y, shade(c, 1.3))


def frame(color, seed, width=2, rivets=True):
    """A plate inside a raised frame of steel."""
    img = brushed(color, seed)
    bevel(img, 0, 0, 15, 15, color, 1.28, 0.58, width)
    if width >= 2:
        sunk(img, width, width, 15 - width, 15 - width, color, 0.62, 1.12)
    if rivets:
        bolts(img, color)
    return img


def recess(img, x0, y0, x1, y1, inner, edge):
    rect(img, x0, y0, x1, y1, inner)
    sunk(img, x0, y0, x1, y1, edge, 0.45, 1.3)


# ---------------------------------------------------------------- machines

def furnace_textures(a):
    # Electric furnace: pale steel housing, dark chamber, cooling fins on the sides.
    e = (150, 157, 167)
    for lit in (False, True):
        img = frame(e, 81, 2)
        recess(img, 3, 4, 12, 13, (30, 32, 38), e)
        if lit:
            for y in (6, 8, 10):
                for x in range(5, 11):
                    put(img, x, y, (255, 150, 52) if (x + y) % 3 else (255, 214, 120))
            rect(img, 5, 11, 10, 12, (214, 84, 28))
        else:
            for y in (6, 8, 10):
                for x in range(5, 11):
                    put(img, x, y, (92, 62, 54) if x % 3 else (70, 50, 46))
        # Control strip on top of the door.
        rect(img, 3, 2, 12, 3, shade(e, 0.7))
        led(img, 4, 2, (110, 230, 90), lit)
        led(img, 10, 2, (240, 170, 50), lit)
        a.save(img, f"block/electric_furnace_front" + ("_on" if lit else ""))
    side = frame(e, 83, 2)
    recess(side, 3, 4, 12, 12, shade(e, 0.62), e)
    louvres(side, 4, 5, 11, 11, shade(e, 0.8), 2)
    a.save(side, "block/electric_furnace_side")
    top = frame(shade(e, 0.92), 82, 2)
    recess(top, 4, 4, 11, 11, shade(e, 0.7), e)
    for x in (5, 7, 9, 11):
        for y in range(5, 11):
            put(top, x, y, shade(e, 1.2))
            put(top, x - 1, y, shade(e, 0.5))
    a.save(top, "block/electric_furnace_top")

    # Steel furnace: riveted steel plates, a heavy door with a handle.
    s = (118, 128, 142)
    front = frame(s, 9, 2)
    recess(front, 3, 4, 12, 13, (40, 42, 48), s)
    bevel(front, 4, 5, 11, 12, (70, 76, 86), 1.3, 0.6)
    rect(front, 5, 6, 10, 11, (58, 62, 70))
    rect(front, 6, 8, 9, 9, (150, 156, 166))
    put(front, 6, 8, (210, 216, 224))
    for x in (4, 11):
        put(front, x, 5, shade(s, 1.4))
        put(front, x, 12, shade(s, 0.5))
    a.save(front, "block/steel_furnace_front")
    for lit in (False, True):
        side = frame(s, 8, 2)
        recess(side, 3, 9, 12, 13, (26, 24, 24), s)
        for x in (4, 7, 10):
            rect(side, x, 10, x + 1, 12, (236, 120, 36) if lit else (48, 42, 40))
            if lit:
                rect(side, x, 12, x + 1, 12, (255, 214, 96))
        louvres(side, 4, 3, 11, 6, s, 2)
        a.save(side, "block/steel_furnace_side" + ("_on" if lit else ""))
    top = frame(shade(s, 0.95), 10, 2)
    recess(top, 3, 3, 9, 9, (34, 34, 38), s)
    rect(top, 4, 4, 8, 8, (26, 25, 26))
    a.save(top, "block/steel_furnace_top")


def assembler_textures(a):
    for name, c, seed in (("assembler", (84, 110, 142), 14), ("assembler_2", (78, 128, 98), 35), ("assembler_3", (156, 144, 82), 420)):
        side = frame(c, seed, 2)
        recess(side, 3, 3, 12, 8, shade(c, 0.45), c)
        louvres(side, 4, 4, 11, 7, shade(c, 0.9), 2)
        rect(side, 2, 10, 13, 10, shade(c, 1.3))
        rect(side, 2, 11, 13, 11, shade(c, 0.6))
        for x in range(2, 14):
            put(side, x, 13, (226, 180, 54) if (x // 2) % 2 else (34, 36, 42))
        a.save(side, f"block/{name}_side")
        top = frame(c, seed + 1, 2)
        recess(top, 2, 2, 13, 13, (40, 44, 52), c)
        a.save(top, f"block/{name}_top")


def boiler_textures(a):
    brick = (118, 76, 60)
    mortar = (70, 46, 40)
    for name, seed in (("boiler_front", 222), ("boiler_side", 223)):
        img = brushed(brick, seed, 0.05)
        d = ImageDraw.Draw(img)
        for row in range(4):
            y = row * 4
            d.line([(0, y + 3), (15, y + 3)], mortar)
            for x in range((row % 2) * 4, 17, 8):
                d.line([(x, y), (x, y + 2)], mortar)
            d.line([(0, y), (15, y)], shade(brick, 1.18))
        # Iron bands top and bottom.
        for y0 in (0, 14):
            rect(img, 0, y0, 15, y0 + 1, (92, 98, 108) if y0 else (104, 110, 120))
        rect(img, 0, 1, 15, 1, (60, 64, 72))
        rect(img, 0, 14, 15, 14, (140, 146, 156))
        bolts(img, (120, 126, 136), ((1, 0), (14, 0), (1, 14), (14, 14)))
        if name == "boiler_front":
            recess(img, 3, 8, 12, 13, (24, 22, 22), (92, 98, 108))
            rect(img, 3, 8, 12, 8, (150, 156, 166))
        a.save(img, f"block/{name}")


def steam_textures(a):
    """The control of the steam turbine: a brass rimmed dial in a steel frame."""
    pass


def lab_textures(a):
    white = (198, 204, 210)
    for lit in (False, True):
        img = frame(white, 38, 1, rivets=False)
        bolts(img, white, ((1, 1), (14, 1)))
        # Screen with a trace.
        recess(img, 2, 9, 13, 13, (16, 24, 32), (112, 118, 128))
        line = (96, 236, 214) if lit else (46, 72, 78)
        for x, y in enumerate((12, 11, 12, 10, 11, 10, 11, 12, 10, 11)):
            put(img, 3 + x, y, line)
            if lit:
                put(img, 3 + x, y + 1 if y < 12 else y, mix(line, (16, 24, 32), 0.55))
        led(img, 12, 2, (110, 230, 90), lit)
        # Vents on the left.
        for y in (3, 5, 7):
            rect(img, 3, y, 8, y, shade(white, 0.62))
        a.save(img, "block/lab_front" + ("_on" if lit else ""))
    side = frame(white, 40, 1, rivets=False)
    rect(side, 1, 11, 14, 11, shade(white, 0.6))
    rect(side, 1, 12, 14, 12, (84, 142, 178))
    rect(side, 1, 13, 14, 13, shade(white, 1.1))
    louvres(side, 3, 4, 12, 8, white, 2)
    a.save(side, "block/lab_side")


def accumulator_textures(a):
    c = (92, 100, 112)
    top = frame(c, 162, 2)
    for x, k in ((3, a.METAL["copper"]), (9, a.METAL["tin"])):
        rect(top, x, 5, x + 3, 8, k)
        bevel(top, x, 5, x + 3, 8, k, 1.35, 0.55)
        put(top, x + 1, 6, shade(k, 1.3))
    rect(top, 3, 10, 5, 10, (206, 70, 58))
    rect(top, 10, 10, 12, 10, (70, 128, 206))
    a.save(top, "block/accumulator_top")
    for charge in range(5):
        img = frame(c, 163, 2)
        recess(img, 4, 2, 11, 13, (18, 22, 26), c)
        for i in range(4):
            y = 11 - i * 3
            on = i < charge
            rect(img, 5, y, 10, y + 1, (88, 240, 208) if on else (36, 46, 52))
            if on:
                rect(img, 5, y, 10, y, (190, 255, 240))
                put(img, 10, y + 1, (48, 170, 150))
        a.save(img, f"block/accumulator_{charge}")


def roboport_textures(a):
    steel, dark = (112, 120, 132), (50, 55, 64)
    side = frame(steel, 560, 1, rivets=False)
    rect(side, 0, 6, 15, 6, shade(steel, 1.3))
    rect(side, 0, 7, 15, 7, shade(steel, 0.55))
    recess(side, 2, 9, 13, 12, shade(dark, 0.7), steel)
    for x in (4, 6, 8, 10, 12):
        rect(side, x, 10, x, 11, shade(dark, 1.6))
    for x in range(16):
        put(side, x, 14, (214, 146, 44) if (x // 2) % 2 == 0 else shade(dark, 0.6))
        put(side, x, 15, shade(dark, 0.5))
    a.save(side, "block/roboport_side")


def inserter_textures(a):
    colors = {"burner_inserter": (112, 104, 98), "inserter": (222, 176, 56), "long_inserter": (206, 72, 54), "fast_inserter": (70, 122, 200),
              "bulk_inserter": (76, 158, 92)}
    for name, c in colors.items():
        img = frame(c, 5, 2)
        # Turntable ring in the middle, where the arm sits.
        d = ImageDraw.Draw(img)
        d.ellipse((4, 4, 11, 11), shade(c, 0.55), shade(c, 0.4))
        d.ellipse((6, 6, 9, 9), shade(c, 1.15), shade(c, 0.7))
        put(img, 6, 6, shade(c, 1.4))
        a.save(img, f"block/{name}")
    arm = brushed((150, 150, 158), 3, 0.03, vertical=True)
    for x, f in ((0, 0.7), (3, 1.2), (4, 1.3), (12, 0.8), (15, 0.6)):
        for y in range(16):
            put(arm, x, y, shade(arm.getpixel((x, y)), f))
    a.save(arm, "block/arm")


def turret_textures(a):
    c = (112, 118, 104)
    img = frame(c, 50, 2)
    # Armour plate with a hazard stripe along the bottom.
    rect(img, 3, 3, 12, 3, shade(c, 1.2))
    rect(img, 3, 10, 12, 10, shade(c, 0.55))
    for x in range(3, 13):
        put(img, x, 12, (214, 170, 48) if (x // 2) % 2 == 0 else (36, 36, 38))
    a.save(img, "block/gun_turret")
    top = frame(shade(c, 0.85), 51, 1, rivets=False)
    d = ImageDraw.Draw(top)
    d.ellipse((3, 3, 12, 12), (62, 66, 62), (40, 42, 40))
    d.ellipse((5, 5, 10, 10), (84, 88, 82), (48, 50, 48))
    d.arc((3, 3, 12, 12), 150, 300, fill=shade(c, 1.35))
    bolts(top, c, ((1, 1), (14, 1), (1, 14), (14, 14)))
    a.save(top, "block/gun_turret_top")


def floor_textures(a):
    for name, color, refined in (("concrete", (142, 141, 137), False), ("refined_concrete", (108, 110, 116), True)):
        img = brushed(color, 136, 0.03 if refined else 0.05)
        rng = random.Random(140)
        for _ in range(10 if not refined else 4):
            x, y = rng.randrange(1, 15), rng.randrange(1, 15)
            put(img, x, y, shade(color, rng.choice((0.86, 1.12))))
        # Slab joints: a dark groove and a lit lip, so a floor reads as poured slabs.
        for v in (0, 8):
            for i in range(16):
                put(img, v, i, shade(color, 0.7))
                put(img, i, v, shade(color, 0.7))
                put(img, (v + 1) % 16, i, shade(color, 1.1 if refined else 1.06))
                put(img, i, (v + 1) % 16, shade(color, 1.1 if refined else 1.06))
        a.save(img, f"block/{name}")
        hz = img.copy()
        for y in range(16):
            for x in range(16):
                p = img.getpixel((x, y))
                f = sum(p[:3]) / sum(color)
                hz.putpixel((x, y), shade((216, 176, 52) if (x + y) // 4 % 2 else (44, 44, 48), f) + (255,))
        a.save(hz, f"block/{name.replace('concrete', 'hazard_concrete')}")


def belt_textures(a):
    c = (84, 86, 92)
    img = brushed(c, 1, 0.03)
    # Side rail of a belt: a steel beam with rollers seen from the side.
    rect(img, 0, 0, 15, 0, shade(c, 1.35))
    rect(img, 0, 1, 15, 1, shade(c, 1.12))
    rect(img, 0, 14, 15, 15, shade(c, 0.55))
    d = ImageDraw.Draw(img)
    for x in (2, 7, 12):
        d.ellipse((x - 1, 5, x + 2, 9), shade(c, 0.62), shade(c, 0.4))
        put(img, x, 6, shade(c, 1.35))
        put(img, x + 1, 7, shade(c, 1.05))
    rect(img, 0, 11, 15, 11, shade(c, 0.7))
    rect(img, 0, 12, 15, 12, shade(c, 1.08))
    a.save(img, "block/belt_side")


# ---------------------------------------------------------------- casings and controls

def casing_plate(color, seed, inset, seam=None):
    img = brushed(color, seed, 0.025)
    if inset:
        # A sunken square panel in the middle of shielded casing.
        sunk(img, 3, 3, 12, 12, color, 0.55, 1.3)
        rect(img, 4, 4, 11, 11, shade(color, 0.86))
        for x, y in ((4, 4), (11, 4), (4, 11), (11, 11)):
            put(img, x, y, shade(color, 1.25))
    else:
        rect(img, 0, 8, 15, 8, shade(color, 0.78))
        rect(img, 0, 7, 15, 7, shade(color, 1.08))
        for x, y in ((2, 2), (13, 2), (2, 13), (13, 13), (2, 5), (13, 5), (2, 10), (13, 10)):
            put(img, x, y, shade(color, 0.7))
            put(img, x, y - 1, shade(color, 1.2))
    return img


def casings(a):
    steel, trim = (104, 112, 124), (150, 158, 170)
    a.hull("steel_casing", casing_plate(steel, 110, False), (trim, shade(trim, 0.92), shade(steel, 0.55)), (74, 80, 90))
    dark, light = (50, 52, 62), (128, 134, 150)
    a.hull("reactor_casing", casing_plate(dark, 120, True), (light, shade(light, 0.72)), (74, 78, 90))


CONTROLS = {
    "blast_furnace": "firebrick_casing", "distillation_tower": "steel_casing", "steam_turbine": "steel_casing", "big_tank": "steel_casing",
    "nuclear_reactor": "reactor_casing", "cooling_tower": "concrete_casing", "chemical_reactor": "steel_casing", "assembly_line": "steel_casing",
    "battery_bank": "steel_casing", "furnace_bank": "furnace_bank_wall", "kiln_bank": "kiln_bank_wall",
    "large_electric_furnace": "firebrick_casing", "large_electric_drill": "steel_casing", "large_lab": "steel_casing", "large_pumpjack": "steel_casing",
    "large_chemical_plant": "steel_casing", "large_centrifuge": "steel_casing", "large_boiler": "firebrick_casing", "large_steam_engine": "steel_casing",
    "large_heat_exchanger": "steel_casing",
}


def controls(a):
    """Keeps the symbol of each control, and gives its screen a steel bezel, a glass reflection and a status LED that lights up."""
    root = a.ASSETS / "textures/block"
    for name, wall in CONTROLS.items():
        side = Image.open(root / f"{wall}.png").convert("RGBA")
        for suffix in ("_side", "_top", "_back"):
            a.save(side, f"block/{name}{suffix}")
        for on in ("", "_on"):
            path = root / f"{name}_front{on}.png"
            if not path.exists():
                continue
            old = Image.open(path).convert("RGBA")
            img = side.copy()
            # The old screen is the square from 3 to 12. Copy its inside, and rebuild the bezel.
            for y in range(4, 12):
                for x in range(4, 12):
                    img.putpixel((x, y), old.getpixel((x, y)))
            bezel = (176, 142, 70) if wall != "concrete_casing" else (120, 126, 136)
            for i in range(3, 13):
                put(img, i, 3, shade(bezel, 1.15))
                put(img, 3, i, shade(bezel, 1.05))
                put(img, i, 12, shade(bezel, 0.55))
                put(img, 12, i, shade(bezel, 0.62))
            for x, y in ((3, 3), (12, 3), (3, 12), (12, 12)):
                put(img, x, y, shade(bezel, 0.8))
            # Glass reflection in the top left corner of the screen.
            for x, y in ((4, 4), (5, 4), (4, 5)):
                p = img.getpixel((x, y))
                put(img, x, y, mix(p, (255, 255, 255), 0.28))
            if name != "big_tank":
                led(img, 13, 1, (110, 230, 90), on == "_on")
                put(img, 13, 1, (150, 255, 120) if on else (60, 40, 36))
            a.save(img, f"block/{name}_front{on}")


# ---------------------------------------------------------------- fluid machines

def flange(img, fluid, a, cx=7.5, cy=7.5):
    """A pipe flange seen from the front: a steel ring with bolts, and the fluid in a sight glass."""
    c = a.FLUIDS[fluid][1] if fluid else (30, 32, 36)
    d = ImageDraw.Draw(img)
    d.ellipse((cx - 6, cy - 6, cx + 6, cy + 6), (92, 98, 108), (46, 50, 58))
    d.arc((cx - 6, cy - 6, cx + 6, cy + 6), 135, 315, fill=(168, 176, 188))
    d.ellipse((cx - 4.5, cy - 4.5, cx + 4.5, cy + 4.5), shade(c, 0.55), (36, 38, 44))
    d.ellipse((cx - 3.2, cy - 3.2, cx + 3.2, cy + 3.2), c)
    # Ring of the fluid colour, so the port reads from far away.
    ring = shade(c, 1.15) if fluid else (70, 74, 82)
    if fluid and sum(c) < 150:
        ring = (122, 104, 96)
    d.ellipse((cx - 4.6, cy - 4.6, cx + 4.6, cy + 4.6), None, ring)
    put(img, cx - 2, cy - 2, shade(c, 1.5))
    put(img, cx - 1, cy - 2, shade(c, 1.25))
    for ang in (45, 135, 225, 315):
        x = round(cx + 5.1 * math.cos(math.radians(ang)) - 0.5)
        y = round(cy + 5.1 * math.sin(math.radians(ang)) - 0.5)
        put(img, x, y, (196, 202, 212) if ang == 225 else (60, 64, 72))
    return img


def fluid_machines(a):
    c = (146, 148, 142)
    ports = {"north": "light_oil", "east": "petroleum_gas", "south": "crude_oil", "west": "heavy_oil", "down": "water"}
    for side, fluid in ports.items():
        img = frame(c, 71 + len(side), 1, rivets=False)
        bolts(img, c, ((1, 1), (14, 1), (1, 14), (14, 14)))
        flange(img, fluid, a)
        a.save(img, f"block/oil_refinery_{side}")
    for lit in (False, True):
        img = frame(c, 70, 1, rivets=False)
        bolts(img, c)
        # Four column bases and a burner in the middle.
        for x, y in ((2, 2), (11, 2), (2, 11), (11, 11)):
            rect(img, x, y, x + 2, y + 2, (84, 86, 90))
            bevel(img, x, y, x + 2, y + 2, (110, 112, 118), 1.3, 0.6)
        d = ImageDraw.Draw(img)
        d.ellipse((5, 5, 10, 10), (40, 40, 44), (70, 70, 76))
        if lit:
            d.ellipse((6, 6, 9, 9), (255, 170, 60))
            put(img, 7, 7, (255, 236, 150))
        else:
            d.ellipse((6, 6, 9, 9), (60, 50, 46))
        a.save(img, "block/oil_refinery_up" + ("_on" if lit else ""))

    g = (98, 132, 122)
    for lit in (False, True):
        img = frame(g, 76, 2)
        # Two sight glass vats with steel caps and pipes.
        for x, k in ((3, (160, 90, 200)), (9, (236, 214, 84))):
            k = k if lit else shade(k, 0.5)
            rect(img, x, 3, x + 3, 12, (44, 50, 54))
            bevel(img, x, 3, x + 3, 12, (150, 156, 160), 1.2, 0.55)
            rect(img, x + 1, 4, x + 2, 11, shade(k, 0.45))
            level = 6 if lit else 8
            rect(img, x + 1, level, x + 2, 11, k)
            put(img, x + 1, level, shade(k, 1.35))
            put(img, x + 1, 5, (200, 214, 220))
            rect(img, x, 2, x + 3, 2, (170, 176, 182))
        led(img, 7, 13, (110, 230, 90), lit)
        a.save(img, "block/chemical_plant_north" + ("_on" if lit else ""))
    for side, seed in (("east", 77), ("west", 771)):
        img = frame(g, seed, 2)
        recess(img, 3, 4, 12, 9, shade(g, 0.55), g)
        louvres(img, 4, 5, 11, 8, shade(g, 0.9), 2)
        rect(img, 2, 11, 13, 11, shade(g, 1.25))
        rect(img, 2, 12, 13, 12, shade(g, 0.6))
        a.save(img, f"block/chemical_plant_{side}")
    for side, fluid in (("south", "petroleum_gas"), ("down", "water"), ("up", None)):
        img = frame(g, 78 + len(side), 2)
        flange(img, fluid, a)
        a.save(img, f"block/chemical_plant_{side}")

    t = (150, 156, 162)
    img = brushed(t, 84, 0.025, vertical=True)
    # Brushed steel that is lit along the middle of each side, like a round tank.
    for x in range(16):
        f = 0.78 + 0.34 * math.sin(math.pi * ((x + 0.5) / 16))
        for y in range(16):
            put(img, x, y, shade(img.getpixel((x, y)), f))
    for y in (0, 15):
        rect(img, 0, y, 15, y, shade(t, 0.6 if y else 1.25))
    bolts(img, t, ((1, 1), (14, 1), (1, 14), (14, 14)))
    a.save(img, "block/storage_tank")


def centrifuge_textures(a):
    e = (134, 144, 140)
    for lit in (False, True):
        img = frame(e, 133, 2)
        d = ImageDraw.Draw(img)
        d.ellipse((2, 2, 13, 13), (34, 42, 40), (80, 88, 86))
        d.arc((2, 2, 13, 13), 135, 315, fill=(170, 178, 176))
        d.ellipse((4, 4, 11, 11), (24, 30, 28), (60, 68, 66))
        for i in range(3):
            t = 2 * math.pi * i / 3 + (0.7 if lit else 0.1)
            x, y = round(7.5 + 3.2 * math.cos(t)), round(7.5 + 3.2 * math.sin(t))
            rect(img, x - 1, y - 1, x + 1, y + 1, (134, 240, 88) if lit else (70, 108, 58))
            if lit:
                put(img, x, y, (214, 255, 170))
        rect(img, 7, 7, 8, 8, (206, 212, 214))
        led(img, 13, 1, (110, 230, 90), lit)
        a.save(img, "block/centrifuge_front" + ("_on" if lit else ""))
    side = frame(e, 135, 2)
    for y in (5, 8, 11):
        rect(side, 2, y, 13, y, shade(e, 0.62))
        rect(side, 2, y + 1, 13, y + 1, shade(e, 1.18))
    a.save(side, "block/centrifuge_side")
    a.save(side, "block/centrifuge_back")
    top = frame(e, 134, 2)
    d = ImageDraw.Draw(top)
    d.ellipse((3, 3, 12, 12), (92, 100, 98), (60, 66, 64))
    d.arc((3, 3, 12, 12), 135, 315, fill=(176, 184, 182))
    d.ellipse((6, 6, 9, 9), (134, 206, 88), (66, 72, 70))
    put(top, 7, 7, (200, 250, 150))
    a.save(top, "block/centrifuge_top")


# ---------------------------------------------------------------- deposits

def rock(base, seed, dark):
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            f = 1 + rng.uniform(-0.05, 0.05) + (0.05 if (x * 7 + y * 3) % 11 == 0 else 0)
            img.putpixel((x, y), shade(base, f) + (255,))
    # Cracks and facets.
    for _ in range(5):
        x, y = rng.randrange(16), rng.randrange(16)
        for i in range(rng.randrange(2, 5)):
            put(img, (x + i) % 16, (y + (i // 2)) % 16, shade(base, dark))
    return img


def chunk(img, pts, color, light=1.35, dark=0.55):
    """A mineral lump: filled polygon with a lit top-left edge and a dark bottom-right edge."""
    mask = Image.new("L", (16, 16))
    ImageDraw.Draw(mask).polygon(pts, fill=255)
    m = mask.load()
    for y in range(16):
        for x in range(16):
            if not m[x, y]:
                continue
            top = y == 0 or not m[x, y - 1]
            left = x == 0 or not m[x - 1, y]
            bottom = y == 15 or not m[x, y + 1]
            right = x == 15 or not m[x + 1, y]
            f = 1.0
            if top or left:
                f = light
            elif bottom or right:
                f = dark
            put(img, x, y, shade(color, f))
    # Shadow under the lump.
    for y in range(16):
        for x in range(16):
            if not m[x, y] and ((y > 0 and m[x, y - 1]) or (x > 0 and m[x - 1, y])) and not (x < 15 and y < 15 and m[min(15, x + 1), min(15, y + 1)] and False):
                if (y > 0 and m[x, y - 1]) or (x > 0 and m[x - 1, y]):
                    p = img.getpixel((x, y))
                    put(img, x, y, shade(p, 0.62))


def crystal(img, x, y, h, color, w=1):
    """An upright crystal with a pointed tip, lit on its left face."""
    for i in range(h):
        yy = y - i
        half = w if i < h - 1 else 0
        for dx in range(-half, half + 1):
            f = 1.3 if dx < 0 else 0.75 if dx > 0 else 1.05
            if i == h - 1:
                f = 1.5
            put(img, x + dx, yy, shade(color, f))
    for dx in range(-w, w + 2):
        p_x = x + dx
        if 0 <= p_x < 16 and y + 1 < 16:
            put(img, p_x, y + 1, shade(img.getpixel((p_x, y + 1)), 0.6))


def deposits(a):
    rocks = {"iron": (104, 100, 98), "copper": (100, 100, 102), "coal": (112, 110, 108), "stone": (124, 116, 102), "tin": (100, 102, 106), "uranium": (92, 96, 94)}
    for i, kind in enumerate(a.DEPOSITS):
        img = rock(rocks[kind], 300 + i, 0.8)
        if kind == "iron":
            c = (196, 150, 124)
            chunk(img, [(1, 3), (4, 1), (7, 3), (6, 6), (3, 7), (1, 5)], c)
            chunk(img, [(9, 6), (12, 4), (15, 6), (14, 9), (10, 10)], shade(c, 0.95))
            chunk(img, [(3, 10), (6, 9), (8, 12), (6, 14), (2, 13)], shade(c, 1.05))
            chunk(img, [(11, 12), (14, 11), (15, 14), (12, 15)], shade(c, 0.9))
            put(img, 3, 3, (240, 214, 196))
            put(img, 11, 6, (236, 206, 188))
        elif kind == "copper":
            c = (214, 112, 60)
            chunk(img, [(2, 2), (6, 1), (7, 4), (5, 6), (2, 5)], c)
            chunk(img, [(10, 2), (14, 3), (13, 6), (9, 6), (8, 4)], shade(c, 1.05))
            chunk(img, [(4, 9), (8, 8), (9, 11), (7, 14), (3, 13)], shade(c, 0.95))
            chunk(img, [(11, 9), (15, 10), (14, 14), (10, 13)], c)
            # Green oxidation on a few edges.
            for x, y in ((6, 4), (9, 5), (8, 12), (11, 12)):
                put(img, x, y, (78, 160, 132))
            put(img, 3, 2, (255, 190, 140))
        elif kind == "coal":
            c = (30, 30, 36)
            chunk(img, [(1, 2), (5, 1), (7, 3), (6, 6), (2, 6)], c, 2.2, 0.5)
            chunk(img, [(9, 3), (13, 2), (15, 5), (12, 7), (9, 6)], c, 2.2, 0.5)
            chunk(img, [(3, 9), (7, 8), (8, 11), (6, 14), (2, 13)], c, 2.2, 0.5)
            chunk(img, [(10, 10), (14, 9), (15, 12), (13, 15), (10, 14)], c, 2.2, 0.5)
            for x, y in ((3, 2), (11, 3), (4, 9), (12, 10)):
                put(img, x, y, (120, 124, 140))
        elif kind == "stone":
            c = (206, 188, 150)
            chunk(img, [(1, 2), (7, 1), (8, 4), (6, 6), (1, 5)], c)
            chunk(img, [(10, 1), (15, 2), (15, 5), (11, 6), (9, 4)], shade(c, 0.94))
            chunk(img, [(2, 8), (6, 7), (8, 9), (7, 12), (2, 12)], shade(c, 1.02))
            chunk(img, [(9, 9), (14, 8), (15, 11), (13, 14), (9, 13)], c)
            for x, y in ((3, 3), (12, 3), (4, 9), (11, 10)):
                put(img, x, y, (236, 226, 200))
            for x, y in ((5, 4), (13, 4), (5, 10), (12, 12)):
                put(img, x, y, shade(c, 0.8))
        elif kind == "tin":
            c = (206, 216, 212)
            chunk(img, [(2, 1), (6, 2), (6, 5), (3, 6), (1, 4)], c, 1.25, 0.62)
            chunk(img, [(9, 2), (13, 1), (15, 4), (12, 6), (9, 5)], shade(c, 0.96), 1.25, 0.62)
            chunk(img, [(1, 9), (5, 8), (7, 11), (4, 13), (1, 12)], shade(c, 1.02), 1.25, 0.62)
            chunk(img, [(9, 9), (13, 8), (15, 11), (12, 14), (8, 12)], c, 1.25, 0.62)
            for x, y in ((3, 2), (11, 2), (3, 9), (10, 9)):
                put(img, x, y, (255, 255, 255))
        elif kind == "uranium":
            c = (112, 214, 64)
            for x, y, h, w in ((3, 6, 5, 1), (7, 4, 4, 0), (12, 7, 6, 1), (5, 13, 4, 1), (10, 14, 4, 0), (14, 14, 3, 0), (1, 14, 3, 0)):
                crystal(img, x, y, h, c, w)
            for x, y in ((3, 3), (12, 3), (5, 10)):
                put(img, x, y, (206, 255, 150))
        a.save(img, f"block/{kind}_deposit")


# ---------------------------------------------------------------- items

def outline(img, color=(24, 22, 26)):
    """A dark outline around everything that is drawn, as vanilla item icons have."""
    src = img.copy()
    for y in range(16):
        for x in range(16):
            if src.getpixel((x, y))[3]:
                continue
            near = any(0 <= x + dx < 16 and 0 <= y + dy < 16 and src.getpixel((x + dx, y + dy))[3] for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if near:
                img.putpixel((x, y), color + (255,))


GLASS = (206, 222, 232)
GLASS_DARK = (120, 138, 150)


def flask(kind, c):
    img = Image.new("RGBA", (16, 16))
    dark = shade(c, 0.55)
    lite = shade(c, 1.35)
    if kind == "red":
        # Erlenmeyer flask with a cork.
        rows = {6: (6, 9), 7: (6, 9), 8: (5, 10), 9: (4, 11), 10: (3, 12), 11: (3, 12), 12: (2, 13), 13: (2, 13)}
        rect(img, 6, 1, 9, 2, (156, 112, 72))
        put(img, 6, 1, (196, 150, 100))
    elif kind == "green":
        # Round-bottom flask.
        rows = {6: (6, 9), 7: (6, 9), 8: (5, 10), 9: (4, 11), 10: (3, 12), 11: (3, 12), 12: (4, 11), 13: (5, 10)}
        rect(img, 6, 1, 9, 2, (90, 96, 104))
    elif kind == "blue":
        # Test tube in a steel clamp.
        rows = {y: (6, 9) for y in range(3, 12)}
        rows[12] = (6, 9)
        rows[13] = (7, 8)
    elif kind == "purple":
        # Sealed vial with a rubber cap and a label.
        rows = {y: (5, 10) for y in range(4, 14)}
        rect(img, 5, 1, 10, 3, (70, 72, 80))
        put(img, 5, 1, (120, 124, 134))
    else:
        # Canister with a handle and a gauge.
        rows = {y: (3, 12) for y in range(4, 14)}
        rect(img, 5, 1, 10, 2, (90, 96, 104))
        rect(img, 5, 2, 5, 3, (90, 96, 104))
        rect(img, 10, 2, 10, 3, (90, 96, 104))
        rect(img, 12, 2, 13, 3, (120, 126, 134))
    for y, (x0, x1) in rows.items():
        for x in range(x0, x1 + 1):
            edge = x in (x0, x1) or y == max(rows) or (y == min(rows) and kind in ("purple", "yellow"))
            put(img, x, y, GLASS_DARK if edge else GLASS)
    # Liquid.
    liquid = {"red": range(9, 14), "green": range(9, 14), "blue": range(7, 14), "purple": range(7, 14), "yellow": range(7, 14)}[kind]
    for y in liquid:
        x0, x1 = rows[y]
        for x in range(x0 + 1, x1):
            put(img, x, y, c if x > x0 + 1 else lite)
        if y == min(liquid):
            for x in range(x0 + 1, x1):
                put(img, x, y, lite)
        if y == max(liquid) or x1 - x0 < 2:
            pass
    if kind == "blue":
        rect(img, 7, 12, 8, 12, dark)
        put(img, 7, 13, dark)
    if kind == "purple":
        rect(img, 6, 9, 9, 11, (232, 230, 222))
        rect(img, 6, 10, 8, 10, shade(c, 0.7))
    if kind == "yellow":
        rect(img, 3, 4, 12, 4, shade(c, 0.7))
        rect(img, 4, 6, 11, 6, lite)
        rect(img, 6, 9, 9, 11, (40, 42, 48))
        put(img, 7, 10, (255, 240, 160))
        rect(img, 3, 13, 12, 13, shade(c, 0.5))
    # Highlight on the glass.
    if kind in ("red", "green"):
        put(img, 5 if kind == "red" else 5, 9, (255, 255, 255))
    outline(img)
    return img


def items(a):
    for kind, c in (("red", (206, 62, 56)), ("green", (72, 176, 82)), ("blue", (66, 128, 214)), ("purple", (164, 78, 204)), ("yellow", (226, 186, 52))):
        a.save(flask(kind, c), f"item/{kind}_science")

    # Advanced circuit: a red board with gold traces, a dark chip and silver pins.
    img = Image.new("RGBA", (16, 16))
    board, edge = (168, 40, 40), (92, 20, 22)
    rect(img, 1, 2, 14, 13, board)
    bevel(img, 1, 2, 14, 13, board, 1.25, 0.6)
    for x, y in ((2, 3), (13, 3), (2, 12), (13, 12)):
        put(img, x, y, (214, 190, 110))
    gold, gold_l = (222, 184, 72), (250, 224, 130)
    traces = [((3, 4), (5, 4)), ((3, 6), (4, 6)), ((3, 10), (5, 10)), ((10, 4), (12, 4)), ((11, 6), (12, 6)), ((10, 10), (12, 10)),
              ((3, 8), (4, 8)), ((11, 8), (12, 8)), ((6, 3), (6, 4)), ((9, 11), (9, 12)), ((4, 11), (7, 11))]
    for (x0, y0), (x1, y1) in traces:
        rect(img, x0, y0, x1, y1, gold)
    put(img, 3, 4, gold_l)
    put(img, 12, 10, gold_l)
    # Chip.
    rect(img, 5, 5, 10, 10, (34, 34, 40))
    bevel(img, 5, 5, 10, 10, (60, 60, 68), 1.4, 0.6)
    rect(img, 6, 6, 9, 9, (44, 44, 52))
    put(img, 6, 6, (120, 124, 134))
    # Pins on the top and bottom edges.
    for x in (4, 6, 8, 10):
        put(img, x, 1, (196, 202, 210))
        put(img, x + 1, 14, (150, 156, 166))
    outline(img, (40, 12, 14))
    a.save(img, "item/advanced_circuit")


# ---------------------------------------------------------------- models

def glow(element):
    return element | GLOW


def octagon(a, y0, y1, inset, faces, grow=0.0):
    """A block with cut corners, from three boxes."""
    i, g = inset, grow
    return [a.box((i, y0, -g), (16 - i, y1, 16 + g), faces),
            a.box((-g, y0, i), (16 + g, y1, 16 - i), faces),
            a.box((i - 1, y0, i - 1), (17 - i, y1, 17 - i), faces)]


def rebuild(a, name, textures, elements, particle):
    a.write(a.ASSETS / "models" / f"{name}.json", {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout",
        "textures": textures | {"particle": particle}, "elements": elements})


def tex(n):
    return f"ferroworks:block/{n}"


def models(a):
    # Chemical plant: cut corners, a steel base and cap, a lit sight glass on the front while it works, pipe stubs on its ports.
    for on in ("", "_on"):
        t = {"north": tex("chemical_plant_north" + on), "east": tex("chemical_plant_east"), "south": tex("chemical_plant_south"),
             "west": tex("chemical_plant_west"), "down": tex("chemical_plant_down"), "up": tex("chemical_plant_up"),
             "frame": tex("machine_frame"), "glass": tex("glow_green" if on else "glow_green_off")}
        body = {"north": "north", "south": "south", "east": "east", "west": "west", "up": "up", "down": "down", "*": "side"}
        els = octagon(a, 1, 15, 3, body)
        els += [a.box((1, 0, 1), (15, 1, 15), "frame"), a.box((1, 15, 1), (15, 16, 15), "frame")]
        # Corner posts.
        els += [a.box((x, 1, z), (x + 2, 15, z + 2), "frame") for x, z in ((0.5, 0.5), (13.5, 0.5), (0.5, 13.5), (13.5, 13.5))]
        # Pipe stubs on the ports: south, bottom and top.
        els += [a.box((5, 5, 15.2), (11, 11, 16), {"south": "south", "*": "frame"}, ("south", "north", "east", "west", "up", "down")),
                a.box((5, 15.2, 5), (11, 16, 11), {"up": "up", "*": "frame"}, ("up",))]
        # Status lamp on the front, above the vats.
        lamp = a.box((7, 13.2, -0.4), (9, 14.6, 0.2), "glass")
        els.append(glow(lamp) if on else lamp)
        rebuild(a, f"block/chemical_plant{on}", t, els, t["north"])

    # Centrifuge: a drum with cut corners, banded, a heavy base, a lid with a hub, and a glowing ring while it spins.
    for on in ("", "_on"):
        t = {"front": tex("centrifuge_front" + on), "side": tex("centrifuge_side"), "top": tex("centrifuge_top"), "back": tex("centrifuge_back"),
             "frame": tex("machine_frame"), "glow": tex("glow_green" if on else "glow_green_off")}
        body = {"north": "front", "south": "back", "up": "top", "*": "side"}
        els = octagon(a, 2, 14, 3, body)
        els += [a.box((0, 0, 0), (16, 2, 16), "frame"), a.box((1, 14, 1), (15, 15.5, 15), "frame")]
        els += [a.box((5, 15.5, 5), (11, 16.5, 11), {"up": "top", "*": "frame"})]
        els += [a.box((x, 1, z), (x + 3, 3, z + 3), "frame") for x, z in ((0, 0), (13, 0), (0, 13), (13, 13))]
        if on:
            # The hub on the lid glows while the drum spins.
            els.append(glow(a.box((6, 16.5, 6), (10, 16.9, 10), "glow", ("up", "north", "south", "east", "west"))))
        rebuild(a, f"block/centrifuge{on}", t, els, t["front"])

    # Oil refinery: the block of tanks gets cut corners and steel corner posts, and keeps its columns and pipes on top.
    for on in ("", "_on"):
        path = a.ASSETS / "models" / "block" / f"oil_refinery{on}.json"
        m = json.loads(path.read_text())
        t = dict(m["textures"])
        t["frame"] = tex("machine_frame")
        body = {"north": "north", "south": "south", "east": "east", "west": "west", "up": "up", "down": "down", "*": "north"}
        els = octagon(a, 1, 15, 3, body)
        els += [a.box((0, 0, 0), (16, 1, 16), "frame"), a.box((1, 15, 1), (15, 16, 16), "frame")]
        els += [a.box((x, 1, z), (x + 2, 15, z + 2), "frame") for x, z in ((0.5, 0.5), (13.5, 0.5), (0.5, 13.5), (13.5, 13.5))]
        els += m["elements"][1:]
        rebuild(a, f"block/oil_refinery{on}", {k: v for k, v in t.items() if k != "particle"}, els, t["particle"])

    # Storage tank: an upright tank with cut corners, two steel bands and a sight glass.
    t = {"all": tex("storage_tank"), "frame": tex("machine_frame"), "glass": tex("sight_glass")}
    els = octagon(a, 0, 16, 3, "all")
    els += octagon(a, 2.5, 4, 3, "frame", 0.5)
    els += octagon(a, 12, 13.5, 3, "frame", 0.5)
    els += [a.box((6, 4.5, -0.3), (10, 11.5, 0.2), {"north": "glass", "*": "frame"}, ("north", "east", "west", "up", "down"))]
    els += [a.box((5, 16, 5), (11, 16.8, 11), "frame")]
    rebuild(a, "block/storage_tank", t, els, t["all"])

    # Electric furnace: the heating coils and the chamber glow while it works.
    glow_faces = {"electric_furnace_on": ("#coil", "#fire"), "steel_furnace_on": ("#fire",), "stone_furnace_on": ("#fire",), "alloy_kiln_on": ("#fire", "#pot")}
    for name, keys in glow_faces.items():
        path = a.ASSETS / "models" / "block" / f"{name}.json"
        m = json.loads(path.read_text())
        for e in m["elements"]:
            if any(f["texture"] in keys for f in e["faces"].values()):
                e.update(GLOW)
        path.write_text(json.dumps(m, indent=2) + "\n")

    # Lab: the flasks glow while it works.
    path = a.ASSETS / "models/block/lab_on.json"
    m = json.loads(path.read_text())
    keys = {f"#{k}" for k in ("red", "green", "blue", "purple", "yellow")}
    for e in m["elements"]:
        if any(f["texture"] in keys for f in e["faces"].values()):
            e.update(GLOW)
    path.write_text(json.dumps(m, indent=2) + "\n")

    # Accumulator: the charge bars glow once it holds a charge.
    for charge in range(1, 5):
        path = a.ASSETS / f"models/block/accumulator_{charge}.json"
        m = json.loads(path.read_text())
        side = f"accumulator_{charge}"
        bars = a.box((5.5, 2.5, -0.25), (10.5, 12.5, 0.05), "bars")
        m["textures"]["bars"] = tex(side)
        # Only the bars of the picture, from x 6 to 9 and y 2 to 12.
        for f in bars["faces"].values():
            f["uv"] = [6, 3, 10, 13]
        m["elements"].append(glow(bars))
        path.write_text(json.dumps(m, indent=2) + "\n")


def glow_textures(a):
    frame_img = brushed((62, 67, 76), 900, 0.03)
    bevel(frame_img, 0, 0, 15, 15, (62, 67, 76), 1.4, 0.55)
    for y in range(3, 14, 4):
        rect(frame_img, 2, y, 13, y, (48, 52, 60))
    bolts(frame_img, (90, 96, 106))
    a.save(frame_img, "block/machine_frame")
    for name, c in (("glow_green", (120, 240, 96)), ("glow_green_off", (40, 64, 40))):
        img = Image.new("RGBA", (16, 16), c + (255,))
        rect(img, 0, 0, 15, 0, shade(c, 1.3))
        a.save(img, f"block/{name}")
    img = Image.new("RGBA", (16, 16), (52, 66, 80, 255))
    bevel(img, 0, 0, 15, 15, (120, 128, 138), 1.3, 0.6)
    rect(img, 3, 2, 12, 13, (40, 56, 72))
    rect(img, 4, 3, 5, 12, (110, 140, 164))
    rect(img, 6, 7, 11, 12, (62, 120, 170))
    rect(img, 6, 7, 11, 7, (120, 180, 220))
    for y in (4, 7, 10):
        put(img, 10, y, (200, 210, 220))
    a.save(img, "block/sight_glass")


def write_all(a):
    furnace_textures(a)
    assembler_textures(a)
    boiler_textures(a)
    lab_textures(a)
    accumulator_textures(a)
    roboport_textures(a)
    inserter_textures(a)
    turret_textures(a)
    floor_textures(a)
    belt_textures(a)
    casings(a)
    controls(a)
    fluid_machines(a)
    centrifuge_textures(a)
    deposits(a)
    items(a)
    glow_textures(a)
    models(a)
