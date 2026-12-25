"""The full visual pass: the item icons and block textures that earlier passes left flat, and the one plain-cube single machine.

It runs after look.py and draws over the pictures made before. The functions get assets.py as `a`, because it cannot be imported from here.
Light comes from the top left, as in the rest of the mod.
"""
import json
import math
import random

from PIL import Image, ImageDraw

import look
from look import shade, mix, put, rect, brushed, bevel, sunk, bolt, bolts, louvres, led, frame, outline

INK = (24, 22, 26)
STEEL = (150, 158, 170)
DARK_STEEL = (62, 67, 76)


def blank():
    return Image.new("RGBA", (16, 16))


def poly(img, pts, fill, edge=None):
    ImageDraw.Draw(img).polygon(pts, fill=tuple(fill) + (255,), outline=tuple(edge) + (255,) if edge else None)


def line(img, pts, c, w=1):
    ImageDraw.Draw(img).line(pts, fill=tuple(c) + (255,), width=w)


def ellipse(img, box, fill, edge=None):
    ImageDraw.Draw(img).ellipse(box, fill=tuple(fill) + (255,) if fill else None, outline=tuple(edge) + (255,) if edge else None)


def metal_plate(c, x0, y0, x1, y1, img, stamp=None):
    """A flat sheet of metal seen from above, with a lit top-left edge, a dark bottom-right edge and a brushed face."""
    rng = random.Random(x0 * 31 + y0 * 7 + int(c[0]))
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            g = rng.uniform(-0.03, 0.03) + (0.02 if (x + y) % 3 == 0 else -0.01)
            put(img, x, y, shade(c, 1 + g))
    for x in range(x0, x1 + 1):
        put(img, x, y0, shade(c, 1.35))
        put(img, x, y1, shade(c, 0.55))
    for y in range(y0, y1 + 1):
        put(img, x0, y, shade(c, 1.22))
        put(img, x1, y, shade(c, 0.62))
    put(img, x1, y0, shade(c, 1.05))
    put(img, x0, y1, shade(c, 0.8))
    # Specular streak across the top left.
    for i in range(3):
        put(img, x0 + 2 + i, y0 + 1, shade(c, 1.5))
    if stamp:
        stamp(img, c)


def plates(a):
    colors = {"iron": (186, 194, 204), "copper": (214, 116, 70), "tin": (214, 224, 214), "bronze": (202, 152, 62), "steel": (104, 116, 136)}

    def stamp_for(metal):
        def stamp(img, c):
            dark, lite = shade(c, 0.72), shade(c, 1.28)
            if metal == "iron":
                for i in range(4):
                    put(img, 5 + i, 10 - i, dark)
                    put(img, 6 + i, 10 - i, lite)
            elif metal == "copper":
                for x, y in ((7, 6), (8, 6), (6, 7), (9, 7), (6, 8), (9, 8), (7, 9), (8, 9)):
                    put(img, x, y, dark)
            elif metal == "tin":
                for y in range(6, 10):
                    put(img, 6, y, dark)
                    put(img, 9, y, dark)
            elif metal == "bronze":
                for x, y in ((7, 5), (8, 5), (5, 7), (10, 7), (5, 8), (10, 8), (7, 10), (8, 10)):
                    put(img, x, y, dark)
            else:
                for x in range(5, 11):
                    put(img, x, 6, dark)
                    put(img, x, 9, lite)
        return stamp

    for metal, c in colors.items():
        img = blank()
        # A stack of three sheets seen a little from above: the lower sheets show as edges at the bottom and right.
        for k, (dx, dy) in enumerate(((2, 2), (1, 1))):
            x0, y0, x1, y1 = 1 + dx, 3 + dy, 12 + dx, 11 + dy
            rect(img, x0, y0, x1, y1, shade(c, 0.5 if k == 0 else 0.66))
            for x in range(x0, x1 + 1):
                put(img, x, y1, shade(c, 0.38))
            for y in range(y0, y1 + 1):
                put(img, x1, y, shade(c, 0.42))
        metal_plate(c, 1, 2, 12, 10, img, stamp_for(metal))
        outline(img)
        a.save(img, f"item/{metal}_plate")


def gear(a):
    c = (176, 182, 192)
    img = blank()
    cx = cy = 7.5
    for y in range(16):
        for x in range(16):
            dx, dy = x - cx, y - cy
            r = math.hypot(dx, dy)
            ang = math.atan2(dy, dx)
            tooth = math.cos(ang * 8) > 0.15
            outer = 7.2 if tooth else 5.6
            if r <= outer and r >= 1.9:
                f = 1.0 - (dx + dy) * 0.035
                if r > outer - 1.0:
                    f *= 1.18 if dx + dy < 0 else 0.72
                if 3.0 < r < 3.8:
                    f *= 0.86
                put(img, x, y, shade(c, f))
            elif r < 1.9:
                put(img, x, y, shade(c, 0.35) if r > 1.1 else (0, 0, 0))
                if r <= 1.1:
                    img.putpixel((x, y), (0, 0, 0, 0))
    # Holes around the hub.
    for ang in (0.4, 2.0, 3.6, 5.2):
        x, y = round(cx + 4.3 * math.cos(ang)), round(cy + 4.3 * math.sin(ang))
        put(img, x, y, shade(c, 0.5))
    outline(img)
    a.save(img, "item/iron_gear")


