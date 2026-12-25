"""The part of assets.py that shapes the enemies: biting ones, spitting ones, worms and what their nests look like.

A shape is a tree of boxes. It is written to a file that the game reads, and its picture is painted from the same list,
so that both always fit together. Lengths are in sixteenths of a block, y points down and the ground is at 24.
The functions get assets.py as `a`, because it cannot be imported from here.
"""
import math
import random

from PIL import Image

DETAIL = 2  # texels for each sixteenth of a block

# The horn is nearly black for all of them. Only the soft parts and the worn edges have the colour of their size.
SIZES = {"small": ((82, 68, 52), (146, 104, 58)), "medium": ((62, 40, 37), (142, 54, 42)), "big": ((48, 53, 62), (82, 102, 130)), "giant": ((46, 53, 44), (96, 120, 70))}
BONE, MAW, ACID = (164, 146, 114), (58, 14, 16), (154, 178, 44)


class Noise:
    """Soft blotches that never repeat."""

    def __init__(self, seed):
        self.rng = random.Random(seed)
        self.grid = [[self.rng.random() for _ in range(64)] for _ in range(64)]

    def at(self, x, y):
        i, j = math.floor(x), math.floor(y)
        u, v = x - i, y - j
        u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
        g = lambda p, q: self.grid[q % 64][p % 64]
        return (g(i, j) * (1 - u) + g(i + 1, j) * u) * (1 - v) + (g(i, j + 1) * (1 - u) + g(i + 1, j + 1) * u) * v

    def deep(self, x, y):
        return self.at(x, y) * 0.6 + self.at(x * 2.1 + 9, y * 2.1 + 5) * 0.4


def mix(a, b, t):
    t = max(0, min(1, t))
    return tuple(p + (q - p) * t for p, q in zip(a, b))


# How a face is lit before anything else is painted on it.
LIGHT = {"top": 1.0, "north": 0.86, "south": 0.7, "west": 0.8, "east": 0.8, "bottom": 0.42}


def horn(face, x, y, w, h, shell, tint, n, k):
    """A plate of horn: rings of growth, a dull shine along the back, pits, scratches and here and there a worn edge."""
    blot = n.deep(x / 6 + k * 7, y / 6)
    c = mix(mix(shell, (30, 26, 25), 0.35), tint, 0.5 * max(0, blot - 0.55) * 2)
    f = LIGHT[face] * (0.66 + 0.6 * n.deep(x / 2 + k * 3, y / 3 + 20))
    worn = n.at(x / 2.5 + k * 17, y / 2.5 + 3)
    if face == "top":
        f *= 0.8 + 0.5 * math.exp(-((x + 0.5) / w - 0.5) ** 2 / 0.025)
        ring = (y + 2 * n.at(x / 3, k)) % 5
        f *= 0.72 if ring < 1 else 1.1 if ring < 2 else 1
        if (y >= h - 1 or x in (0, w - 1)) and worn > 0.5:
            c, f = mix(c, tint, 0.3), f * 1.25
    elif face != "bottom":
        f *= 1.05 - 0.55 * y / max(1, h - 1)
        if y == 0 and worn > 0.42:
            f *= 1.3
        if y == h - 1 and worn > 0.5:
            c = mix(c, tint, 0.35)
    if n.at(x * 1.7 + k * 11, y * 1.7 + 40) > 0.88:
        f *= 0.5
    if n.at(x * 0.5 + y * 1.6 + k * 5, y * 0.3) > 0.9:
        f *= 1.35
    return c, f


def thorn(face, x, y, w, h, shell, tint, n, k):
    """Pale at the upper end, which is where y starts."""
    up = 1 - y / max(1, h - 1) if face not in ("top", "bottom") else 1 if face == "top" else 0
    return mix(mix(shell, (30, 26, 25), 0.4), mix(BONE, tint, 0.35), up ** 1.5 * 0.8), LIGHT[face] * (0.8 + 0.4 * n.at(x * 1.3 + k, y))


