"""The part of assets.py that shapes the machines of one block: furnaces, drills, assemblers, steam power, labs and poles.

Each one is built from a few boxes, so that it has a fire that lies deep in the wall, a drill that turns or a dome of glass.
Whatever moves is an animated texture, which costs nothing when a factory has thousands of them.
The functions get assets.py as `a`, because it cannot be imported from here.
"""
import math

from PIL import Image, ImageDraw

FRAMES = 8


def strip(frames):
    img = Image.new("RGBA", (16, 16 * len(frames)))
    for i, f in enumerate(frames):
        img.paste(f, (0, 16 * i))
    return img


def machine(a, name, textures, elements, scale=0.625, down=0.0, active=True):
    """textures maps a key to a picture, or to one at rest and one at work. The latter may be a list of frames."""
    keys, on_keys = {}, {}
    for key, t in textures.items():
        off, on = t if isinstance(t, tuple) else (t, None)
        keys[key] = on_keys[key] = f"{name}_{key}"
        a.save(off, f"block/{name}_{key}")
        if on is None:
            continue
        on_keys[key] = f"{name}_{key}_on"
        a.save(strip(on) if isinstance(on, list) else on, f"block/{name}_{key}_on")
        if isinstance(on, list):
            a.write(a.ASSETS / f"textures/block/{name}_{key}_on.png.mcmeta", {"animation": {"frametime": 2}})
    a.model(f"block/{name}", keys, elements)
    if active:
        a.model(f"block/{name}_on", on_keys, elements)
        a.variants(name, {"active=false": name, "active=true": f"{name}_on"})
    else:
        a.variants(name, {"": name})
    a.item_model(name, name, **({} if scale == 0.625 else {"display": {"gui": {"rotation": [30, 225, 0], "translation": [0, -down, 0], "scale": [scale] * 3}}}))


def gear(img, cx, cy, radius, hole, turn, color, teeth=8, back=None):
    """A gear lit from the top left. turn is in teeth. Without back the hole stays as it is."""
    step = 360 / teeth
    for y in range(img.height):
        for x in range(img.width):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            r, t = math.hypot(dx, dy), (math.degrees(math.atan2(dy, dx)) - turn * step) % step
            tooth = min(t, step - t) < step * 0.29
            edge = radius if tooth else radius * 0.79
            if r > edge:
                continue
            if r < hole:
                if back:
                    img.putpixel((x, y), back + (255,))
                continue
            lit = -(dx + dy) / (r + 0.01)
            f = 1.22 if lit > 0.7 else 1 if lit > -0.4 else 0.78
            if r > edge - 0.95 or r < hole + 0.8:
                f *= 0.52
            img.putpixel((x, y), tuple(max(0, min(255, round(v * f))) for v in color) + (255,))


def flames(frame, back=(30, 22, 20)):
    """A fire that fills the picture from the bottom, in one of the frames of a loop."""
    img = Image.new("RGBA", (16, 16), back + (255,))
    t = frame / FRAMES * 2 * math.pi
    for x in range(16):
        high = 7.2 + 2.4 * math.sin(x * 1.9 + t) + 1.7 * math.sin(x * 0.8 - 2 * t + 1) + 1.2 * math.sin(x * 3.1 + 3 * t)
        for y in range(16):
            up = 15 - y
            if up > high:
                continue
            f = up / max(high, 1)
            c = (255, 240, 170) if f < 0.22 else (255, 196, 74) if f < 0.48 else (240, 128, 34) if f < 0.78 else (176, 58, 24)
            img.putpixel((x, y), c + (255,))
    return img


def cold(a, seed):
    """An empty hearth with ash in it."""
    img = a.noise(16, (34, 30, 29), 0.12, seed)
    d = ImageDraw.Draw(img)
    for x in range(16):
        h = 1 + (x * 5 + 2) % 3
        d.line([(x, 15 - h), (x, 15)], (62, 57, 54) if x % 3 else (78, 72, 68))
    return img


def burning():
    return [flames(i) for i in range(FRAMES)]