def sticks(a):
    c = (170, 178, 190)
    img = blank()
    for off in (0, 5):
        for i in range(11):
            x, y = 2 + i, 12 - i + off - 4
            if off:
                x, y = 1 + i, 14 - i
            else:
                x, y = 3 + i, 11 - i
            put(img, x, y, shade(c, 1.35))
            put(img, x, y + 1, c)
            put(img, x + 1, y + 1, shade(c, 0.6))
    outline(img)
    a.save(img, "item/iron_stick")


def cable(a):
    c = (206, 104, 52)
    img = blank()
    # A coil of copper wire seen from the side, with a loose end.
    for y in range(3, 14):
        for x in range(2, 14):
            dx, dy = (x - 7.5) / 6.0, (y - 8.5) / 5.2
            r = math.hypot(dx, dy)
            if 0.42 <= r <= 1.0:
                f = 1.05 - (dx + dy) * 0.25
                band = (y % 2 == 0)
                put(img, x, y, shade(c, f * (1.12 if band else 0.82)))
    for x, y in ((4, 4), (5, 3), (6, 3)):
        put(img, x, y, shade(c, 1.45))
    line(img, [(12, 11), (14, 13)], shade(c, 0.8))
    put(img, 14, 14, (240, 170, 110))
    outline(img)
    a.save(img, "item/copper_cable")


def board(img, x0, y0, x1, y1, c):
    rect(img, x0, y0, x1, y1, c)
    bevel(img, x0, y0, x1, y1, c, 1.3, 0.55)
    for x, y in ((x0 + 1, y0 + 1), (x1 - 1, y0 + 1), (x0 + 1, y1 - 1), (x1 - 1, y1 - 1)):
        put(img, x, y, (222, 196, 110))


def circuits(a):
    # Electronic circuit: green board, black chip, copper traces, silver legs.
    img = blank()
    g = (52, 140, 64)
    board(img, 1, 2, 14, 13, g)
    trace = (214, 150, 70)
    for (x0, y0, x1, y1) in ((3, 4, 5, 4), (3, 7, 4, 7), (3, 10, 5, 10), (10, 4, 12, 4), (11, 7, 12, 7), (10, 10, 12, 10), (7, 3, 8, 3), (7, 12, 8, 12)):
        rect(img, x0, y0, x1, y1, trace)
    rect(img, 5, 5, 10, 10, (30, 32, 36))
    bevel(img, 5, 5, 10, 10, (52, 54, 60), 1.4, 0.6)
    put(img, 6, 6, (140, 146, 156))
    for x in (4, 7, 10):
        put(img, x, 1, (200, 206, 214))
        put(img, x, 14, (150, 156, 166))
    outline(img, (14, 40, 18))
    a.save(img, "item/circuit")

    # Processing unit: blue board with a framed processor and gold legs.
    img = blank()
    b = (44, 86, 178)
    board(img, 1, 2, 14, 13, b)
    for v in (4, 11):
        rect(img, 3, v, 12, v, shade(b, 1.3))
    rect(img, 4, 5, 11, 10, (196, 204, 214))
    bevel(img, 4, 5, 11, 10, (196, 204, 214), 1.2, 0.6)
    rect(img, 6, 6, 9, 9, (36, 40, 50))
    put(img, 7, 7, (110, 220, 255))
    put(img, 8, 8, (70, 170, 230))
    gold = (236, 200, 90)
    for v in (4, 6, 8, 10):
        put(img, v, 1, gold)
        put(img, v + 1, 14, shade(gold, 0.75))
    outline(img, (12, 24, 60))
    a.save(img, "item/processing_unit")


def engines(a):
    # Engine unit: a steel block with three pistons and a bronze flywheel.
    img = blank()
    s = (118, 128, 144)
    pist = (176, 184, 196)
    for x in (3, 7, 11):
        rect(img, x, 1, x + 1, 6, pist)
        put(img, x, 1, shade(pist, 1.3))
        put(img, x + 1, 2, shade(pist, 0.65))
        rect(img, x - 0, 0, x + 1, 0, shade(pist, 0.8))
    rect(img, 1, 6, 14, 14, s)
    bevel(img, 1, 6, 14, 14, s, 1.3, 0.55)
    rect(img, 2, 7, 13, 7, shade(s, 1.12))
    bolts(img, s, ((2, 12), (13, 12)))
    ellipse(img, (5, 8, 10, 13), (196, 146, 58), (110, 76, 30))
    ellipse(img, (7, 10, 8, 11), (80, 56, 24))
    put(img, 6, 9, (240, 200, 110))
    outline(img)
    a.save(img, "item/engine_unit")

    # Electric engine unit: a blue-grey motor with copper windings, a shaft and a yellow terminal box.
    img = blank()
    m = (86, 100, 124)
    rect(img, 1, 4, 11, 13, m)
    bevel(img, 1, 4, 11, 13, m, 1.3, 0.55)
    for x in (3, 5, 7, 9):
        rect(img, x, 6, x, 11, (206, 118, 60))
        put(img, x, 6, (246, 166, 100))
    rect(img, 12, 7, 15, 9, (190, 198, 210))
    rect(img, 12, 9, 15, 9, (110, 118, 130))
    put(img, 15, 7, (230, 236, 244))
    rect(img, 3, 1, 7, 3, (226, 184, 56))
    put(img, 3, 1, (255, 226, 120))
    rect(img, 2, 14, 10, 14, shade(m, 0.5))
    outline(img)
    a.save(img, "item/electric_engine_unit")


