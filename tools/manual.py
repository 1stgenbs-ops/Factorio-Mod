"""The Ferroworks Field Manual: its item, icon, recipe and illustrated diagram pages, and the redrawn void crystals.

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


# ---- Diagram pages ----

from PIL import ImageFont

W, H = 180, 104
FONT = "/usr/share/fonts/truetype/sand-box/google/Pixelify Sans/PixelifySans-VariableFont_wght.ttf"
BG = (22, 26, 32)
GRID = (30, 35, 42)
INK = (236, 239, 242)
DIM = (150, 160, 170)
STEEL = (112, 122, 136)
STEEL_D = (62, 68, 80)
STEEL_L = (170, 180, 192)
DARKSTEEL = (48, 53, 62)
WATER = (52, 140, 232)
STEAM = (206, 238, 248)
USED = (140, 170, 184)
HEAT = (242, 136, 38)
POWER = (246, 212, 62)
VOID = (190, 100, 244)
INPUT = (70, 190, 96)
OUTPUT = (226, 76, 64)
CTRL = (240, 184, 52)
HAZARD = (232, 184, 36)
ORE = {"iron": (206, 160, 134), "copper": (226, 128, 70), "coal": (40, 40, 44)}


def font(size=10):
    return ImageFont.truetype(FONT, size)


class Page:
    def __init__(self):
        self.img = Image.new("RGBA", (W, H), BG + (255,))
        self.d = ImageDraw.Draw(self.img)
        self.d.fontmode = "1"
        for x in range(0, W, 8):
            self.d.line([(x, 0), (x, H)], GRID)
        for y in range(0, H, 8):
            self.d.line([(0, y), (W, y)], GRID)
        self.d.rectangle((0, 0, W - 1, H - 1), outline=(70, 78, 90))

    def text(self, x, y, s, c=INK, size=10, anchor="la"):
        self.d.text((x, y), s, font=font(size), fill=c, anchor=anchor)

    def block(self, x, y, w, h, c, edge=None):
        """A crisp block with a lit top-left and a shaded bottom-right."""
        self.d.rectangle((x, y, x + w - 1, y + h - 1), fill=c)
        light = tuple(min(255, int(v * 1.3)) for v in c)
        dark = tuple(int(v * 0.62) for v in c)
        self.d.line([(x, y), (x + w - 2, y)], light)
        self.d.line([(x, y), (x, y + h - 2)], light)
        self.d.line([(x + w - 1, y), (x + w - 1, y + h - 1)], dark)
        self.d.line([(x, y + h - 1), (x + w - 1, y + h - 1)], dark)
        if edge:
            self.d.rectangle((x, y, x + w - 1, y + h - 1), outline=edge)

    def arrow(self, x1, y1, x2, y2, c=INK, head=3):
        self.d.line([(x1, y1), (x2, y2)], c, 1)
        if x2 > x1:
            self.d.polygon([(x2, y2), (x2 - head, y2 - head + 1), (x2 - head, y2 + head - 1)], c)
        elif x2 < x1:
            self.d.polygon([(x2, y2), (x2 + head, y2 - head + 1), (x2 + head, y2 + head - 1)], c)
        elif y2 > y1:
            self.d.polygon([(x2, y2), (x2 - head + 1, y2 - head), (x2 + head - 1, y2 - head)], c)
        else:
            self.d.polygon([(x2, y2), (x2 - head + 1, y2 + head), (x2 + head - 1, y2 + head)], c)

    def pipe(self, pts, c, label=None, at=None):
        self.d.line(pts, tuple(int(v * 0.45) for v in c), 4)
        self.d.line(pts, c, 2)
        if label and at:
            self.text(at[0], at[1], label, c, anchor="ma")

    def belt(self, x, y, w, h=6):
        self.d.rectangle((x, y, x + w - 1, y + h - 1), fill=(58, 60, 66), outline=(30, 31, 35))
        for i in range(x + 2, x + w - 2, 4):
            self.d.line([(i, y + 1), (i + 1, y + h // 2), (i, y + h - 2)], (150, 154, 162))

    def pole(self, x, y, h=18):
        self.d.rectangle((x, y, x + 1, y + h), fill=(120, 86, 52))
        self.d.rectangle((x - 3, y, x + 4, y + 1), fill=(150, 110, 66))
        self.d.point((x - 3, y + 1), POWER)
        self.d.point((x + 4, y + 1), POWER)

    def machine(self, x, y, w, h, c, label=None, top=None):
        self.block(x, y, w, h, c)
        if top:
            top(self, x, y, w, h)
        if label:
            self.text(x + w // 2, y + h + 2, label, INK, anchor="ma")


def _drill(p, x, y, w, h):
    p.d.rectangle((x + w // 2 - 1, y + 3, x + w // 2 + 1, y + h - 3), fill=(60, 64, 72))
    p.d.polygon([(x + w // 2 - 3, y + h - 6), (x + w // 2 + 3, y + h - 6), (x + w // 2, y + h - 2)], (200, 204, 210))
    p.d.rectangle((x + 2, y + 2, x + 4, y + 4), fill=(230, 120, 40))


def _furnace(p, x, y, w, h):
    p.d.rectangle((x + 3, y + h - 7, x + w - 4, y + h - 3), fill=(30, 22, 20))
    p.d.rectangle((x + 4, y + h - 6, x + w - 5, y + h - 4), fill=(246, 150, 40))
    p.d.rectangle((x + w // 2 - 1, y + h - 6, x + w // 2, y + h - 5), fill=(255, 230, 120))


def _assembler(p, x, y, w, h):
    p.d.rectangle((x + 2, y + 2, x + w - 3, y + 4), fill=(60, 140, 210))
    p.d.rectangle((x + w // 2 - 1, y + 4, x + w // 2 + 1, y + h - 6), fill=(190, 196, 204))
    p.d.rectangle((x + w // 2 - 3, y + h - 6, x + w // 2 + 3, y + h - 4), fill=(220, 224, 230))


def _gear(d, cx, cy, r, c):
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=c)
    for a in range(0, 360, 45):
        x = cx + math.cos(math.radians(a)) * (r + 1)
        y = cy + math.sin(math.radians(a)) * (r + 1)
        d.rectangle((x - 1, y - 1, x, y), fill=c)
    d.ellipse((cx - 1, cy - 1, cx + 1, cy + 1), fill=(30, 32, 38))


def getting_started():
    p = Page()
    p.text(W // 2, 2, "From ore to parts", HAZARD, anchor="ma")
    y, s = 26, 22
    p.block(4, y + s - 1, 26, 7, (118, 114, 108))
    for ox, oy in ((7, y + s + 1), (14, y + s + 3), (22, y + s + 1)):
        p.d.rectangle((ox, oy, ox + 2, oy + 1), fill=ORE["iron"])
    p.machine(6, y, s, s, (150, 112, 60), None, _drill)
    p.belt(31, y + 9, 20)
    p.d.rectangle((35, y + 7, 37, y + 9), fill=ORE["iron"])
    p.d.rectangle((44, y + 7, 46, y + 9), fill=ORE["iron"])
    p.arrow(51, y + 12, 55, y + 12, DIM)
    p.machine(56, y, s, s, (128, 124, 120), None, _furnace)
    p.belt(79, y + 9, 20)
    p.d.rectangle((83, y + 7, 86, y + 9), fill=(214, 216, 220))
    p.d.rectangle((92, y + 7, 95, y + 9), fill=(214, 216, 220))
    p.arrow(99, y + 12, 103, y + 12, DIM)
    p.machine(104, y, s, s, (70, 96, 140), None, _assembler)
    # Power pole feeding the assembler.
    p.pole(150, y - 10, 30)
    p.d.line([(153, y - 9), (126, y + 1)], POWER)
    p.arrow(134, y + 12, 128, y + 12, POWER)
    ly = y + s + 9
    for cx, label in ((17, "Drill"), (67, "Furnace"), (115, "Assembler"), (151, "Pole")):
        p.text(cx, ly, label, POWER if label == "Pole" else INK, anchor="ma")
    p.d.line([(6, 80), (W - 7, 80)], (60, 66, 76))
    p.text(W // 2, 82, "Belts carry items between machines.", DIM, anchor="ma")
    p.text(W // 2, 92, "Poles power electric machines nearby.", POWER, anchor="ma")
    return p.img


def _shell(p, x, y, n, m, cell, kind):
    """Front of a multiblock: n wide, m tall. kind picks the controller spot."""
    for j in range(m):
        for i in range(n):
            edge = i in (0, n - 1) or j in (0, m - 1)
            p.block(x + i * cell, y + j * cell, cell, cell, STEEL_D if edge else STEEL)
    if kind == "joined":
        cx, cy = x + (n - 1) * cell, y + (m - 1) * cell
    else:
        cx, cy = x + (n // 2) * cell, y + (m - 1) * cell
    p.block(cx, cy, cell, cell, CTRL)
    p.d.rectangle((cx + 2, cy + 2, cx + cell - 3, cy + cell - 3), outline=(90, 60, 10))


def multiblocks():
    p = Page()
    p.text(W // 2, 2, "Big machines form by themselves", HAZARD, anchor="ma")
    c = 8
    _shell(p, 8, 42, 2, 2, c, "joined")
    p.text(16, 60, "2x2x2", INK, anchor="ma")
    _shell(p, 38, 34, 3, 3, c, "hall")
    p.text(50, 60, "3x3x3", INK, anchor="ma")
    x0, y0 = 76, 26
    _shell(p, x0, y0, 5, 4, c, "silo")
    for i in (1, 2, 3):
        p.d.rectangle((x0 + i * c, y0, x0 + (i + 1) * c - 1, y0 + c - 1), fill=(16, 18, 22), outline=(90, 96, 106))
    p.block(x0, y0 + 2 * c, c, c, INPUT)
    p.d.polygon([(x0 + 2, y0 + 2 * c + 3), (x0 + 6, y0 + 2 * c + 3), (x0 + 4, y0 + 2 * c + 6)], (230, 255, 230))
    p.block(x0 + 4 * c, y0 + c, c, c, OUTPUT)
    p.d.polygon([(x0 + 4 * c + 2, y0 + c + 5), (x0 + 4 * c + 6, y0 + c + 5), (x0 + 4 * c + 4, y0 + c + 2)], (255, 230, 230))
    for i in (1, 2, 3):
        gx = x0 + i * c
        p.d.rectangle((gx, y0 - 9, gx + c - 1, y0 - 2), outline=(110, 220, 255))
    p.text(x0 + 20, 60, "5x4x5 Silo", INK, anchor="ma")
    # The Hologram button in the machine window points at the ghost blocks.
    p.block(128, 36, 46, 12, (52, 60, 72), edge=(120, 210, 250))
    p.text(151, 37, "Hologram", (150, 226, 255), anchor="ma")
    p.d.line([(128, 38), (112, 22)], (110, 220, 255))
    p.d.polygon([(108, 18), (113, 21), (110, 24)], (110, 220, 255))
    ly = 76
    for i, (col, name) in enumerate(((STEEL, "Casing"), (CTRL, "Controller"), (INPUT, "Input"), (OUTPUT, "Output"))):
        yy = ly + (i % 2) * 13
        xx = 6 + (i // 2) * 64
        p.block(xx, yy, 8, 8, col)
        p.text(xx + 11, yy - 1, name, INK)
    p.d.rectangle((134, ly + 13, 141, ly + 20), outline=(110, 220, 255))
    p.text(144, ly + 12, "Ghost", (150, 226, 255))
    return p.img


def reactor_core():
    p = Page()
    p.text(W // 2, 2, "Nuclear Reactor: cutaway", HAZARD, anchor="ma")
    x0, y0, c = 26, 15, 9
    n, m = 7, 8
    for j in range(m):
        for i in range(n):
            edge = i in (0, n - 1) or j in (0, m - 1)
            if edge:
                p.block(x0 + i * c, y0 + j * c, c, c, (78, 86, 100))
            else:
                p.d.rectangle((x0 + i * c, y0 + j * c, x0 + (i + 1) * c - 1, y0 + (j + 1) * c - 1), fill=(34, 30, 40))
    for i in (2, 4):
        fx = x0 + i * c + 2
        p.d.rectangle((fx, y0 + 4 * c, fx + c - 4, y0 + (m - 1) * c - 1), fill=(96, 190, 70), outline=(40, 90, 30))
        for yy in range(y0 + 4 * c + 3, y0 + (m - 1) * c - 1, 4):
            p.d.line([(fx + 1, yy), (fx + c - 5, yy)], (170, 240, 120))
        rx = x0 + i * c + 3
        p.d.rectangle((rx, y0 + c, rx + c - 6, y0 + 3 * c + 4), fill=(70, 74, 84), outline=(170, 176, 186))
    p.d.rectangle((x0 + 3 * c + 2, y0 + 5 * c + 2, x0 + 4 * c - 3, y0 + 6 * c), fill=(255, 170, 60))
    p.block(x0 + 3 * c, y0 + (m - 1) * c, c, c, CTRL)
    p.block(x0, y0 + 5 * c, c, c, INPUT)
    p.block(x0 + (n - 1) * c, y0 + 5 * c, c, c, OUTPUT)
    # Input from the left, output to the right.
    p.pipe([(4, y0 + 5 * c + 4), (x0 - 4, y0 + 5 * c + 4)], WATER)
    p.arrow(x0 - 6, y0 + 5 * c + 4, x0 - 1, y0 + 5 * c + 4, WATER)
    p.text(3, y0 + 5 * c - 9, "In", INPUT)
    p.pipe([(x0 + n * c + 3, y0 + 5 * c + 4), (x0 + n * c + 14, y0 + 5 * c + 4)], STEAM)
    p.arrow(x0 + n * c + 10, y0 + 5 * c + 4, x0 + n * c + 15, y0 + 5 * c + 4, STEAM)
    p.text(x0 + n * c + 16, y0 + 5 * c + 8, "Out", OUTPUT)
    lx = 110
    p.text(lx, 15, "Control Rods", (200, 206, 214))
    p.d.line([(lx - 2, 20), (x0 + 4 * c + 6, y0 + 2 * c)], (200, 206, 214))
    p.text(lx, 33, "Fuel Channels", (150, 230, 110))
    p.d.line([(lx - 2, 38), (x0 + 4 * c + 6, y0 + 6 * c)], (150, 230, 110))
    p.text(lx, 50, "Controller", CTRL)
    cy0 = y0 + (m - 1) * c
    p.d.line([(lx - 2, 55), (lx - 8, 55), (lx - 8, cy0 + c + 2), (x0 + 3 * c + 4, cy0 + c + 2), (x0 + 3 * c + 4, cy0 + c)], CTRL)
    p.text(lx, 68, "500°C: steam", HEAT)
    p.text(lx, 78, "starts", HEAT)
    p.d.line([(4, 90), (W - 5, 90)], (60, 66, 76))
    p.text(4, 92, "In: fuel + water", INPUT)
    p.text(W - 5, 92, "Out: steam/heat", OUTPUT, anchor="ra")
    return p.img


def _node(p, x, y, w, h, c, label, tc=INK):
    p.block(x, y, w, h, c)
    lines = label.split("\n")
    for i, s in enumerate(lines):
        p.text(x + w // 2, y + (h - 10 * len(lines)) // 2 + i * 10 - 1, s, tc, anchor="ma")


def steam_turbines():
    p = Page()
    # Path A: direct boiling.
    p.text(4, 1, "A  Direct", HAZARD)
    y = 13
    row = [(3, 24, "Water", WATER, (8, 24, 52)), (39, 34, "Reactor", (78, 86, 100), INK),
           (85, 34, "Turbine", (90, 100, 116), INK), (131, 46, "Pole+Load", (70, 96, 140), INK)]
    for x, w, label, c, tc in row:
        _node(p, x, y, w, 15, c, label, tc)
    p.arrow(27, y + 7, 38, y + 7, WATER)
    p.pipe([(73, y + 7), (80, y + 7)], STEAM)
    p.arrow(79, y + 7, 84, y + 7, STEAM)
    p.text(79, y + 15, "steam", STEAM, anchor="ma")
    p.arrow(119, y + 7, 130, y + 7, POWER)

    # Path B: heat exchanger.
    p.text(4, 38, "B  Heat Exchanger", HAZARD)
    y = 60
    row = [(3, 34, "Reactor", (78, 86, 100), INK), (47, 26, "Heat\nPipe", HEAT, (40, 20, 4)),
           (83, 44, "Exchanger", (120, 90, 70), INK), (139, 38, "Turbine", (90, 100, 116), INK)]
    for x, w, label, c, tc in row:
        _node(p, x, y, w, 18, c, label, tc)
    p.pipe([(37, y + 9), (43, y + 9)], HEAT)
    p.arrow(42, y + 9, 46, y + 9, HEAT)
    p.pipe([(73, y + 9), (79, y + 9)], HEAT)
    p.arrow(78, y + 9, 82, y + 9, HEAT)
    # Steam leaves the top of the exchanger and runs over to the turbine.
    p.pipe([(105, y - 1), (105, y - 7), (150, y - 7), (150, y - 2)], STEAM)
    p.arrow(150, y - 5, 150, y - 1, STEAM)
    p.text(128, y - 18, "steam out TOP", STEAM, anchor="ma")
    # Water into the exchanger from below.
    p.arrow(100, y + 26, 100, y + 19, WATER)
    p.text(104, y + 18, "water", WATER)
    p.text(W // 2, 93, "Optional: Cooling Tower", USED, anchor="ma")
    return p.img


def safety():
    p = Page()
    p.text(W // 2, 2, "Core temperature", HAZARD, anchor="ma")
    x, top, bot = 14, 17, 97
    span = bot - top

    def yy(t):
        return bot - int(span * t / 1300)

    p.d.rectangle((x, top, x + 10, bot), fill=(36, 40, 48), outline=(120, 128, 138))
    zones = ((0, 500, WATER), (500, 600, HEAT), (600, 950, (240, 170, 50)), (950, 1000, (236, 110, 40)), (1000, 1200, OUTPUT), (1200, 1300, (200, 40, 120)))
    for a, b, c in zones:
        p.d.rectangle((x + 2, yy(b), x + 8, yy(a) - 1), fill=c)
    # Rows are evenly spaced so the labels never collide; leader lines point at the bar.
    rows = ((1200, "1,200°C  MELTDOWN", (240, 90, 200)), (1000, "1,000°C  safety trip", OUTPUT),
            (950, "950°C  rods all down", (220, 224, 230)), (600, "600°C  auto rods lower", (220, 224, 230)),
            (500, "500°C  steam starts", STEAM))
    for i, (t, label, c) in enumerate(rows):
        ry = 18 + i * 13
        by = yy(t)
        p.d.line([(x + 10, by), (x + 16, by), (x + 22, ry + 4), (x + 26, ry + 4)], c)
        p.text(x + 29, ry, label, c)
    p.text(x + 29, 18 + 5 * 13, "Meltdown needs /gamerule", (240, 150, 220))
    p.text(x + 29, 18 + 5 * 13 + 10, "ferroworksMeltdown true", (240, 150, 220))
    return p.img


def oil():
    p = Page()
    p.text(W // 2, 2, "Oil and chemistry", HAZARD, anchor="ma")
    y = 40
    p.block(3, y + 12, 24, 6, (30, 26, 24))
    p.machine(5, y - 8, 20, 20, (110, 80, 50), None, _drill)
    p.text(2, y + 20, "Pumpjack", INK)
    p.pipe([(26, y + 2), (36, y + 2)], (60, 54, 50))
    p.arrow(32, y + 2, 37, y + 2, (150, 140, 130))
    p.machine(38, y - 10, 26, 26, (96, 104, 118))
    p.d.rectangle((42, y - 6, 60, y - 3), fill=(40, 36, 34))
    p.text(51, y + 31, "Refinery", INK, anchor="ma")
    outs = ((y - 8, "Heavy", (120, 90, 64)), (y + 2, "Light", (214, 170, 60)), (y + 12, "Gas", (200, 120, 190)))
    for oy, name, c in outs:
        p.pipe([(64, oy), (84, oy)], c)
        p.arrow(80, oy, 85, oy, c)
    p.machine(86, y - 12, 28, 30, (80, 120, 110))
    p.text(100, y + 20, "Chem", INK, anchor="ma")
    # Legend of the three refinery outputs, kept clear of the pipes.
    for i, (name, c) in enumerate((("Heavy", (120, 90, 64)), ("Light", (214, 170, 60)), ("Gas", (200, 120, 190)))):
        xx = 8 + i * 40
        p.d.rectangle((xx, 17, xx + 6, 21), fill=c)
        p.text(xx + 9, 14, name, tuple(min(255, int(v * 1.3) + 40) for v in c))
    p.arrow(114, y + 2, 122, y + 2, DIM)
    for i, (name, c) in enumerate((("Plastic", (226, 226, 230)), ("Sulfur", (226, 206, 52)), ("Battery", (90, 170, 110)))):
        yy = y - 12 + i * 13
        p.block(126, yy, 10, 10, c)
        p.text(139, yy - 1, name, INK)
    p.text(W // 2, 90, "Refinery also needs water.", WATER, anchor="ma")
    return p.img


def trains():
    p = Page()
    p.text(50, 2, "Trains", HAZARD, anchor="ma")
    p.text(148, 2, "Circuits", HAZARD, anchor="ma")
    p.d.rounded_rectangle((6, 18, 96, 62), radius=14, outline=(90, 84, 76), width=5)
    for x in range(24, 82, 6):
        p.d.line([(x, 18), (x, 22)], (60, 56, 50))
        p.d.line([(x, 58), (x, 62)], (60, 56, 50))
    p.d.rounded_rectangle((6, 18, 96, 62), radius=14, outline=(160, 150, 128), width=1)
    # Train on the bottom straight.
    p.block(44, 55, 16, 9, (60, 110, 170))
    p.d.rectangle((55, 57, 58, 60), fill=(200, 230, 255))
    p.block(28, 56, 14, 8, (120, 90, 60))
    p.block(12, 56, 14, 8, (100, 110, 120))
    # Train stop beside the track.
    p.block(72, 46, 6, 9, (200, 170, 50))
    p.d.rectangle((73, 48, 76, 50), fill=(40, 40, 40))
    p.text(50, 32, "Train Stop", HAZARD, anchor="ma")
    p.d.line([(62, 41), (73, 46)], HAZARD)
    p.d.rectangle((92, 28, 93, 38), fill=(120, 120, 120))
    p.d.rectangle((90, 24, 95, 29), fill=(60, 200, 80))
    p.text(50, 68, "Locomotive", INK, anchor="ma")
    p.text(50, 78, "+ Wagons", INK, anchor="ma")
    p.text(51, 22, "Signal", (120, 230, 130), anchor="ma")
    p.d.line([(66, 27), (90, 26)], (120, 230, 130))
    p.text(50, 32, "Train Stop", HAZARD, anchor="ma")
    # Circuit side
    p.d.line([(104, 0), (104, H)], (70, 78, 90))
    p.block(110, 20, 16, 14, (110, 80, 50))
    p.text(118, 35, "Chest", INK, anchor="ma")
    p.block(154, 20, 18, 14, (70, 120, 90))
    p.text(163, 35, "Combin.", INK, anchor="ma")
    p.d.line([(126, 24), (154, 24)], (220, 50, 50), 2)
    p.d.line([(126, 30), (154, 30)], (60, 200, 80), 2)
    p.block(136, 58, 18, 14, (70, 96, 140))
    p.text(145, 73, "Inserter", INK, anchor="ma")
    p.d.line([(163, 34), (163, 64), (154, 64)], (60, 200, 80), 2)
    p.d.rectangle((112, 88, 118, 90), fill=(220, 50, 50))
    p.text(121, 84, "Red wire", (240, 110, 100))
    p.d.rectangle((112, 97, 118, 99), fill=(60, 200, 80))
    p.text(121, 93, "Green wire", (120, 230, 130))
    return p.img


def _shard_icon(p, x, y, c):
    p.d.polygon([(x, y + 10), (x + 2, y + 2), (x + 4, y), (x + 5, y + 4), (x + 4, y + 10)], c)
    p.d.polygon([(x + 5, y + 10), (x + 7, y + 4), (x + 9, y + 3), (x + 8, y + 10)], tuple(int(v * 0.75) for v in c))


def dimensions():
    p = Page()
    p.text(W // 2, 2, "Other worlds to space", HAZARD, anchor="ma")
    p.block(4, 16, 36, 26, (92, 36, 36))
    for x, y, c in ((9, 24, (230, 220, 214)), (19, 21, (226, 206, 52)), (30, 26, (130, 86, 64))):
        p.d.polygon([(x, y + 9), (x + 1, y), (x + 3, y + 9)], c)
        p.d.line([(x + 1, y + 2), (x + 1, y + 7)], tuple(min(255, v + 25) for v in c))
    p.text(22, 43, "Nether", (240, 120, 100), anchor="ma")
    p.text(22, 53, "quartz, sulfur", DIM, anchor="ma")
    p.block(4, 70, 36, 22, (206, 202, 144))
    _shard_icon(p, 9, 76, VOID)
    _shard_icon(p, 22, 74, VOID)
    p.text(4, 93, "End: void crystals", VOID)
    p.arrow(42, 28, 74, 36, DIM)
    p.arrow(42, 80, 76, 60, VOID)
    x0, y0, c = 78, 30, 8
    _shell(p, x0, y0, 5, 4, c, "silo")
    for i in (1, 2, 3):
        p.d.rectangle((x0 + i * c, y0, x0 + (i + 1) * c - 1, y0 + c - 1), fill=(16, 18, 22))
    rx = x0 + 20
    p.d.polygon([(rx - 4, y0 - 4), (rx, y0 - 14), (rx + 4, y0 - 4)], (230, 232, 236))
    p.d.rectangle((rx - 4, y0 - 4, rx + 3, y0 + 8), fill=(214, 218, 224))
    p.d.rectangle((rx - 2, y0 - 1, rx + 1, y0 + 2), fill=(80, 160, 230))
    p.d.polygon([(rx - 2, y0 + 9), (rx + 1, y0 + 9), (rx, y0 + 14)], (250, 160, 40))
    p.text(x0 + 20, 64, "Rocket Silo", INK, anchor="ma")
    p.arrow(120, 44, 130, 44, DIM)
    p.block(140, 32, 14, 12, (180, 186, 196))
    p.block(133, 35, 7, 6, (50, 90, 170))
    p.block(154, 35, 7, 6, (50, 90, 170))
    p.text(147, 46, "Satellite", INK, anchor="ma")
    p.arrow(147, 58, 147, 66, DIM)
    p.block(140, 68, 14, 14, (230, 230, 240))
    p.d.ellipse((143, 71, 150, 78), fill=(80, 140, 230))
    p.text(147, 83, "Space", (150, 190, 255), anchor="ma")
    p.text(147, 92, "Science", (150, 190, 255), anchor="ma")
    return p.img


PAGES = {
    "getting_started": getting_started,
    "multiblocks": multiblocks,
    "reactor_core": reactor_core,
    "steam_turbines": steam_turbines,
    "safety": safety,
    "oil": oil,
    "trains": trains,
    "dimensions": dimensions,
}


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


def write_all(a):
    ID = a.ID
    for name, draw in PAGES.items():
        path = a.ASSETS / "textures/gui/manual" / f"{name}.png"
        path.parent.mkdir(parents=True, exist_ok=True)
        draw().save(path)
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
    t[f"item.{ID}.field_manual"] = "Ferroworks Field Manual"
    t[f"message.{ID}.help.field_manual"] = "Right-click to open the illustrated guide"
    chapters = {
        "start": "Getting Started", "multiblocks": "Multiblocks", "nuclear": "Nuclear Power",
        "oil": "Oil & Chemicals", "trains": "Trains & Circuits", "worlds": "Nether, End & Rockets",
    }
    t |= {f"manual.{ID}.chapter.{k}": v for k, v in chapters.items()}
    captions = {
        "getting_started": [
            "Put a Burner Drill on a deposit.",
            "Belts carry ore to a Furnace, then on.",
            "Assemblers need power from a nearby pole.",
        ],
        "multiblocks": [
            "2x2x2, 3x3x3 and 5x4x5 shells form alone.",
            "Controller: bottom middle of the front.",
            "Hologram in the window shows missing blocks.",
        ],
        "reactor_core": [
            "Fuel Channels in the core, Control Rods above.",
            "Input Block: fuel cells and water.",
            "Output: steam, or heat with a Heat Pipe.",
            "Superheated steam starts at 500°C.",
        ],
        "steam_turbines": [
            "Direct: water in, steam to the Turbine.",
            "Or Heat Pipe to an Exchanger, steam out top.",
            "Put a Pole on the Turbine's control block.",
            "Turbines only run when the grid needs power.",
        ],
        "safety": [
            "Auto rods lower between 600°C and 950°C.",
            "At 1,000°C the reactor trips and shuts down.",
            "Meltdown at 1,200°C if ferroworksMeltdown.",
        ],
        "oil": [
            "Pumpjacks pull crude oil from oil seeps.",
            "Refineries make heavy oil, light oil, gas.",
            "Chemical Plants: plastic, sulfur, batteries.",
        ],
        "trains": [
            "Lay rails, name stops, schedule the train.",
            "Inserters reach wagons only at a stop.",
            "Red and green wires carry circuit signals.",
        ],
        "dimensions": [
            "Nether: quartz, sulfur and rare ancient debris.",
            "Outer End: void crystals for rocket parts.",
            "Launch a satellite for Space Science.",
        ],
    }
    for page, lines in captions.items():
        for i, line in enumerate(lines, 1):
            t[f"manual.{ID}.{page}.{i}"] = line
    a.write(lang, t)