def flesh(face, x, y, w, h, shell, tint, n, k):
    """Wet folded skin between the plates."""
    c = mix(mix((84, 50, 46), tint, 0.22), shell, 0.35)
    fold = math.sin((y if face in ("top", "bottom") else x) * 1.5 + 2.4 * n.at(x / 3, y / 3 + k))
    f = LIGHT[face] * (0.72 + 0.2 * fold + 0.35 * n.deep(x / 2 + k, y / 2))
    if n.at(x * 1.3 + 30, y * 1.3 + k * 9) > 0.9:
        f *= 1.7
    return c, f


def bone(face, x, y, w, h, shell, tint, n, k):
    """Teeth and jaws: dark at the root, pale at the point. The point is to the north."""
    root = {"north": 0, "south": 1, "top": 1 - y / max(1, h - 1), "bottom": y / max(1, h - 1), "east": x / max(1, w - 1), "west": 1 - x / max(1, w - 1)}[face]
    return mix(BONE, mix(shell, (30, 22, 20), 0.4), 1.15 * root), LIGHT[face] * (0.78 + 0.45 * n.deep(x / 1.5 + k, y / 1.5))


def point(face, x, y, w, h, shell, tint, n, k):
    """The outer end of a tooth or a jaw."""
    return mix(BONE, (192, 176, 144), n.at(x / 2, y / 2 + k)), LIGHT[face] * (0.8 + 0.4 * n.deep(x / 1.5 + k, y / 1.5))


def limb(face, x, y, w, h, shell, tint, n, k):
    """A leg joint. Legs lie along x, so the bands go across that way."""
    along = x / max(1, w - 1) if face != "west" and face != "east" else 0.5
    c = mix(mix(shell, (24, 20, 20), 0.35), tint, 0.18 if 0.1 < along < 0.2 or 0.8 < along < 0.9 else 0)
    return c, LIGHT[face] * (0.8 + 0.45 * n.deep(x / 2 + k * 5, y / 2)) * (1.25 if y == 0 and face != "bottom" else 1) * (0.7 if along > 0.92 or along < 0.06 else 1)


def claw(face, x, y, w, h, shell, tint, n, k):
    """The lower end of a leg, black at the tip."""
    along = x / max(1, w - 1) if face not in ("west", "east") else 0.5
    return mix(mix(shell, (24, 20, 20), 0.35), (14, 12, 12), along * 1.1), LIGHT[face] * (0.85 + 0.4 * n.deep(x / 2 + k * 5, y / 2)) * (1.2 if y == 0 and face != "bottom" else 1)


def maw(face, x, y, w, h, shell, tint, n, k):
    return mix(MAW, (120, 42, 40), n.deep(x / 2, y / 2) * 0.6), LIGHT[face] * 0.8


def sac(face, x, y, w, h, shell, tint, n, k):
    """Thin skin full of acid, with dark veins and the acid shining through between them."""
    vein = abs(n.at(x / 4 + k * 3, y / 4) - 0.5) < 0.055 or abs(n.at(x / 5 + 30, y / 5 + k) - 0.5) < 0.04
    c = mix(mix(shell, (86, 74, 48), 0.6), ACID, 0.75 * max(0, n.deep(x / 4.5 + 13, y / 4.5 + k) - 0.42) * 2)
    low = 1 if face in ("top", "bottom") else 0.8 + 0.45 * y / max(1, h - 1)
    return (mix(c, (34, 26, 24), 0.75) if vein else c), LIGHT[face] * low * (0.85 + 0.3 * n.at(x / 1.5, y / 1.5))


def skin(face, x, y, w, h, shell, tint, n, k):
    """The body of a worm: thick rings with dirt in the folds."""
    c = mix(mix(shell, (112, 84, 74), 0.5), tint, 0.22 * n.deep(x / 6 + k, y / 6))
    ring = y % 6
    f = LIGHT[face] * (0.8 + 0.4 * n.deep(x / 2.5 + k * 3, y / 2.5)) * (1.18 if ring == 0 else 0.55 if ring == 5 else 0.8 if ring == 4 else 1)
    return c, f


def earth(face, x, y, w, h, shell, tint, n, k):
    return mix((52, 40, 33), (96, 78, 62), n.deep(x / 1.7 + k * 4, y / 1.7 + 11)), LIGHT[face] * (0.6 + 0.7 * n.at(x * 0.9 + k, y * 0.9))