def battery(a):
    img = blank()
    body = (64, 72, 86)
    rect(img, 6, 1, 9, 2, (200, 206, 216))
    put(img, 6, 1, (240, 244, 250))
    rect(img, 4, 3, 11, 14, body)
    bevel(img, 4, 3, 11, 14, body, 1.35, 0.5)
    rect(img, 5, 4, 10, 6, (206, 118, 60))
    rect(img, 5, 4, 10, 4, (244, 160, 96))
    # Charge bolt.
    for x, y in ((8, 8), (7, 9), (6, 10), (7, 10), (8, 10), (9, 10), (8, 11), (7, 12)):
        put(img, x, y, (96, 240, 212))
    put(img, 5, 5, (255, 255, 255))
    outline(img)
    a.save(img, "item/battery")


def cylinder(img, x0, x1, y0, y1, c, top=None):
    """An upright cylinder with a lit left side and a shaded right side."""
    w = x1 - x0
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            t = (x - x0) / max(1, w)
            f = 1.28 - t * 0.62 if t < 0.35 else 1.05 - (t - 0.35) * 0.6
            put(img, x, y, shade(c, f))
    if top is not None:
        rect(img, x0 + 1, y0, x1 - 1, y0, top)
        put(img, x0, y0, shade(c, 0.8))
        put(img, x1, y0, shade(c, 0.6))


def resources(a):
    # Plastic: two white pellets with a glossy highlight.
    img = blank()
    p = (232, 232, 228)
    for (x, y) in ((1, 7), (6, 3)):
        poly(img, [(x, y + 2), (x + 5, y - 1), (x + 8, y), (x + 8, y + 3), (x + 3, y + 6), (x, y + 5)], shade(p, 0.86), shade(p, 0.55))
        line(img, [(x + 1, y + 2), (x + 5, y)], (255, 255, 255))
        put(img, x + 6, y + 1, (255, 255, 255))
        line(img, [(x + 2, y + 5), (x + 7, y + 3)], shade(p, 0.7))
    outline(img, (70, 72, 80))
    a.save(img, "item/plastic")

    # Sulfur: a heap of yellow crystals.
    img = blank()
    k = (230, 206, 62)
    poly(img, [(1, 13), (3, 8), (6, 5), (9, 3), (12, 6), (14, 10), (14, 13), (8, 14)], k, shade(k, 0.55))
    for pts in ([(4, 9), (6, 6), (7, 9)], [(8, 6), (9, 4), (11, 7)], [(10, 10), (12, 7), (13, 11)], [(3, 12), (6, 10), (7, 13)]):
        poly(img, pts, shade(k, 1.18))
    for x, y in ((6, 7), (9, 5), (12, 9)):
        put(img, x, y, (255, 246, 170))
    line(img, [(2, 13), (13, 13)], shade(k, 0.7))
    outline(img, (70, 58, 14))
    a.save(img, "item/sulfur")

    # Solid fuel: a pressed black briquette with an orange band.
    img = blank()
    c = (54, 50, 54)
    rect(img, 2, 3, 13, 13, c)
    bevel(img, 2, 3, 13, 13, c, 1.6, 0.5)
    rect(img, 3, 4, 12, 4, shade(c, 1.35))
    rect(img, 2, 7, 13, 9, (206, 104, 44))
    rect(img, 2, 7, 13, 7, (244, 150, 76))
    rect(img, 2, 9, 13, 9, (140, 64, 28))
    outline(img)
    a.save(img, "item/solid_fuel")

    # Rocket fuel: a canister with a red body, a steel cap and a flame mark.
    img = blank()
    c = (188, 70, 44)
    cylinder(img, 4, 11, 3, 14, c, (120, 126, 136))
    rect(img, 5, 1, 10, 2, (140, 146, 156))
    put(img, 5, 1, (200, 206, 216))
    rect(img, 4, 5, 11, 5, (90, 96, 106))
    rect(img, 4, 12, 11, 12, (90, 96, 106))
    for x, y in ((7, 7), (8, 7), (7, 8), (8, 8), (6, 9), (9, 9), (7, 9), (8, 9), (7, 10), (8, 10)):
        put(img, x, y, (255, 214, 90))
    put(img, 7, 8, (255, 246, 200))
    outline(img)
    a.save(img, "item/rocket_fuel")

    # Stone bricks: three bevelled bricks.
    img = blank()
    c = (172, 156, 128)
    for x, y in ((1, 8), (8, 8), (4, 3)):
        rect(img, x, y, x + 6, y + 4, c)
        bevel(img, x, y, x + 6, y + 4, c, 1.22, 0.62)
        put(img, x + 2, y + 2, shade(c, 0.9))
        put(img, x + 4, y + 3, shade(c, 1.08))
    outline(img, (50, 44, 36))
    a.save(img, "item/stone_brick")