def hearth(a, x0, y0, x1, y1, z=0.0, deep=4.0, right=16.0, top=16.0, back=16.0, wall="side", front="front"):
    """Walls around an opening in the north side, and the fire at its end."""
    faces = {"north": front, "up": "top", "*": wall}
    return [a.box((0, 0, z), (x0, top, back), faces), a.box((x1, 0, z), (right, top, back), faces),
            a.box((x0, y1, z), (x1, top, back), faces), a.box((x0, 0, z), (x1, y0, back), faces),
            a.box((x0, y0, z + deep), (x1, y1, back), {"north": "fire", "*": wall}, ("north",))]


def chimney(a, x, z, size=3.0, y0=16.0, top=22.0, tex="pipe"):
    return [a.box((x, y0, z), (x + size, top, z + size), {"up": "hole", "*": tex}),
            a.box((x - 0.5, top - 1.5, z - 0.5), (x + size + 0.5, top + 0.01, z + size + 0.5), tex, ("north", "south", "east", "west", "down"))]


def soot(a, color, seed):
    """Sheet metal with rings, black at the upper end."""
    img = a.noise(16, color, 0.06, seed)
    for y in range(16):
        for x in range(16):
            f = 0.55 + 0.45 * min(1, ((y + 6) % 16) / 9)
            img.putpixel((x, y), a.shade(img.getpixel((x, y)), f) + (255,))
    return img


def slits(a, img, y0, y1, glow):
    """Openings in a wall through which one sees the fire."""
    d = ImageDraw.Draw(img)
    for x in (4, 7, 10):
        d.rectangle((x, y0, x + 1, y1), (28, 24, 24))
        if glow:
            d.rectangle((x, y0 + 1, x + 1, y1), (226, 104, 30))
            d.line([(x, y1), (x + 1, y1)], (255, 206, 96))
    return img


def furnaces(a):
    shade = a.shade

    def furnace(name, wall, frame, pipe):
        def side(glow):
            return slits(a, wall(8), 10, 13, glow)
        front = wall(9)
        d = ImageDraw.Draw(front)
        d.rectangle((3, 4, 12, 13), shade(frame, 0.7))
        d.rectangle((3, 4, 12, 4), shade(frame, 1.15))
        d.line([(3, 13), (12, 13)], shade(frame, 0.45))
        top = wall(10)
        ImageDraw.Draw(top).rectangle((3, 3, 9, 9), shade(frame, 0.55), shade(frame, 0.85))
        machine(a, name, {"side": (side(False), side(True)), "front": front, "top": top, "fire": (cold(a, 200), burning()),
                          "pipe": soot(a, pipe, 201), "hole": a.noise(16, (22, 20, 20), 0.1, 202)},
                hearth(a, 4, 3, 12, 11) + chimney(a, 11, 11), 0.56, 1.2)

    furnace("stone_furnace", lambda s: a.bricks((132, 126, 118), s), (96, 92, 88), (104, 98, 92))
    furnace("steel_furnace", lambda s: a.panel(a.METAL["steel"], s), (84, 92, 104), (96, 104, 116))

    # Two crucibles stand on top of the kiln. What is in them glows while it works.
    brick = (150, 82, 58)

    def pot(lit):
        img = a.noise(16, (70, 58, 54), 0.08, 203)
        ImageDraw.Draw(img).rectangle((4, 4, 11, 11), (255, 168, 56) if lit else (112, 92, 78), (214, 96, 30) if lit else (84, 68, 60))
        return img

    front = a.bricks(brick, 12)
    ImageDraw.Draw(front).rectangle((3, 5, 12, 13), (84, 72, 68))
    machine(a, "alloy_kiln", {"side": (slits(a, a.bricks(brick, 11), 10, 13, False), slits(a, a.bricks(brick, 11), 10, 13, True)), "front": front,
                              "top": a.bricks(shade(brick, 0.9), 13), "fire": (cold(a, 204), burning()), "pot": (pot(False), pot(True)),
                              "pipe": soot(a, (112, 84, 74), 205), "hole": a.noise(16, (22, 20, 20), 0.1, 202)},
            hearth(a, 4, 3, 12, 10) + chimney(a, 11, 11)
            + [a.box((x, 16, 3), (x + 4.5, 19, 7.5), "pot", ("north", "south", "east", "west")) for x in (2.5, 9)]
            + [a.box((x, 18, 3), (x + 4.5, 18.5, 7.5), "pot", ("up",)) for x in (2.5, 9)], 0.56, 1.2)

    # Glowing bars in an electric furnace, and cooling fins on its roof.
    e = (160, 166, 174)

    def coil(lit):
        img = a.noise(16, (255, 136, 44) if lit else (96, 70, 62), 0.08, 206)
        d = ImageDraw.Draw(img)
        for x in range(0, 16, 3):
            d.line([(x, 0), (x, 15)], (255, 214, 120) if lit else (124, 92, 80))
        return img

    def oven(lit):
        return a.noise(16, (120, 44, 20) if lit else (32, 30, 32), 0.12, 207)

    front = a.panel(e, 81)
    d = ImageDraw.Draw(front)
    d.rectangle((3, 3, 12, 12), (74, 78, 86))
    on = front.copy()
    a.lamp(front, 7, 1, False)
    a.lamp(on, 7, 1, True)
    side = a.panel(e, 83)
    d = ImageDraw.Draw(side)
    for y in (4, 6, 8, 10):
        d.line([(4, y), (11, y)], shade(e, 0.5))
        d.line([(4, y + 1), (11, y + 1)], shade(e, 1.12))
    machine(a, "electric_furnace", {"side": side, "front": (front, on), "top": a.panel(shade(e, 0.92), 82), "fire": (oven(False), oven(True)),
                                    "coil": (coil(False), coil(True)), "fin": a.noise(16, (94, 100, 110), 0.05, 208)},
            hearth(a, 4, 4, 12, 12, deep=5)
            + [a.box((4, y, 2), (12, y + 1, 3), "coil") for y in (5, 7.5, 10)]
            + [a.box((x, 16, 3), (x + 1, 18, 13), "fin") for x in (3, 5.25, 7.5, 9.75, 12)], 0.6, 0.6)