class Shape:
    def __init__(self):
        self.parts, self.boxes = [], []

    def part(self, name, parent, pivot, turn=(0, 0, 0), *boxes):
        """boxes are (from, size, style), maybe followed by eyes: spots (x, y, w, h) in texels on the north side."""
        made = []
        for b in boxes:
            at, size, style, *eyes = b
            made.append({"from": list(at), "size": list(size), "style": style, "eyes": eyes[0] if eyes else []})
        self.boxes += made
        self.parts.append({"name": name, "parent": parent, "pivot": list(pivot), "turn": [round(math.radians(t), 4) for t in turn], "boxes": made})

    def pack(self, width=128):
        """Gives each box its place in the picture, the tallest first."""
        x = y = row = 0
        for b in sorted(self.boxes, key=lambda b: -(b["size"][1] + b["size"][2])):
            w, h, l = b["size"]
            bw, bh = math.ceil(2 * w + 2 * l), math.ceil(h + l)
            if x + bw > width:
                x, y, row = 0, y + row, 0
            b["uv"] = [x, y]
            x, row = x + bw, max(row, bh)
        self.size = (width, 1 << math.ceil(math.log2(y + row)))

    def write(self, a, name):
        self.pack()
        a.write(a.ASSETS / f"shapes/{name}.json", {"width": self.size[0], "height": self.size[1], "parts": [
            {**p, "boxes": [{"from": b["from"], "size": b["size"], "uv": b["uv"]} for b in p["boxes"]]} for p in self.parts]})

    def paint(self, shell, tint, seed):
        """The picture, and another one with only what glows in the dark."""
        img, glow = (Image.new("RGBA", (self.size[0] * DETAIL, self.size[1] * DETAIL)) for _ in range(2))
        n = Noise(seed)
        for k, b in enumerate(self.boxes):
            w, h, l = (round(v * DETAIL) for v in b["size"])
            u, v = (c * DETAIL for c in b["uv"])
            for face, x0, y0, fw, fh in (("top", u + l, v, w, l), ("bottom", u + l + w, v, w, l), ("west", u, v + l, l, h), ("north", u + l, v + l, w, h),
                                         ("east", u + l + w, v + l, l, h), ("south", u + 2 * l + w, v + l, w, h)):
                for y in range(fh):
                    for x in range(fw):
                        c, f = b["style"](face, x, y, fw, fh, shell, tint, n, k)
                        img.putpixel((x0 + x, y0 + y), tuple(max(0, min(255, round(p * f))) for p in c) + (255,))
                if face == "north":
                    for ex, ey, ew, eh in b["eyes"]:
                        for y in range(eh):
                            for x in range(ew):
                                lit = 1 if y == 0 else 0.7
                                img.putpixel((x0 + ex + x, y0 + ey + y), tuple(round(p * lit) for p in (214, 74, 24)) + (255,))
                                glow.putpixel((x0 + ex + x, y0 + ey + y), tuple(round(p * lit) for p in (196, 52, 12)) + (255,))
        return img, glow


def legs(s, hip, z, spread, thick, femur, tibia, lift=34, bend=104):
    """Three pairs of legs with a knee above the back. Those with an even number are on the left, which is +x."""
    def out(side, start, length, t, dy=0.0):
        return (start if side > 0 else -start - length, dy - t / 2, -t / 2), (length, t, t)

    for i in range(6):
        side, pair = (1 if i % 2 == 0 else -1), i // 2
        t = thick + (0.5 if pair == 0 else 0)
        f, g = femur * (0.94, 0.9, 1.08)[pair], tibia * (0.95, 0.92, 1.08)[pair]
        s.part(f"leg{i}", "body", (side * hip[0], hip[1], z[pair]), (0, side * spread[pair], -side * lift), (*out(side, 0, f, t), limb), (*out(side, f * 0.35, f * 0.5, t + 0.5, -0.2), limb))
        s.part(f"shin{i}", f"leg{i}", (side * (f - 0.3), 0, 0), (0, 0, side * bend), (*out(side, -0.5, g * 0.55, t - 0.5), limb), (*out(side, g * 0.5, g * 0.5, t - 1), claw))