def barrels(a):
    fluids = {"crude_oil_barrel": (30, 28, 32), "heavy_oil_barrel": (196, 92, 40), "light_oil_barrel": (226, 176, 60),
              "petroleum_gas_barrel": (150, 92, 190), "lubricant_barrel": (70, 170, 80), "sulfuric_acid_barrel": (220, 220, 70),
              "water_barrel": (60, 110, 210)}
    steel = (132, 140, 152)
    for name in ("barrel", *fluids):
        img = blank()
        cylinder(img, 3, 12, 2, 14, steel, shade(steel, 1.2))
        # Lid ellipse.
        rect(img, 4, 2, 11, 2, shade(steel, 1.35))
        rect(img, 4, 3, 11, 3, shade(steel, 0.9))
        for y in (5, 11):
            for x in range(3, 13):
                t = (x - 3) / 9
                put(img, x, y, shade(steel, 0.55 + (0.3 if t < 0.4 else 0)))
        if name in fluids:
            k = fluids[name]
            rect(img, 4, 7, 11, 9, k)
            rect(img, 4, 7, 11, 7, shade(k, 1.3))
            rect(img, 6, 3, 9, 3, shade(k, 0.9))
        else:
            rect(img, 7, 3, 8, 3, shade(steel, 0.6))
        outline(img)
        a.save(img, f"item/{name}")


def cards(a):
    kinds = {"speed": ((70, 130, 214), (120, 190, 255)), "efficiency": ((70, 160, 80), (130, 230, 120)), "productivity": ((196, 120, 40), (250, 180, 70))}
    for kind, (c, glow) in kinds.items():
        for tier in (1, 2, 3):
            img = blank()
            shell = (44, 48, 56)
            rect(img, 2, 1, 13, 14, shell)
            bevel(img, 2, 1, 13, 14, shell, 1.5, 0.5)
            rect(img, 3, 2, 12, 13, shade(c, 0.55))
            rect(img, 4, 3, 11, 12, shade(c, 0.8))
            # Tier marks along the top.
            for i in range(tier):
                put(img, 4 + i * 2, 3, glow)
            if kind == "speed":
                for ox in (0, 3):
                    for i in range(3):
                        put(img, 5 + ox + i, 6 + i, glow)
                        put(img, 5 + ox + i, 10 - i, glow)
                    put(img, 5 + ox, 8, shade(glow, 1.3))
            elif kind == "efficiency":
                line(img, [(9, 5), (6, 8), (8, 8), (6, 11)], glow)
                put(img, 9, 6, shade(glow, 1.3))
            else:
                rect(img, 7, 6, 8, 11, glow)
                rect(img, 5, 8, 10, 9, glow)
                put(img, 7, 6, shade(glow, 1.3))
            outline(img)
            a.save(img, f"item/{kind}_card" + ("" if tier == 1 else f"_{tier}"))