def drills(a):
    shade = a.shade

    def bit(turn):
        img = a.noise(16, (120, 126, 136), 0.05, 210)
        for y in range(16):
            for x in range(16):
                v = (x + y * 1.5 - turn * 8 / FRAMES * 1.0) % 8
                img.putpixel((x, y), shade(img.getpixel((x, y)), 1.35 if v < 1.5 else 0.5 if v > 6 else 1) + (255,))
        return img

    for name, c, burner in (("burner_drill", (122, 100, 80), True), ("electric_drill", (196, 152, 50), False)):
        def side(glow=False):
            img = a.panel(c, 19)
            d = ImageDraw.Draw(img)
            d.line([(0, 8), (15, 8)], shade(c, 0.5))
            if burner:
                for x in (4, 7, 10):
                    d.rectangle((x, 3, x + 1, 5), (226, 104, 30) if glow else (34, 30, 28))
            else:
                for x in range(16):
                    img.putpixel((x, 7), ((40, 42, 48) if (x // 2) % 2 else (236, 200, 74)) + (255,))
                for y in (3, 5):
                    d.line([(4, y), (11, y)], shade(c, 0.5))
            # Legs of dark steel.
            for y in range(9, 16):
                for x in range(16):
                    img.putpixel((x, y), shade((84, 88, 96), 1.2 if x in (0, 13) else 0.7 if x in (2, 15) else 1) + (255,))
            return img

        def front(lit):
            img = side(lit)
            d = ImageDraw.Draw(img)
            if burner:
                d.rectangle((3, 2, 12, 7), shade(c, 0.55))
            else:
                a.lamp(img, 12, 2, lit)
            d.rectangle((4, 9, 11, 15), (92, 96, 104), (62, 66, 74))
            d.rectangle((6, 10, 9, 14), (18, 17, 18))
            return img

        def top(turn=None):
            img = a.panel(c, 20)
            ImageDraw.Draw(img).rectangle((2, 2, 13, 13), (44, 44, 48), shade(c, 0.6))
            gear(img, 7.5 if burner else 8, 7.5 if burner else 8, 4.6 if burner else 5.6, 1.4, 0 if turn is None else turn / FRAMES, (150, 156, 166), back=(30, 30, 34))
            return img

        elements = [a.box((x, 0, z), (x + 3, 7, z + 3), "side") for x in (0, 13) for z in (0, 13)]
        elements += [a.box((5, 3, 5), (11, 7, 11), "bit"), a.box((6, 1.5, 6), (10, 3, 10), "bit"), a.box((7, 0, 7), (9, 1.5, 9), "bit"),
                     a.box((4, 0, 0), (12, 7, 3.5), {"north": "front", "*": "steel"})]
        textures = {"side": (side(), side(True)), "front": (front(False), front(True)), "top": (top(), [top(i) for i in range(FRAMES)]),
                    "bit": (bit(0), [bit(i) for i in range(FRAMES)]), "steel": a.noise(16, (76, 80, 88), 0.06, 211)}
        if burner:
            faces = {"north": "front", "up": "top", "down": "steel", "*": "side"}
            elements += [a.box((0, 7, 3), (16, 16, 16), faces), a.box((0, 7, 0), (4, 16, 3), faces), a.box((12, 7, 0), (16, 16, 3), faces),
                         a.box((4, 13, 0), (12, 16, 3), faces), a.box((4, 7, 0), (12, 9, 3), faces), a.box((4, 9, 2.9), (12, 13, 3), "fire", ("north",))]
            elements += chimney(a, 11, 11)
            textures |= {"fire": (cold(a, 212), burning()), "pipe": soot(a, (96, 86, 78), 213), "hole": a.noise(16, (22, 20, 20), 0.1, 202)}
        else:
            elements.append(a.box((0, 7, 0), (16, 16, 16), {"north": "front", "up": "top", "down": "steel", "*": "side"}))
        machine(a, name, textures, elements, *((0.56, 1.2) if burner else ()))


def assemblers(a):
    shade = a.shade
    for name, c, seed in (("assembler", (88, 112, 142), 14), ("assembler_2", (82, 130, 100), 35), ("assembler_3", (158, 146, 84), 420)):
        side = a.panel(c, seed)
        d = ImageDraw.Draw(side)
        d.rectangle((3, 3, 12, 8), shade(c, 0.55))
        d.line([(3, 3), (12, 3)], shade(c, 0.4))
        for y in (4, 6, 8):
            d.line([(4, y), (11, y)], shade(c, 1.25))
        d.line([(1, 10), (14, 10)], shade(c, 1.3))
        d.line([(1, 11), (14, 11)], shade(c, 0.65))
        for x in range(1, 15):
            side.putpixel((x, 13), ((222, 176, 52) if (x // 2) % 2 else (40, 42, 48)) + (255,))

        def front(lit, turn=0.0):
            img = a.panel(c, seed + 2)
            d = ImageDraw.Draw(img)
            d.rectangle((1, 1, 14, 14), shade(c, 0.8))
            d.rectangle((2, 2, 13, 13), (28, 32, 40), shade(c, 0.5))
            gear(img, 6.6, 9, 4.9, 1.3, turn, (186, 192, 202), back=(28, 32, 40))
            gear(img, 11.2, 5, 2.9, 0.8, -turn + 0.5, a.METAL["bronze"], teeth=6, back=(28, 32, 40))
            return a.lamp(img, 12, 12, lit)

        def wheel(turn=0.0):
            img = Image.new("RGBA", (16, 16))
            gear(img, 8, 8, 6.8, 2, turn, (176, 182, 192), teeth=10)
            return img

        top = a.panel(c, seed + 1)
        ImageDraw.Draw(top).rectangle((1, 1, 14, 14), (46, 50, 58), shade(c, 0.6))
        turns = [i / FRAMES for i in range(FRAMES)]
        back = a.port(a.panel(c, seed), None) if name != "assembler" else side
        machine(a, name, {"side": side, "front": (front(False), [front(True, t) for t in turns]), "top": top, "back": back, "gear": (wheel(), [wheel(t) for t in turns]),
                          "hub": a.noise(16, a.METAL["bronze"], 0.05, seed + 3)}, [
            a.box((0, 0, 0), (16, 15, 16), {"north": "front", "south": "back", "up": "top", "*": "side"}),
            a.box((0, 15, 0), (16, 16, 1), "side"), a.box((0, 15, 15), (16, 16, 16), "side"), a.box((0, 15, 1), (1, 16, 15), "side"), a.box((15, 15, 1), (16, 16, 15), "side"),
            a.box((0, 15.6, 0), (16, 15.6, 16), "gear", ("up",)), a.box((6.5, 15, 6.5), (9.5, 16.2, 9.5), "hub")])


def steam(a):
    shade, b = a.shade, a.METAL["bronze"]
    dark = (88, 92, 100)
    brick = (112, 74, 58)

    def flange(inner, seed):
        img = a.noise(16, (110, 112, 120), 0.05, seed)
        d = ImageDraw.Draw(img)
        d.rectangle((4, 4, 11, 11), (110, 112, 120), (66, 68, 74))
        d.ellipse((5, 5, 10, 10), inner, (54, 54, 60))
        return img

    # Fire below, a tank with copper bands above.
    tank = a.noise(16, b, 0.05, 220)
    d = ImageDraw.Draw(tank)
    for x, f in ((0, 0.62), (1, 0.8), (2, 1.02), (3, 1.18), (4, 1.24), (5, 1.14), (12, 0.88), (13, 0.8), (14, 0.7), (15, 0.6)):
        for y in range(16):
            tank.putpixel((x, y), shade(tank.getpixel((x, y)), f) + (255,))
    for y in (2, 7):
        d.line([(0, y), (15, y)], shade(b, 0.55))
        for x in range(1, 16, 3):
            d.point((x, y), shade(b, 1.35))
    gauge = tank.copy()
    d = ImageDraw.Draw(gauge)
    d.ellipse((5, 2, 10, 7), (232, 230, 220), (56, 50, 44))
    d.line([(7, 5), (9, 3)], (196, 50, 40))
    top = a.noise(16, shade(b, 0.92), 0.05, 221)
    ImageDraw.Draw(top).ellipse((1, 1, 14, 14), shade(b, 1.04), shade(b, 0.6))
    box = a.bricks(brick, 222)
    ImageDraw.Draw(box).line([(0, 8), (15, 8)], (66, 68, 74))
    front = box.copy()
    ImageDraw.Draw(front).rectangle((3, 9, 12, 15), (62, 60, 62))
    machine(a, "boiler", {"tank": tank, "gauge": gauge, "front": front, "side": box, "top": top, "fire": (cold(a, 223), burning()), "pipe": soot(a, (104, 84, 66), 224),
                          "hole": a.noise(16, (22, 20, 20), 0.1, 202), "water": flange((52, 96, 190), 225), "steam": flange((226, 226, 230), 226)},
            [a.box((0, 0, 0), (4, 8, 16), {"north": "front", "up": "top", "*": "side"}), a.box((12, 0, 0), (16, 8, 16), {"north": "front", "up": "top", "*": "side"}),
             a.box((4, 0, 0), (12, 1, 16), {"north": "front", "*": "side"}), a.box((4, 6, 0), (12, 8, 16), {"north": "front", "up": "top", "*": "side"}),
             a.box((4, 1, 3), (12, 6, 16), {"north": "fire", "*": "side"}, ("north", "south")),
             a.box((1, 8, 2), (15, 15, 14), {"north": "gauge", "up": "top", "*": "tank"}), a.box((2, 8, 1), (14, 15, 15), {"north": "gauge", "up": "top", "*": "tank"}),
             a.box((0, 4.5, 4.5), (16, 11.5, 11.5), {"*": "water"}), a.box((4.5, 4.5, 12), (11.5, 11.5, 16), {"*": "water"}),
             a.box((4.5, 14, 4.5), (11.5, 16, 11.5), "steam")] + chimney(a, 12.4, 12.4, 3, 8, 23.5), 0.55, 1.4)

    # A cylinder on a frame, with a flywheel in front.
    def wheel(turn=0.0):
        img = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                dx, dy = x - 7.5, y - 7.5
                r = math.hypot(dx, dy)
                if r > 7.4:
                    continue
                spoke = min(abs(dx * math.sin(turn + k * math.pi / 2) - dy * math.cos(turn + k * math.pi / 2)) for k in range(2)) < 0.8
                if r < 5.3 and r > 1.9 and not spoke:
                    continue
                lit = -(dx + dy) / (r + 0.01)
                c = (176, 60, 44) if 5.3 <= r else (150, 156, 166)
                img.putpixel((x, y), shade(c, (1.2 if lit > 0.6 else 1 if lit > -0.5 else 0.72) * (0.7 if r > 6.6 else 1)) + (255,))
        return img

    frame = a.panel(dark, 227)
    cylinder = a.noise(16, (120, 128, 138), 0.04, 228)
    for y in range(16):
        f = {3: 0.8, 4: 1.0, 5: 1.25, 6: 1.32, 7: 1.15}.get(y, 0.92 if y < 11 else 0.7)
        for x in range(16):
            cylinder.putpixel((x, y), shade(cylinder.getpixel((x, y)), f * (0.62 if x % 5 == 4 else 1)) + (255,))
    machine(a, "steam_engine", {"frame": frame, "cylinder": cylinder, "steam": flange((226, 226, 230), 229), "wheel": (wheel(), [wheel(i / FRAMES * math.pi / 2) for i in range(FRAMES)]),
                                "brass": a.noise(16, b, 0.06, 230)},
            [a.box((0, 0, 0), (16, 3, 16), "frame"), a.box((3, 3, 4), (13, 13, 15), "cylinder"), a.box((2, 4, 4), (14, 12, 15), "cylinder"),
             a.box((2.5, 2.5, 5), (13.5, 13.5, 6.2), "brass"), a.box((2.5, 2.5, 12), (13.5, 13.5, 13.2), "brass"),
             a.box((0, 4.5, 4.5), (16, 11.5, 11.5), "steam", ("east", "west", "up", "down", "north", "south")), a.box((4.5, 0, 4.5), (11.5, 16, 11.5), "steam"),
             a.box((4.5, 4.5, 8), (11.5, 11.5, 16), "steam"), a.box((6.8, 6.8, 0), (9.2, 9.2, 4), "brass"),
             a.box((0, 0, 1), (16, 16, 2.4), "wheel", ("north", "south")),
             a.box((0, 3, 0.4), (2, 11, 3), "frame"), a.box((14, 3, 0.4), (16, 11, 3), "frame")])


def lab(a):
    shade = a.shade
    white = (196, 202, 208)

    def front(lit):
        img = a.panel(white, 38)
        d = ImageDraw.Draw(img)
        d.rectangle((2, 9, 13, 13), (26, 34, 44), (112, 118, 128))
        line = (96, 224, 206) if lit else (52, 78, 84)
        for x, y in enumerate((12, 11, 12, 10, 11, 10, 11, 12, 10, 11)):
            img.putpixel((3 + x, y), line + (255,))
        return a.lamp(img, 12, 14, lit)

    side = a.panel(white, 40)
    d = ImageDraw.Draw(side)
    d.line([(1, 11), (14, 11)], shade(white, 0.6))
    d.line([(1, 12), (14, 12)], (84, 142, 178))
    for x in (4, 6, 8, 10):
        d.line([(x, 14), (x + 1, 14)], shade(white, 0.55))
    top = a.panel(shade(white, 0.9), 39)
    ImageDraw.Draw(top).rectangle((2, 2, 13, 13), (62, 72, 84), (112, 118, 128))
    glass = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(glass)
    d.rectangle((2, 0, 13, 15), None, (214, 232, 240))
    for i in range(3):
        glass.putpixel((5 + i, 4 - i + 1), (236, 248, 252, 255))
        glass.putpixel((9 + i, 6 - i), (236, 248, 252, 255))
    textures = {"side": side, "front": (front(False), front(True)), "top": top, "glass": glass, "steel": a.noise(16, (120, 128, 138), 0.05, 231)}
    elements = [a.box((0, 0, 0), (16, 8, 16), {"north": "front", "up": "top", "*": "side"}),
                a.box((2, 8, 2), (14, 15, 14), "glass", ("north", "south", "east", "west", "up")), a.box((7.3, 8, 7.3), (8.7, 14, 8.7), "steel"), a.box((5, 13, 7.3), (11, 13.8, 8.7), "steel")]
    # A flask in each colour of science, and what drips into it.
    for key, c, x, z in (("red", (206, 58, 50), 2.9, 3.2), ("green", (70, 184, 84), 6.7, 3.2), ("blue", (62, 132, 226), 10.5, 3.2),
                         ("purple", (156, 70, 200), 4.2, 9.8), ("yellow", (232, 190, 52), 9.2, 9.8)):
        textures[key] = (a.noise(16, shade(c, 0.55), 0.06, 232), a.noise(16, shade(c, 1.15), 0.06, 232))
        elements += [a.box((x, 8, z), (x + 2.6, 10.5, z + 2.6), key), a.box((x + 0.8, 10.5, z + 0.8), (x + 1.8, 12.2, z + 1.8), "steel")]
    machine(a, "lab", textures, elements)


def poles(a):
    """Poles reach into the block above, so that wires hang over the heads of players."""
    a.save(a.noise(16, (188, 214, 206), 0.05, 168), "block/insulator")

    def pole(name, color, seed, elements, scale, down):
        img = a.noise(16, color, 0.07, seed)
        d = ImageDraw.Draw(img)
        for x in range(16):
            for y in range(16):
                if (x * 7 + y // 5) % 5 == 0:
                    d.point((x, y), a.shade(img.getpixel((x, y)), 0.82))
        a.save(img, f"block/{name}")
        a.model(f"block/{name}", {"pole": name, "tip": "insulator"}, elements)
        a.variants(name, {"": name})
        a.item_model(name, name, display={"gui": {"rotation": [30, 225, 0], "translation": [0, -down, 0], "scale": [scale] * 3},
                                          "ground": {"translation": [0, 2, 0], "scale": [0.2] * 3}, "fixed": {"translation": [0, -3, 0], "scale": [0.4] * 3}})

    def arm(y, half, thick=1.5):
        tips = [a.box((x, y + thick, 7.4), (x + 1.2, y + thick + 1.6, 8.6), "tip") for x in (8 - half, 6.8 + half)]
        return [a.box((8 - half, y, 7.2), (8 + half, y + thick, 8.8), "pole"), *tips]

    brace = [a.box((9, 20.2, 7.6), (10, 25.5, 8.4), "pole", rotation={"origin": [9, 20.2, 8], "axis": "z", "angle": -45}),
             a.box((6, 20.2, 7.6), (7, 25.5, 8.4), "pole", rotation={"origin": [7, 20.2, 8], "axis": "z", "angle": 45})]
    pole("small_pole", (128, 92, 56), 29, [a.box((7, 0, 7), (9, 16, 9), "pole"), a.box((7, 16, 7), (9, 28.2, 9), "pole"), *arm(24, 5.5), *brace,
                                           a.box((7.4, 28.2, 7.4), (8.6, 29, 8.6), "tip")], 0.4, 4)
    pole("medium_pole", (134, 140, 150), 29, [a.box((6.8, 0, 6.8), (9.2, 16, 9.2), "pole"), a.box((7, 16, 7), (9, 28.2, 9), "pole"), a.box((5.5, 0, 5.5), (10.5, 1.5, 10.5), "pole"),
                                              *arm(24.4, 7), *arm(19, 5), a.box((7.4, 28.2, 7.4), (8.6, 29, 8.6), "tip")], 0.4, 4)
    # A mast of four struts that carries the longest wires.
    mast = [a.box((x, 0, z), (x + 1.5, 16, z + 1.5), "pole") for x in (3.5, 11) for z in (3.5, 11)]
    mast += [a.box((x, 16, z), (x + 1.2, 28, z + 1.2), "pole") for x in (5, 9.8) for z in (5, 9.8)]
    mast += [a.box((3.5, y, 3.5), (12.5, y + 1, 12.5), "pole") for y in (0, 7.5, 15.2)]
    mast += [a.box((5, y, 5), (11, y + 0.8, 11), "pole") for y in (19.5, 23.5, 27.4)]
    mast += [a.box((-3, 25, 7.2), (19, 26.2, 8.8), "pole"), a.box((-1, 20.4, 7.2), (17, 21.6, 8.8), "pole"), a.box((7.3, 28, 7.3), (8.7, 30.9, 8.7), "tip")]
    mast += [a.box((x, y - 2.2, 7.3), (x + 1.4, y, 8.7), "tip") for x, y in ((-2.8, 25), (17.4, 25), (-0.8, 20.4), (15.4, 20.4))]
    pole("big_pole", (146, 152, 162), 167, mast, 0.36, 4)


def write_all(a):
    for step in (furnaces, drills, assemblers, steam, lab, poles):
        step(a)