def skitter():
    """Low and long, humped at the shoulders, with plates that slide over each other, a wide head and two hooked jaws."""
    s = Shape()
    s.part("body", None, (0, 16.5, 0), (0, 0, 0), ((-3.5, -2.5, -5), (7, 5, 9), flesh))
    s.part("shield", "body", (0, -2, 3), (14, 0, 0), ((-5, -3, -8), (10, 4.5, 8.5), horn), ((-3.5, -4.5, -6.5), (7, 2, 6), horn), ((-2, -5.5, -5), (4, 1.5, 4), horn))
    s.part("back", "body", (0, -2, 1), (-6, 0, 0), ((-4.5, -2.5, 0), (9, 3.5, 5.5), horn), ((-2.5, -3.2, 0.5), (5, 1, 4.5), horn))
    s.part("tail", "body", (0, -0.5, 4), (-7, 0, 0), ((-3, -2, 0), (6, 4.5, 6), flesh), ((-4, -2.8, 0.5), (8, 3, 5), horn))
    s.part("end", "tail", (0, -1, 5), (-14, 0, 0), ((-2.5, -1.2, 0), (5, 3, 4), horn), ((-1.5, -0.7, 3.5), (3, 2, 2.5), horn))
    # Thorns along the ridge, leaning back.
    for i, (parent, x, y, z, size) in enumerate((("shield", 0, -5, -3.5, 4), ("shield", 2.6, -4, -2.5, 3), ("shield", -2.6, -4, -2.5, 3), ("back", 0, -3, 4, 3.5), ("back", 3, -2, 3.5, 2.5),
                                                 ("back", -3, -2, 3.5, 2.5), ("tail", 0, -2.5, 4.5, 2.5))):
        s.part(f"thorn{i}", parent, (x, y, z), (-56, 0, 7 * x), ((-0.75, -size / 2, -0.75), (1.5, size / 2 + 0.5, 1.5), horn), ((-0.5, -size, -0.5), (1, size / 2 + 0.2, 1), thorn))
    s.part("neck", "body", (0, 0, -4.5), (16, 0, 0), ((-2.5, -2, -2), (5, 4, 3), flesh))
    s.part("head", "neck", (0, 0.2, -1.5), (0, 0, 0), ((-3.5, -2, -5), (7, 3.5, 5.5), horn, [(1, 3, 2, 1), (11, 3, 2, 1), (4, 4, 1, 1), (9, 4, 1, 1)]), ((-4, -3, -3.5), (8, 1.5, 4), horn),
           ((-2.5, -2.6, -5.4), (5, 1, 3), horn), ((-2, 1.2, -4), (4, 1, 4), maw))
    for side, name in ((1, "left"), (-1, "right")):
        s.part(f"{name}_jaw", "head", (side * 2.8, 0.8, -4), (8, -side * 30, 0), ((-1.25, -1.25, -4), (2.5, 2.5, 4.5), horn))
        s.part(f"{name}_hook", f"{name}_jaw", (side * 0.3, 0.1, -3.5), (4, side * 50, 0), ((-1.1, -0.9, -3.5), (2.2, 1.8, 4), bone), ((-0.7, -0.6, -6.5), (1.2, 1.2, 3.5), point))
        s.part(f"{name}_fang", "head", (side * 1.2, 1.6, -4.4), (-16, 0, side * 10), ((-0.5, -0.2, -0.5), (1, 2.5, 1), bone))
    legs(s, (3, 0), (-3.6, 0, 3.2), (30, 2, -32), 2, 7, 11.5)
    return s