def ammo(a):
    mags = {"magazine": ((214, 150, 60), (240, 196, 96)), "piercing_magazine": ((206, 58, 50), (240, 110, 96)), "uranium_magazine": ((120, 200, 60), (176, 244, 110))}
    for name, (tip, lite) in mags.items():
        img = blank()
        body = (62, 68, 66)
        # A curved magazine: dark steel body, rounds with coloured tips at the top, a band of the tip colour.
        rows = {3: (5, 11), 4: (4, 11), 5: (4, 12), 6: (4, 12), 7: (3, 12), 8: (3, 12), 9: (3, 11), 10: (2, 11), 11: (2, 10), 12: (2, 10), 13: (3, 9)}
        for y, (x0, x1) in rows.items():
            for x in range(x0, x1 + 1):
                f = 1.25 if x <= x0 + 1 else 0.7 if x >= x1 - 1 else 1.0
                put(img, x, y, shade(body, f))
        for x, y in ((5, 1), (8, 1), (11, 2)):
            rect(img, x, y, x + 1, y + 2, tip)
            put(img, x, y, lite)
            put(img, x, y + 2, (196, 160, 70))
        for y in (8, 9):
            x0, x1 = rows[y]
            rect(img, x0 + 2, y, x1 - 2, y, tip if y == 8 else shade(tip, 0.7))
        for y in (5, 6):
            put(img, rows[y][0] + 2, y, shade(body, 1.45))
        outline(img)
        a.save(img, f"item/{name}")
    shells = {"shotgun_shells": ((196, 52, 44), (214, 176, 70)), "piercing_shells": ((60, 96, 190), (214, 176, 70))}
    for name, (body, brass) in shells.items():
        img = blank()
        for i, x in enumerate((2, 6, 10)):
            top = 2 + (i % 2)
            rect(img, x, top, x + 3, 13, body)
            rect(img, x, top, x, 13, shade(body, 1.3))
            rect(img, x + 3, top, x + 3, 13, shade(body, 0.6))
            rect(img, x, top, x + 3, top, shade(body, 1.15))
            rect(img, x, 11, x + 3, 13, brass)
            put(img, x, 11, shade(brass, 1.3))
        outline(img)
        a.save(img, f"item/{name}")
    # Grenades.
    img = blank()
    c = (78, 92, 62)
    ellipse(img, (3, 5, 12, 14), c, shade(c, 0.5))
    for v in (8, 11):
        line(img, [(4, v), (11, v)], (50, 58, 42))
    for x in (6, 9):
        line(img, [(x, 6), (x, 13)], (50, 58, 42))
    rect(img, 6, 3, 9, 5, (120, 124, 132))
    put(img, 6, 3, (180, 186, 196))
    line(img, [(9, 3), (12, 1)], (170, 150, 80))
    put(img, 5, 7, shade(c, 1.45))
    outline(img)
    a.save(img, "item/grenade")
    img = blank()
    c = (96, 100, 108)
    for cx, cy in ((4, 10), (11, 10), (7.5, 5)):
        ellipse(img, (cx - 3, cy - 3, cx + 3, cy + 3), c, shade(c, 0.5))
        put(img, cx - 1, cy - 1, shade(c, 1.45))
        rect(img, cx - 2, cy, cx + 2, cy, (200, 80, 50))
    rect(img, 7, 1, 8, 2, (170, 150, 80))
    outline(img)
    a.save(img, "item/cluster_grenade")

    img = blank()
    rect(img, 2, 4, 13, 12, (176, 150, 96))
    bevel(img, 2, 4, 13, 12, (176, 150, 96), 1.25, 0.55)
    rect(img, 2, 7, 13, 8, (190, 56, 46))
    rect(img, 6, 2, 9, 4, (120, 100, 64))
    outline(img)
    a.save(img, "item/explosives")


def tools(a):
    # Multiblock inspector (joining wrench): a steel spanner with a blue grip.
    img = blank()
    s = (184, 190, 200)
    for i in range(9):
        x, y = 4 + i, 11 - i
        put(img, x, y, s)
        put(img, x, y + 1, shade(s, 0.7))
    ellipse(img, (1, 10, 5, 14), None, s)
    rect(img, 2, 12, 3, 13, (0, 0, 0))
    for x, y in ((2, 12), (3, 13), (2, 13), (3, 12)):
        img.putpixel((x, y), (0, 0, 0, 0))
    ellipse(img, (10, 1, 14, 5), None, s)
    for x, y in ((12, 3), (11, 3), (12, 2)):
        img.putpixel((x, y), (0, 0, 0, 0))
    for i in range(4):
        put(img, 5 + i, 11 - i, (70, 140, 210))
    outline(img)
    a.save(img, "item/joining_wrench")

    img = blank()
    c = (170, 46, 42)
    rect(img, 2, 3, 13, 13, c)
    bevel(img, 2, 3, 13, 13, c, 1.3, 0.55)
    rect(img, 6, 1, 9, 3, (90, 94, 102))
    rect(img, 7, 6, 8, 11, (240, 240, 236))
    rect(img, 5, 8, 10, 9, (240, 240, 236))
    outline(img)
    a.save(img, "item/repair_kit")


def late_items(a):
    # Light structure: a lattice of pale alloy struts.
    img = blank()
    c = (196, 204, 214)
    d = ImageDraw.Draw(img)
    for off in (0, 1):
        o = off * 0
    rect(img, 1, 1, 14, 2, c)
    rect(img, 1, 13, 14, 14, shade(c, 0.75))
    rect(img, 1, 1, 2, 14, shade(c, 1.15))
    rect(img, 13, 1, 14, 14, shade(c, 0.7))
    line(img, [(2, 13), (13, 2)], shade(c, 0.95))
    line(img, [(2, 2), (13, 13)], shade(c, 1.1))
    rect(img, 6, 6, 9, 9, shade(c, 0.8))
    rect(img, 7, 7, 8, 8, (90, 150, 210))
    for x, y in ((1, 1), (13, 1), (1, 13), (13, 13)):
        put(img, x, y, (240, 244, 250))
    outline(img, (50, 54, 64))
    a.save(img, "item/light_structure")

    # Rail: a piece of track seen from above, two steel rails on wooden sleepers.
    img = blank()
    wood = (112, 80, 52)
    for y in (2, 6, 10, 13):
        rect(img, 1, y, 14, y + 1, wood)
        rect(img, 1, y, 14, y, shade(wood, 1.25))
    rail = (176, 182, 192)
    for x in (4, 10):
        rect(img, x, 0, x + 1, 15, rail)
        rect(img, x, 0, x, 15, shade(rail, 1.3))
        rect(img, x + 1, 0, x + 1, 15, shade(rail, 0.6))
    outline(img)
    a.save(img, "item/train_rail")


def rolling_stock(a):
    # Locomotive: side view, red boiler, dark cab, chimney and wheels.
    img = blank()
    red = (176, 48, 42)
    rect(img, 1, 6, 10, 11, red)
    rect(img, 1, 6, 10, 6, shade(red, 1.3))
    rect(img, 1, 11, 10, 11, shade(red, 0.6))
    rect(img, 10, 3, 14, 11, (52, 56, 64))
    rect(img, 11, 4, 13, 6, (130, 190, 230))
    rect(img, 2, 3, 4, 5, (40, 42, 48))
    rect(img, 1, 12, 14, 12, (70, 74, 82))
    for x in (3, 7, 12):
        ellipse(img, (x - 1, 12, x + 1, 14), (36, 36, 40), (90, 94, 100))
    put(img, 1, 8, (255, 240, 180))
    outline(img)
    a.save(img, "item/locomotive")
    # Cargo wagon: an open yellow hopper on wheels.
    img = blank()
    y_ = (214, 170, 52)
    poly(img, [(1, 5), (14, 5), (12, 11), (3, 11)], y_, shade(y_, 0.55))
    rect(img, 2, 6, 13, 7, (60, 52, 44))
    line(img, [(2, 5), (13, 5)], shade(y_, 1.3))
    for x in (4, 11):
        ellipse(img, (x - 1, 12, x + 1, 14), (36, 36, 40), (90, 94, 100))
    rect(img, 2, 11, 13, 11, (70, 74, 82))
    outline(img)
    a.save(img, "item/cargo_wagon")
    # Fluid wagon: a blue tank on a frame.
    img = blank()
    b = (64, 116, 190)
    rect(img, 1, 4, 14, 10, b)
    bevel(img, 1, 4, 14, 10, b, 1.3, 0.55)
    rect(img, 2, 5, 13, 5, shade(b, 1.35))
    rect(img, 7, 2, 8, 3, (150, 156, 166))
    rect(img, 1, 11, 14, 11, (70, 74, 82))
    for x in (4, 11):
        ellipse(img, (x - 1, 12, x + 1, 14), (36, 36, 40), (90, 94, 100))
    outline(img)
    a.save(img, "item/fluid_wagon")


def misc_items(a):
    # Fuel cells: a steel canister with a glowing green core.
    for name, k in (("fuel_cell", (142, 244, 82)), ("used_fuel_cell", (84, 94, 80))):
        img = blank()
        s = (140, 146, 156)
        cylinder(img, 4, 11, 1, 14, s, shade(s, 1.25))
        rect(img, 6, 4, 9, 11, k)
        rect(img, 6, 4, 6, 11, shade(k, 1.3))
        for y in (6, 9):
            rect(img, 6, y, 9, y, shade(k, 0.65))
        rect(img, 4, 2, 11, 2, shade(s, 0.6))
        rect(img, 4, 13, 11, 13, shade(s, 0.55))
        outline(img)
        a.save(img, f"item/{name}")

    # Satellite: a body with two blue solar wings.
    img = blank()
    for x0 in (0, 11):
        rect(img, x0, 5, x0 + 4, 10, (44, 78, 160))
        for x in range(x0 + 1, x0 + 4, 2):
            rect(img, x, 5, x, 10, (80, 120, 210))
        rect(img, x0, 5, x0 + 4, 5, (110, 150, 230))
    rect(img, 5, 6, 10, 9, (190, 196, 206))
    bevel(img, 5, 6, 10, 9, (190, 196, 206), 1.2, 0.6)
    rect(img, 7, 2, 8, 5, (150, 156, 166))
    put(img, 7, 1, (230, 80, 60))
    outline(img)
    a.save(img, "item/satellite")

    # Rocket control unit: a dark box with a screen and buttons.
    img = blank()
    c = (70, 76, 88)
    rect(img, 2, 2, 13, 13, c)
    bevel(img, 2, 2, 13, 13, c, 1.35, 0.5)
    rect(img, 4, 4, 11, 7, (40, 120, 170))
    rect(img, 4, 4, 11, 4, (110, 200, 240))
    for x, col in ((4, (230, 80, 60)), (7, (240, 200, 70)), (10, (90, 210, 100))):
        rect(img, x, 10, x + 1, 11, col)
    outline(img)
    a.save(img, "item/rocket_control_unit")


def wires(a):
    for name, c in (("red_wire", (206, 48, 44)), ("green_wire", (60, 170, 72))):
        img = blank()
        # A coil of insulated wire with two bare copper ends.
        for y in range(2, 14):
            for x in range(2, 14):
                dx, dy = (x - 7.5) / 5.8, (y - 7.5) / 5.8
                r = math.hypot(dx, dy)
                if 0.45 <= r <= 1.0:
                    f = 1.05 - (dx + dy) * 0.28
                    put(img, x, y, shade(c, f * (1.1 if (x + y) % 3 else 0.85)))
        for x, y in ((1, 13), (2, 14), (14, 2), (13, 1)):
            put(img, x, y, (226, 140, 80))
        outline(img)
        a.save(img, f"item/{name}")