def spitter():
    """It holds its head low between the front legs and carries a heavy sac high behind. The mouth is a snout that opens in four."""
    s = Shape()
    s.part("body", None, (0, 15.5, 0), (9, 0, 0), ((-2.5, -2, -4.5), (5, 4, 8.5), flesh))
    s.part("shield", "body", (0, -1.2, 1.5), (8, 0, 0), ((-4, -2.2, -6.5), (8, 3, 7), horn), ((-2.5, -3.4, -5.5), (5, 1.6, 5), horn))
    s.part("tail", "body", (0, -0.5, 2.5), (30, 0, 0), ((-3.5, -4, 0), (7, 6.5, 7), sac), ((-4.2, -2.5, 1.5), (8.5, 4.5, 4), sac), ((-2.5, -4.8, 0), (5, 1.5, 6), horn), ((-1, -5.4, 1), (2, 1, 6), horn))
    s.part("end", "tail", (0, -1.2, 6.5), (-24, 0, 0), ((-2.5, -2.4, 0), (5, 4.5, 3.5), sac), ((-1.5, -3, 0), (3, 1.2, 4.5), horn))
    for i, (parent, x, y, z, size) in enumerate((("shield", 0, -3, -2, 3), ("tail", 0, -5, 5.5, 3), ("end", 0, -2.5, 3.5, 2.5))):
        s.part(f"thorn{i}", parent, (x, y, z), (-60, 0, 0), ((-0.5, -size, -0.5), (1, size + 0.5, 1), thorn))
    s.part("neck", "body", (0, 0, -4), (22, 0, 0), ((-2, -1.75, -4), (4, 3.5, 5), flesh), ((-2.5, -2.6, -3.5), (5, 1.5, 4), horn))
    s.part("head", "neck", (0, 0.2, -3.6), (-12, 0, 0), ((-2.5, -2, -4), (5, 3.5, 5), horn, [(1, 2, 1, 1), (8, 2, 1, 1), (2, 4, 1, 1), (7, 4, 1, 1)]), ((-3, -2.8, -2.5), (6, 1.5, 4), horn))
    s.part("snout", "head", (0, 0, -3.8), (6, 0, 0), ((-1.5, -1.25, -3), (3, 2.5, 3.5), flesh), ((-1, -0.75, -3.2), (2, 1.5, 1), maw))
    for i in range(4):
        side, up = (1 if i % 2 == 0 else -1), (-1 if i < 2 else 1)
        s.part(f"lip{i}", "snout", (side * 1.1, up * 0.8, -2.6), (-up * 16, -side * 16, 0), ((-0.6, -0.5, -3.5), (1.2, 1, 4), bone))
    legs(s, (2.2, 0.5), (-3.2, 0, 2.8), (34, 4, -30), 1.5, 7.5, 12, 36, 106)
    return s


def worm():
    """Rings with plates and thorns on the back, bent like an S, and a throat behind four jaws."""
    s = Shape()
    s.part("mound", None, (0, 24, 0), (0, 0, 0), ((-7.5, -1, -6), (15, 1.5, 12), earth), ((-6, -1.3, -7.5), (11, 1.5, 15), earth), ((-5.5, -2.4, -6), (12, 2, 10), earth), ((-6.5, -2, -4), (10, 2, 10), earth), ((-3, -3.4, -5.5), (8, 2, 8), earth))
    s.part("low", None, (0, 24, 1), (-22, 0, 0), ((-4.5, -9, -4.5), (9, 10, 9), skin), ((-4, -9.5, 2.6), (8, 9, 2.5), horn), ((-2.5, -9, 4), (5, 7, 2), horn))
    s.part("middle", "low", (0, -8.5, 0), (8, 0, 0), ((-4, -8, -4), (8, 9, 8), skin), ((-3.5, -8.5, 2.2), (7, 8, 2.5), horn), ((-2, -8, 3.6), (4, 6.5, 2), horn))
    s.part("high", "middle", (0, -7.5, 0), (34, 0, 0), ((-3.75, -7, -3.75), (7.5, 8, 7.5), skin), ((-3.5, -7.5, 2), (7, 7.5, 2.5), horn), ((-2, -7, 3.4), (4, 6, 2), horn))
    for i, (parent, y, z, size) in enumerate((("low", -6.5, 5, 6), ("middle", -5.5, 4.6, 6), ("high", -4.5, 4.4, 5))):
        for side in (1, -1):
            s.part(f"thorn{i * 2 + (side < 0)}", parent, (side * 2.8, y, z - 1), (-62, 0, side * 26), ((-0.75, -size / 2, -0.75), (1.5, size / 2 + 0.5, 1.5), horn), ((-0.5, -size, -0.5), (1, size / 2 + 0.2, 1), thorn))
    s.part("head", "high", (0, -6.5, 0), (-20, 0, 0), ((-4, -4, -3), (8, 7.5, 7), skin), ((-4.5, -4.8, -2.5), (9, 2.5, 6.5), horn), ((-3.25, -3.2, -3.4), (6.5, 6, 1), maw))
    # Each jaw is a plate with teeth on the inner side. They fold back like a flower.
    for i in range(4):
        side, up = (1 if i % 2 == 0 else -1), (-1 if i < 2 else 1)
        s.part(f"jaw{i}", "head", (side * 2.4, up * 2.2 - 0.3, -2.5), (-up * 34, -side * 34, 0), ((-2, -1.75, -5), (4, 3.5, 5.5), horn), ((-1.5 - side * 0.7, -1.3 - up * 0.7, -4.6), (3, 2.5, 4.5), maw))
        s.part(f"tooth{i}", f"jaw{i}", (0, 0, -4.4), (up * 26, side * 26, 0), ((-1, -1, -2.5), (2, 2, 3), horn), ((-0.6, -0.6, -5), (1.2, 1.2, 3), point))
        for j in (0, 1):
            s.part(f"spike{i * 2 + j}", f"jaw{i}", (-side * 1.6, -up * 1.2, -1.6 - j * 2), (0, 0, 0), ((-1.5 if side > 0 else 0, -0.4, -0.4), (1.5, 0.8, 0.8), point))
    return s