def items(a):
    plates(a)
    gear(a)
    sticks(a)
    cable(a)
    circuits(a)
    engines(a)
    battery(a)
    resources(a)
    barrels(a)
    cards(a)
    ammo(a)
    tools(a)
    late_items(a)
    rolling_stock(a)
    misc_items(a)
    wires(a)


# ---------------------------------------------------------------- blocks

def chest(side_c, top_c, seed, band, latch):
    side = brushed(side_c, seed, 0.03)
    bevel(side, 0, 0, 15, 15, side_c, 1.25, 0.55, 1)
    # Lid seam and a metal band around the body.
    rect(side, 1, 4, 14, 4, shade(side_c, 0.5))
    rect(side, 1, 5, 14, 5, shade(side_c, 1.15))
    rect(side, 0, 10, 15, 11, band)
    rect(side, 0, 10, 15, 10, shade(band, 1.3))
    rect(side, 0, 11, 15, 11, shade(band, 0.65))
    # Latch.
    rect(side, 7, 3, 8, 7, latch)
    put(side, 7, 3, shade(latch, 1.35))
    put(side, 8, 6, shade(latch, 0.6))
    bolts(side, side_c, ((1, 1), (14, 1), (1, 14), (14, 14)))
    top = brushed(top_c, seed + 1, 0.03)
    bevel(top, 0, 0, 15, 15, top_c, 1.25, 0.55, 1)
    sunk(top, 3, 3, 12, 12, top_c, 0.7, 1.12)
    bolts(top, top_c, ((1, 1), (14, 1), (1, 14), (14, 14)))
    return side, top


def chests(a):
    specs = {
        "wooden_chest": ((146, 104, 60), (156, 112, 66), (92, 96, 104), (70, 74, 82)),
        "iron_chest": ((168, 174, 184), (176, 182, 192), (96, 102, 112), (60, 64, 72)),
        "steel_chest": ((104, 112, 126), (112, 120, 134), (62, 68, 80), (200, 206, 214)),
    }
    for i, (name, (s, t, band, latch)) in enumerate(specs.items()):
        side, top = chest(s, t, 300 + i * 3, band, latch)
        a.save(side, f"block/{name}_side")
        a.save(top, f"block/{name}_top")


def pipes(a):
    c = (150, 154, 160)
    img = brushed(c, 310, 0.025, vertical=True)
    # A round steel pipe: bright highlight left of centre, dark edges.
    for y in range(16):
        for x, f in ((0, 0.62), (1, 0.78), (3, 1.12), (4, 1.32), (5, 1.2), (11, 0.86), (13, 0.72), (14, 0.62), (15, 0.55)):
            put(img, x, y, shade(c, f))
    a.save(img, "block/pipe")
    hood = frame((128, 134, 144), 311, 2)
    a.save(hood, "block/pipe_hood")


def poles(a):
    # Small pole: creosoted wood with steel bands.
    wood = (118, 84, 52)
    img = brushed(wood, 320, 0.06, vertical=True)
    for y in (3, 12):
        rect(img, 0, y, 15, y + 1, (96, 102, 112))
        rect(img, 0, y, 15, y, (150, 156, 166))
    a.save(img, "block/small_pole")
    for name, c, seed in (("medium_pole", (128, 134, 144), 321), ("big_pole", (112, 120, 132), 322)):
        img = brushed(c, seed, 0.03, vertical=True)
        for x, f in ((0, 0.7), (4, 1.25), (5, 1.15), (12, 0.75), (15, 0.6)):
            for y in range(16):
                put(img, x, y, shade(img.getpixel((x, y)), f))
        for y in (2, 13):
            rect(img, 0, y, 15, y, shade(c, 0.55))
            rect(img, 0, y + 1, 15, y + 1, shade(c, 1.2))
        a.save(img, f"block/{name}")
    sub = frame((118, 124, 136), 323, 2)
    louvres(sub, 4, 4, 11, 11, (118, 124, 136), 2)
    rect(sub, 5, 13, 10, 13, (226, 184, 56))
    a.save(sub, "block/substation")


def solar(a):
    cell = (36, 52, 112)
    img = Image.new("RGBA", (16, 16), cell + (255,))
    for gy in range(3):
        for gx in range(3):
            x0, y0 = gx * 5 + 1, gy * 5 + 1
            rect(img, x0, y0, x0 + 3, y0 + 3, (44, 64, 136))
            rect(img, x0, y0, x0 + 3, y0, (70, 96, 180))
            put(img, x0, y0 + 1, (120, 150, 230))
            put(img, x0 + 1, y0 + 1, (150, 180, 245))
            rect(img, x0 + 3, y0 + 1, x0 + 3, y0 + 3, (26, 38, 86))
    for v in (0, 5, 10, 15):
        rect(img, v, 0, v, 15, (150, 158, 170))
        rect(img, 0, v, 15, v, (150, 158, 170))
    a.save(img, "block/solar_panel")
    fr = brushed((128, 136, 148), 330, 0.03)
    bevel(fr, 0, 0, 15, 15, (128, 136, 148), 1.3, 0.55)
    bolts(fr, (128, 136, 148))
    a.save(fr, "block/solar_panel_frame")


def steam(a):
    fr = frame((92, 98, 108), 340, 2)
    louvres(fr, 4, 5, 11, 10, (92, 98, 108), 2)
    a.save(fr, "block/steam_engine_frame")
    cyl = brushed((120, 126, 136), 341, 0.03)
    for y in range(16):
        f = 0.7 + 0.6 * math.sin(math.pi * (y % 4) / 4)
        for x in range(16):
            put(cyl, x, y, shade(cyl.getpixel((x, y)), f))
    rect(cyl, 0, 0, 15, 0, (170, 176, 186))
    a.save(cyl, "block/steam_engine_cylinder")
    # Steam turbine casing: riveted steel panels with a seam.
    for name, seed in (("steam_turbine_side", 342), ("steam_turbine_back", 343), ("steam_turbine_top", 344)):
        img = frame((112, 118, 130), seed, 2)
        rect(img, 2, 7, 13, 7, shade((112, 118, 130), 0.6))
        rect(img, 2, 8, 13, 8, shade((112, 118, 130), 1.18))
        a.save(img, f"block/{name}")


def wall(a):
    c = (150, 146, 138)
    img = brushed(c, 350, 0.04)
    mortar = shade(c, 0.62)
    for row, y in enumerate(range(0, 16, 4)):
        rect(img, 0, y, 15, y, mortar)
        off = 0 if row % 2 == 0 else 4
        for x in range(off, 16, 8):
            rect(img, x, y, x, min(15, y + 3), mortar)
        rect(img, 0, y + 1, 15, y + 1, shade(c, 1.12))
    # Steel coping along the top.
    rect(img, 0, 0, 15, 1, (104, 110, 120))
    rect(img, 0, 0, 15, 0, (160, 166, 176))
    a.save(img, "block/wall")


def battery_cells(a):
    c = (58, 64, 76)
    img = frame(c, 360, 2)
    louvres(img, 4, 3, 11, 12, c, 3)
    led(img, 7, 7, (90, 220, 120))
    a.save(img, "block/battery_cell")
    top = frame(shade(c, 0.9), 361, 1, rivets=False)
    rect(top, 4, 6, 6, 9, (200, 60, 54))
    rect(top, 9, 6, 11, 9, (60, 100, 200))
    put(top, 5, 7, (255, 140, 120))
    put(top, 10, 7, (140, 180, 255))
    a.save(top, "block/battery_cell_top")


def pumps(a):
    for name, c, seed in (("offshore_pump", (70, 130, 128), 370), ("pumpjack", (62, 112, 70), 371), ("fluid_pump", (70, 104, 160), 372)):
        img = frame(c, seed, 2)
        bolts(img, c)
        a.save(img, f"block/{name}")


def belt_hoods(a):
    for name, c, seed in (("belt_hood", (214, 176, 52), 380), ("fast_belt_hood", (196, 60, 52), 381), ("express_belt_hood", (64, 150, 200), 382)):
        img = frame(c, seed, 2)
        a.save(img, f"block/{name}")


def blocks(a):
    chests(a)
    pipes(a)
    poles(a)
    solar(a)
    steam(a)
    wall(a)
    battery_cells(a)
    pumps(a)
    belt_hoods(a)


def heat_exchanger_model(a):
    """A single heat exchanger: a finned body with cut corners on a steel base, pipe stubs on its ports."""
    for on in ("", "_on"):
        path = a.ASSETS / "models" / "block" / f"heat_exchanger{on}.json"
        old = json.loads(path.read_text())
        t = {k: v for k, v in old["textures"].items() if k != "particle"}
        t["frame"] = look.tex("machine_frame")
        body = {"north": "north", "south": "south", "east": "east", "west": "west", "up": "up", "down": "down", "*": "east"}
        els = look.octagon(a, 1, 15, 3, body)
        els += [a.box((0, 0, 0), (16, 1, 16), "frame"), a.box((1, 15, 1), (15, 16, 15), "frame")]
        els += [a.box((x, 1, z), (x + 2, 15, z + 2), "frame") for x, z in ((0.5, 0.5), (13.5, 0.5), (0.5, 13.5), (13.5, 13.5))]
        # Pipe stubs on the east and west water ports and the steam outlet on top.
        els += [a.box((15.2, 5, 5), (16, 11, 11), {"east": "east", "*": "frame"}, ("east",)),
                a.box((0, 5, 5), (0.8, 11, 11), {"west": "west", "*": "frame"}, ("west",)),
                a.box((5, 15.2, 5), (11, 16, 11), {"up": "up", "*": "frame"}, ("up",))]
        if on:
            els = [look.glow(e) if any(f["texture"] in ("#north", "#up") for f in e["faces"].values()) and e["from"][1] >= 1 and e["to"][1] <= 15.01 and e["from"][0] >= 3
                   else e for e in els]
        look.rebuild(a, f"block/heat_exchanger{on}", t, els, t["north"])


def write_all(a):
    items(a)
    blocks(a)
    heat_exchanger_model(a)