SHAPES = {"skitter": skitter, "spitter": spitter, "worm": worm}


def nests(a):
    """Hardened slime over earth and bones, lit from above so that it looks lumpy, and a heart in which something moves."""
    n, size, frames = Noise(300), 32, 16

    def round_noise(x, y, cells, k):
        """Blotches that go on at the opposite edge of the picture. `cells` of them fit across it."""
        x, y = x / size * cells, y / size * cells
        i, j = math.floor(x), math.floor(y)
        u, v = x - i, y - j
        u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
        g = lambda p, q: n.grid[(q % cells + k * 7) % 64][(p % cells + k * 13) % 64]
        return (g(i, j) * (1 - u) + g(i + 1, j) * u) * (1 - v) + (g(i, j + 1) * (1 - u) + g(i + 1, j + 1) * u) * v

    def relief(k, pits):
        """Heights: swollen lumps, strands between them, and pits with ragged edges."""
        def at(x, y):
            lumps = 0.6 * round_noise(x, y, 4, k) + 0.3 * round_noise(x, y, 8, k + 1) + 0.12 * round_noise(x, y, 16, k + 2)
            strand = max(0, 1 - abs(round_noise(x, y + 3, 4, k + 3) - 0.5) / 0.07) * 0.22
            h = lumps + strand
            for px, py, r in pits:
                d = math.hypot((x - px + 16) % 32 - 16, ((y - py + 16) % 32 - 16) * 1.15) + 2.4 * (round_noise(x, y, 8, k + 4) - 0.5)
                h = min(h, -0.6) if d < r else h + 0.3 * max(0, 1 - (d - r) / 2.5)
            return h
        return [[at(x, y) for x in range(size)] for y in range(size)]

    def crust(k, pits):
        h, img = relief(k, pits), Image.new("RGBA", (size, size))
        for y in range(size):
            for x in range(size):
                here = h[y][x]
                if here <= -0.5:
                    img.putpixel((x, y), a.shade((20, 12, 12), 0.7 + 0.5 * n.at(x, y)) + (255,))
                    continue
                slope = (here - h[y - 1][x]) + 0.6 * (here - h[y][x - 1])
                c = mix((48, 35, 34), (120, 88, 70), here * 1.15 - 0.12)
                c = mix(c, (96, 44, 38), 0.55 * max(0, round_noise(x, y, 4, k + 5) - 0.55) * 2)
                img.putpixel((x, y), a.shade(c, max(0.35, min(1.6, 0.92 + 1.7 * max(-0.35, min(0.4, slope)) + 0.18 * (n.at(x * 1.7 + k * 9, y * 1.7) - 0.5)))) + (255,))
        return img

    a.save(crust(0, [(9, 11, 3.6), (25, 24, 2.4)]), "block/nest_crust")
    a.save(crust(8, [(22, 9, 2.6)]), "block/nest_crust_2")
    # Thin skin over a hole. Light comes from inside and goes away again, and a curled shape shows in front of it.
    rim, strip = crust(16, []), Image.new("RGBA", (size, size * frames))
    for t in range(frames):
        img, turn = rim.copy(), t / frames * 2 * math.pi
        beat = 0.5 + 0.5 * math.sin(turn)
        body = [(16 + 5.2 * math.cos(q + 0.12 * math.sin(turn)), 16.5 + 4.6 * math.sin(q + 0.12 * math.sin(turn)), 3.1 - 0.28 * i) for i, q in enumerate(0.4 + 0.62 * j for j in range(7))]
        for y in range(size):
            for x in range(size):
                angle, r = math.atan2(y - 15.5, x - 15.5), math.hypot(x - 15.5, y - 15.5)
                edge = 10.8 + 3.6 * (n.at(20 + 2.2 * math.cos(angle), 20 + 2.2 * math.sin(angle)) - 0.5) * 2
                if r > edge + 1.5:
                    continue
                if r > edge:
                    img.putpixel((x, y), a.shade((34, 20, 20), 0.8 if y < 16 else 1.2) + (255,))
                    continue
                deep = 1 - r / edge
                strand = n.at(angle * 3.2 + 30, r / 5 + 3) * 0.6 + n.at(angle * 7 + 11, r / 7) * 0.4
                c = mix((58, 24, 20), (176, 74, 26), deep * 1.1 * (0.62 + 0.38 * beat) + 0.1)
                c = mix(c, (232, 160, 70), max(0, deep - 0.45) * (0.5 + 0.7 * beat))
                if any(math.hypot(x - bx, y - by) < br for bx, by, br in body):
                    c = mix(c, (44, 16, 16), 0.62)
                c = mix(c, (30, 13, 14), 0.75 * max(0, min(1, (strand - 0.55) * 7)) * (1 - 0.4 * deep))
                img.putpixel((x, y), tuple(round(v) for v in c) + (255,))
        strip.paste(img, (0, size * t))
    a.save(strip, "block/nest")
    a.write(a.ASSETS / "textures/block/nest.png.mcmeta", {"animation": {"frametime": 3, "interpolate": True}})
    a.write(a.ASSETS / "models/block/nest.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"{a.ID}:block/nest"}})
    a.write(a.ASSETS / "blockstates/nest.json", {"variants": {"": a.ref("nest")}})
    # Some of the crust has crooked spikes on top. Inside of a nest they are hidden by the next block.
    cube = a.box((0, 0, 0), (16, 16, 16), "crust")
    lean = lambda x, z, axis, angle: {"rotation": {"origin": [x, 16, z], "axis": axis, "angle": angle}}
    spikes = [a.box((3, 15, 4), (6, 22, 7), "crust", **lean(4.5, 5.5, "z", 22.5)), a.box((3.8, 21, 4.8), (5.2, 27, 6.2), "crust", **lean(4.5, 5.5, "z", 22.5)),
              a.box((9, 15, 9), (12, 20, 12), "crust", **lean(10.5, 10.5, "x", 22.5)), a.box((9.8, 19, 9.8), (11.2, 24, 11.2), "crust", **lean(10.5, 10.5, "x", 22.5))]
    a.model("block/nest_crust", {"crust": "nest_crust"}, [cube])
    a.model("block/nest_crust_2", {"crust": "nest_crust_2"}, [cube])
    a.model("block/nest_crust_spikes", {"crust": "nest_crust_2"}, [cube, *spikes])
    a.write(a.ASSETS / "blockstates/nest_crust.json", {"variants": {"": [a.ref(m, y) | {"weight": w} for m, w in (("nest_crust", 4), ("nest_crust_2", 3), ("nest_crust_spikes", 2)) for y in a.TURN.values()]}})
    for name in ("nest", "nest_crust"):
        a.item_model(name, name)


def write_all(a):
    for i, (kind, shape) in enumerate(SHAPES.items()):
        s = shape()
        s.write(a, kind)
        for j, (size, (shell, tint)) in enumerate(SIZES.items()):
            img, glow = s.paint(shell, tint, 310 + i * 10 + j)
            a.save(img, f"entity/{size}_{kind}")
        if kind != "worm":
            a.save(glow, f"entity/{kind}_eyes")
    nests(a)
