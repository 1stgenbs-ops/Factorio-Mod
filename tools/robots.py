"""The part of assets.py that belongs to robots: the robots themselves, roboports, logistic chests and the planners.

The data on top is merged into the tables of assets.py. The functions get that module as `a`, because it cannot be imported from here.
"""
import math

from PIL import Image, ImageDraw

import small_machines

_CHESTS = {"passive_provider_chest": "Passive Provider Chest", "active_provider_chest": "Active Provider Chest", "logistic_storage_chest": "Logistic Storage Chest",
           "buffer_chest": "Buffer Chest", "requester_chest": "Requester Chest"}
# The same columns as in assets.py, and at the end percent of speed for all robots and how many more items each one carries.
TECHNOLOGIES = {
    "robotics": ("Robotics", ["electric_engines", "batteries"], 1, 1, 75, 30, ["flying_robot_frame"], 0, 1),
    "construction_robots": ("Construction Robots", ["robotics"], 1, 1, 100, 30,
                            ["construction_robot", "roboport", "passive_provider_chest", "logistic_storage_chest"], 0, 1),
    "logistic_robots": ("Logistic Robots", ["robotics"], 1, 1, 250, 30, ["logistic_robot", "roboport", "passive_provider_chest", "logistic_storage_chest"], 0, 1),
    "logistic_system": ("Logistic System", ["logistic_robots", "yellow_science"], 1, 1, 500, 30, ["requester_chest", "buffer_chest", "active_provider_chest"], 0, 1, [], 0, 1),
    "robot_speed_1": ("Robot Speed 1", ["robotics"], 1, 1, 50, 30, [], 0, 1),
    "robot_speed_2": ("Robot Speed 2", ["robot_speed_1"], 1, 1, 100, 30, [], 0, 1),
    "robot_speed_3": ("Robot Speed 3", ["robot_speed_2", "yellow_science"], 1, 1, 150, 60, [], 0, 1, [], 0, 1),
    "robot_speed_4": ("Robot Speed 4", ["robot_speed_3"], 1, 1, 250, 60, [], 0, 1, [], 0, 1),
    "robot_speed_5": ("Robot Speed 5", ["robot_speed_4", "purple_science"], 1, 1, 500, 60, [], 0, 1, [], 1, 1),
    "robot_cargo_1": ("Robot Cargo 1", ["robotics"], 1, 1, 200, 30, [], 0, 1),
    "robot_cargo_2": ("Robot Cargo 2", ["robot_cargo_1", "purple_science"], 1, 1, 300, 60, [], 0, 1, [], 1),
    "robot_cargo_3": ("Robot Cargo 3", ["robot_cargo_2", "yellow_science"], 1, 1, 450, 60, [], 0, 1, [], 1, 1),
}
# What a technology does for all robots: percent of speed, and more items for each to carry.
SPEED = {"robot_speed_1": 35, "robot_speed_2": 40, "robot_speed_3": 45, "robot_speed_4": 55, "robot_speed_5": 65}
CARGO = {f"robot_cargo_{i}": 1 for i in (1, 2, 3)}
ICONS = {k: "logistic_robot" for k in (*SPEED, *CARGO)}
MACHINES = {"roboport": "Roboport", **_CHESTS}
ITEMS = {"flying_robot_frame": "Flying Robot Frame", "logistic_robot": "Logistic Robot", "construction_robot": "Construction Robot",
         "removal_planner": "Removal Planner", "upgrade_planner": "Upgrade Planner", "blueprint_book": "Blueprint Book"}
# What productivity cards help with.
PARTS = {"flying_robot_frame"}
# Recipes of assemblers: output, count, seconds, ingredients
MADE = [
    ("flying_robot_frame", 1, 20, {"electric_engine_unit": 1, "battery": 2, "steel_plate": 1, "circuit": 3}),
    ("logistic_robot", 1, 0.5, {"flying_robot_frame": 1, "advanced_circuit": 2}),
    ("construction_robot", 1, 0.5, {"flying_robot_frame": 1, "circuit": 2}),
    ("roboport", 1, 5, {"steel_plate": 45, "iron_gear": 45, "advanced_circuit": 45}),
    *((c, 1, 0.5, {"steel_chest": 1, "circuit": 3, "advanced_circuit": 1}) for c in _CHESTS),
]
# The seconds that an assembler takes for what players can make by hand.
SECONDS = {"removal_planner": 1, "upgrade_planner": 1, "blueprint_book": 1}
SOUNDS = {"machine.roboport": ("Roboport hums", [("block.beacon.ambient", 0.22, 1.9), ("block.respawn_anchor.charge", 0.06, 1.8)])}
GUIDE = {
    "roboport": ("Busy Skies", "Research Construction Robots or Logistic Robots, place a roboport with power and put robots in it", "roboport", "blue_science", "place", "roboport"),
    "robot_builds": ("Many Hands", "Let a construction robot build a block of a blueprint. It takes the block from a provider or storage chest", "construction_robot", "roboport"),
    "requester_chest": ("Ordered In", "Research Logistic System, place a requester chest and choose what robots bring", "requester_chest", "roboport", "place", "requester_chest"),
}


def language(id):
    t = {f"message.{id}.{k}": v for k, v in {
        "help.roboport": "Home of robots. Needs power, robots inside, and repair kits if they shall mend things. Roboports whose orange areas touch work together",
        "help.logistic_robot": "Carries items between logistic chests. Put it into a roboport",
        "help.construction_robot": "Builds blueprints, takes things away, upgrades and repairs. Put it into a roboport",
        "help.passive_provider_chest": "Robots take from here what is asked for somewhere else",
        "help.active_provider_chest": "Robots carry everything away from here as soon as they can",
        "help.logistic_storage_chest": "Robots bring here what nobody has asked for, and take from here first",
        "help.buffer_chest": "Asks for items, and gives them to construction robots and to requester chests that allow it",
        "help.requester_chest": "Asks for items. Robots bring them here from other logistic chests",
        "fact.robot": "%s blocks per second, carries %s at once", "fact.carries": "Logistic robots: %s × %s blocks", "fact.builds": "Construction robots: %s × %s blocks",
    }.items()}
    t |= {f"message.{id}.robots.{k}": v for k, v in {
        "asks": "Asks for", "only": "Stores only", "title": "Robots", "anything": "Anything", "amount": "Amount",
        "wants": "%s: %s", "wants.more": "and %s more",
        "help.put": "Click with an item to choose it", "help.wheel": "Turn the wheel to change the amount, faster with shift or control", "help.clear": "Right-click to clear",
        "rule.0": "Use buffer chests", "rule.0.help": "Robots may also take from buffer chests for this one",
        "rule.1": "Clear the rest", "rule.1.help": "Robots carry away whatever is not asked for",
        "chest.passive": "Robots take from here what is asked for elsewhere.", "chest.active": "Robots carry everything away from here.",
        "served": "Robots come here.", "no_port": "No roboport reaches this place.",
        "robots": "Robots", "kits": "Kits", "carriers": "Logistic", "builders": "Construction", "jobs": "Orders to build", "free": "%s of %s free",
        "battery": "Battery: %s%%", "charging": "Charging: %s, waiting: %s", "network": "%s roboports and %s logistic chests work together here",
        "no_builders": "Needs construction robots", "lacks": "Missing for an order: %s", "crowded": "No storage chest has room", "orders": "Orders to build: %s",
        "crew.carriers": "Logistic robots: %s of %s free", "crew.builders": "Construction robots: %s of %s free"}.items()}
    t |= {f"message.{id}.planner.{k}": v for k, v in {
        "mode.machines": "Removes machines", "mode.everything": "Removes everything", "mode.upgrade": "Upgrades machines", "mode.cancel": "Cancels orders",
        "cleared": "Corner cleared", "away": "No roboport for construction robots reaches this place",
        "nothing.machines": "No machines here", "nothing.everything": "Nothing here that robots can take away", "nothing.upgrade": "Nothing here that can be upgraded yet",
        "nothing.cancel": "No orders here", "marked.machines": "Robots will take away %s blocks", "marked.everything": "Robots will take away %s blocks",
        "marked.upgrade": "Robots will upgrade %s machines", "marked.cancel": "Cancelled %s orders",
        "help.corners": "Right-click two corners. Construction robots do the rest", "help.mode": "R changes what it does, sneak and right-click clears the corner"}.items()}
    t |= {f"message.{id}.book.{k}": v for k, v in {
        "blank": "Blank page. Right-click two corners to copy", "page": "Page %s of %s: %s", "pages": "%s pages",
        "help.put": "Right-click with a blueprint to put it in, with nothing to take the open one out", "help.turn": "Sneak and turn the wheel for another page",
        "help.copy": "On the blank page, right-click two corners to copy", "help.use": "Right-click to build, R to turn"}.items()}
    t |= {f"message.{id}.blueprint.ordered": ", robots will bring %s", f"message.{id}.blueprint.book.full": "The book has no room for that",
          f"message.{id}.research.robot_speed": "Robots fly %s%% faster", f"message.{id}.research.robot_cargo": "Robots carry %s more"}
    return t


# ---- Items ----

# A bare body with two rotors on arms, seen from the front.
FRAME = [
    "................", "................",
    ".44444....44444.", "4555554..4555554",
    ".44044....44044.", "...0........0...",
    "..010......010..", "..013000000310..",
    "..012333333210..", "...0126666210...",
    "....01677610....", "....01677610....",
    "....00166100....", "....01000010....",
    "...010....010...", "...00......00..."]
# The same body closed, with a crate between two clamps.
LOGISTIC = [
    "................", ".44444....44444.",
    "4555554..4555554", ".44044....44044.",
    "...0........0...", "..0100000000100.",
    "..0133333333100.", "..0388888888300.",
    "..0126677662100.", "...01222222100..",
    "...0100000010...", "...0.aaaaaa.0...",
    "...00abbbba00...", ".....abccba.....",
    ".....abbbba.....", ".....aaaaaa....."]
# And with an arm that holds a torch.
CONSTRUCTION = [
    "................", ".44444....44444.",
    "4555554..4555554", ".44044....44044.",
    "...0........0...", "..0100000000100.",
    "..0133333333100.", "..0388888888300.",
    "..0126677662100.", "...01222222100..",
    "...0000110000...", "......0130......",
    "......01300.....", ".......01330....",
    "........00130...", "..........0d9..."]
_BODY = "1e222a 454d59 5f6a78 8a94a2 9fb4c4 dcecf4 2c3a4a 5ed8e8"


def _picture(rows, colors):
    colors = [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for c in colors.split()]
    img = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c != ".":
                img.putpixel((x, y), colors[int(c, 16)])
    return img


def icons(a):
    a.save(a.pixels(FRAME, "2a2f38 58626f 8a94a2 b9c2cd 9fb4c4 dcecf4 2c3a4a 5ed8e8"), "item/flying_robot_frame")
    a.save(_picture(LOGISTIC, _BODY + " d8902c fff0b0 4c3a22 8a6a3c b08c54 ffb030"), "item/logistic_robot")
    a.save(_picture(CONSTRUCTION, _BODY + " 8fae3a e8fbff 4c3a22 8a6a3c b08c54 7fd8ff"), "item/construction_robot")

    def sheet(c, mark):
        img = Image.new("RGBA", (16, 16))
        d = ImageDraw.Draw(img)
        d.rectangle((1, 2, 14, 13), c, a.shade(c, 0.55))
        for v in (5, 8, 11):
            d.line([(2, v - 1), (13, v - 1)], a.shade(c, 1.25))
            d.line([(v, 3), (v, 12)], a.shade(c, 1.25))
        for line, width in mark:
            d.line(line, (250, 240, 232), width)
        return img

    a.save(sheet((150, 48, 42), [([(4, 4), (11, 11)], 2), ([(11, 4), (4, 11)], 2)]), "item/removal_planner")
    a.save(sheet((52, 124, 62), [([(7, 5), (7, 11)], 2), ([(4, 7), (7, 4), (8, 4), (11, 7)], 1), ([(4, 8), (7, 5), (8, 5), (11, 8)], 1)]), "item/upgrade_planner")
    # A thick book with a blueprint on its cover.
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.rectangle((2, 1, 13, 14), (30, 60, 112), (14, 30, 60))
    d.rectangle((4, 13, 13, 14), (222, 222, 212), (14, 30, 60))
    d.line([(4, 13), (12, 13)], (232, 232, 222))
    d.line([(3, 2), (3, 13)], (54, 92, 156))
    d.rectangle((5, 3, 11, 10), (58, 112, 192), (176, 206, 240))
    d.line([(6, 7), (10, 7)], (176, 206, 240))
    d.line([(8, 4), (8, 9)], (176, 206, 240))
    a.save(img, "item/blueprint_book")


# ---- Blocks ----

def _weathered(a, color, seed, spread=0.05):
    """Sheet metal that is darker towards the ground and has a few scratches."""
    img = a.noise(16, color, spread, seed)
    for y in range(16):
        for x in range(16):
            f = 1.08 - y * 0.018
            if (x * 7 + y * 13 + seed) % 61 == 0:
                f *= 1.22
            img.putpixel((x, y), a.shade(img.getpixel((x, y)), f) + (255,))
    return img


# What the lid shows: things go out, go away in all directions, stay, come in and go out, or come in.
_SIGNS = {
    "passive_provider_chest": ((196, 62, 48), lambda d, c: (d.polygon([(8, 4), (11, 7), (5, 7)], c), d.rectangle((7, 7, 9, 11), c))),
    "active_provider_chest": ((150, 78, 188), lambda d, c: (d.polygon([(8, 3), (11, 6), (5, 6)], c), d.polygon([(8, 7), (11, 10), (5, 10)], c), d.rectangle((7, 10, 9, 12), c))),
    "logistic_storage_chest": ((212, 172, 48), lambda d, c: (d.rectangle((5, 5, 11, 11), None, c), d.rectangle((7, 7, 9, 9), c))),
    "buffer_chest": ((72, 158, 84), lambda d, c: (d.polygon([(8, 3), (11, 6), (5, 6)], c), d.line([(5, 8), (11, 8)], c), d.polygon([(5, 10), (11, 10), (8, 13)], c))),
    "requester_chest": ((66, 126, 200), lambda d, c: (d.rectangle((7, 4, 9, 8), c), d.polygon([(5, 8), (11, 8), (8, 11)], c))),
}


def chests(a):
    """Steel boxes with corner posts and a heavy lid. A band of light around them and a sign on the lid tell them apart."""
    shade, steel, dark = a.shade, (94, 102, 114), (48, 53, 62)
    for i, (name, (color, sign)) in enumerate(_SIGNS.items()):
        side = _weathered(a, steel, 500 + i)
        d = ImageDraw.Draw(side)
        d.rectangle((3, 7, 12, 13), None, shade(steel, 0.62))
        for x in (5, 8, 11):
            d.line([(x - 1, 8), (x - 1, 12)], shade(steel, 0.8))
            d.line([(x, 8), (x, 12)], shade(steel, 1.12))
        for y, f in ((4, 0.75), (5, 1.25)):
            d.line([(0, y), (15, y)], shade(color, f))
        d.line([(0, 6), (15, 6)], shade(steel, 0.5))
        d.line([(0, 15), (15, 15)], shade(steel, 0.45))
        post = _weathered(a, dark, 520 + i)
        d = ImageDraw.Draw(post)
        d.line([(0, 0), (15, 0)], shade(dark, 1.4))
        top = _weathered(a, shade(dark, 1.15), 540 + i, 0.04)
        d = ImageDraw.Draw(top)
        d.rectangle((1, 1, 14, 14), None, shade(dark, 0.6))
        d.rectangle((2, 2, 13, 13), None, shade(dark, 1.5))
        for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
            d.point((x, y), shade(steel, 1.2))
        d.rectangle((3, 3, 12, 12), shade(dark, 0.7))
        sign(d, shade(color, 1.12))
        for key, img in (("side", side), ("post", post), ("top", top)):
            a.save(img, f"block/{name}_{key}")
        a.model(f"block/{name}", {k: f"{name}_{k}" for k in ("side", "post", "top")}, [
            a.box((1.5, 0, 1.5), (14.5, 12, 14.5), "side", ("north", "south", "east", "west", "down")),
            *(a.box((x, 0, z), (x + 2, 12, z + 2), "post", ("north", "south", "east", "west", "down")) for x in (1, 13) for z in (1, 13)),
            a.box((1, 12, 1), (15, 14, 15), {"up": "top", "*": "post"})])
        a.variants(name, {"": name})
        a.item_model(name, name)


def roboport(a):
    """A low hall with a landing pad on each corner, a hatch in the middle of the roof and an antenna behind it."""
    shade, steel, dark = a.shade, (112, 120, 132), (50, 55, 64)
    amber, glow = (214, 146, 44), (110, 214, 255)
    side = _weathered(a, steel, 560)
    d = ImageDraw.Draw(side)
    d.rectangle((0, 7, 15, 7), shade(steel, 1.3))
    d.rectangle((2, 9, 13, 13), shade(dark, 0.7), shade(steel, 0.55))
    for x in (4, 6, 8, 10, 12):
        d.line([(x, 10), (x, 12)], shade(dark, 1.5))
    for x in range(0, 16):
        d.point((x, 15), shade(dark, 0.6))
        if (x // 2) % 2 == 0:
            d.point((x, 14), shade(amber, 0.8))
        else:
            d.point((x, 14), shade(dark, 0.6))
    roof = _weathered(a, shade(steel, 0.72), 561)
    d = ImageDraw.Draw(roof)
    d.rectangle((0, 0, 15, 15), None, shade(steel, 0.9))
    for v in (7, 8):
        d.line([(v, 0), (v, 15)], shade(steel, 0.55))
        d.line([(0, v), (15, v)], shade(steel, 0.55))
    leg = _weathered(a, dark, 562)
    d = ImageDraw.Draw(leg)
    for y in range(0, 16, 4):
        d.line([(0, y), (15, y)], shade(dark, 1.35))
    rim = a.noise(16, shade(dark, 1.2), 0.05, 563)

    def pad(step=None):
        """A plate with a ring of light that runs around while robots charge."""
        img = a.noise(16, shade(dark, 0.95), 0.05, 564)
        for y in range(16):
            for x in range(16):
                dx, dy = x - 7.5, y - 7.5
                r, t = math.hypot(dx, dy), math.atan2(dy, dx) / (2 * math.pi)
                if max(abs(dx), abs(dy)) > 7:
                    img.putpixel((x, y), shade(amber, 0.95 if (x + y) % 6 < 3 else 0.25) + (255,))
                elif 4.2 < r < 6:
                    near = 0.0 if step is None else (t * 2 - step / small_machines.FRAMES) % 1
                    base = (58, 86, 100) if step is None else tuple(round(p + (q - p) * near ** 2) for p, q in zip((40, 88, 112), glow))
                    img.putpixel((x, y), base + (255,))
                elif r < 2.2:
                    img.putpixel((x, y), (150, 118, 62, 255))
        return img

    hatch = [a.noise(16, (16, 18, 22), 0.1, 565) for _ in range(2)]
    for img, c in zip(hatch, ((74, 84, 92), (200, 238, 255))):
        d = ImageDraw.Draw(img)
        d.rectangle((5, 5, 10, 10), None, c)
        d.line([(6, 8), (9, 8)], shade(dark, 1.1))
    lamp = a.noise(16, (96, 34, 30), 0.05, 566), [a.noise(16, (255, 96, 72) if i < 4 else (120, 40, 34), 0.05, 566) for i in range(small_machines.FRAMES)]
    pads = [(x, z) for x in (0.2, 9.8) for z in (0.2, 9.8)]
    elements = [
        a.box((0.5, 0, 0.5), (15.5, 9, 15.5), {"up": "roof", "*": "side"}),
        a.box((5, 9, 5), (11, 10.5, 11), {"up": "hatch", "*": "rim"}, ("north", "south", "east", "west", "up")),
        *(a.box((x + 1.4, 9, z + 1.4), (x + 4.6, 13, z + 4.6), "leg", ("north", "south", "east", "west")) for x, z in pads),
        # Every pad shows the whole picture.
        *(a.box((x, 13, z), (x + 6, 14.5, z + 6), {"up": "pad", "*": "rim"}) for x, z in pads),
        a.box((7.4, 9, 13.2), (8.6, 21, 14.4), "leg", ("north", "south", "east", "west")),
        a.box((5.4, 17, 13.5), (10.6, 17.7, 14.1), "rim"), a.box((6.2, 19, 13.5), (9.8, 19.7, 14.1), "rim"),
        a.box((7.2, 21, 13), (8.8, 22.4, 14.6), "lamp"),
    ]
    for e in elements:
        if e["faces"].get("up", {}).get("texture") == "#pad":
            e["faces"]["up"]["uv"] = [0, 0, 16, 16]
    small_machines.machine(a, "roboport", {"side": side, "roof": roof, "leg": leg, "rim": rim, "hatch": tuple(hatch), "lamp": lamp,
                                           "pad": (pad(), [pad(i) for i in range(small_machines.FRAMES)])}, elements, 0.56, 1.4)


def robots_in_the_air(a):
    """The textures that RobotRenderer.java puts on its boxes."""
    shade, steel, dark = a.shade, (120, 128, 140), (58, 64, 74)
    for i, (name, color, light) in enumerate((("logistic_robot", (214, 140, 40), (255, 196, 96)), ("construction_robot", (142, 172, 58), (190, 240, 130)))):
        top = _weathered(a, steel, 580 + i)
        d = ImageDraw.Draw(top)
        d.rectangle((0, 0, 15, 15), None, shade(steel, 0.6))
        d.rectangle((5, 1, 10, 14), shade(color, 0.95))
        d.line([(5, 1), (5, 14)], shade(color, 1.25))
        d.line([(10, 1), (10, 14)], shade(color, 0.65))
        d.rectangle((6, 6, 9, 10), dark)
        for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
            d.point((x, y), shade(steel, 0.45))
        a.save(top, f"block/{name}_top")
        side = _weathered(a, shade(steel, 0.92), 584 + i)
        d = ImageDraw.Draw(side)
        d.line([(0, 0), (15, 0)], shade(steel, 1.3))
        d.rectangle((0, 5, 15, 7), color)
        d.line([(0, 8), (15, 8)], shade(color, 0.55))
        d.rectangle((3, 10, 12, 12), dark)
        for x in (5, 8, 11):
            d.line([(x, 10), (x, 12)], shade(steel, 0.8))
        d.line([(0, 15), (15, 15)], shade(dark, 0.6))
        a.save(side, f"block/{name}_side")
        lamp = a.noise(16, light, 0.03, 588 + i)
        ImageDraw.Draw(lamp).rectangle((0, 0, 15, 15), None, shade(color, 0.8))
        a.save(lamp, f"block/{name}_lamp")
    arm = _weathered(a, dark, 590)
    ImageDraw.Draw(arm).line([(0, 0), (15, 0)], shade(dark, 1.5))
    a.save(arm, "block/robot_limb")
    blade = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            r, t = math.hypot(dx, dy), math.degrees(math.atan2(dy, dx)) % 180
            if r < 1.8:
                blade.putpixel((x, y), (74, 82, 94, 255))
            elif r < 7.8 and min(t, 180 - t) * r < 95:
                blade.putpixel((x, y), shade((44, 49, 58), 1.35 if r > 6.6 else 1) + (255,))
    a.save(blade, "block/robot_blade")


def recipes(a):
    """The planners need no research, because blueprints do not, either."""
    for planner, dye in (("removal_planner", "red"), ("upgrade_planner", "green")):
        a.by_hand(planner, 1, {"minecraft:paper": 2, f"minecraft:{dye}_dye": 1})
        a.write(a.DATA / a.ID / f"recipe/table/{planner}.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
                "ingredients": [{"item": "minecraft:paper"}, {"item": "minecraft:paper"}, a.ingredient(f"minecraft:{dye}_dye")], "result": {"id": a.name(planner), "count": 1}})
    a.by_hand("blueprint_book", 1, {"minecraft:book": 1, "blueprint": 1})
    a.write(a.DATA / a.ID / "recipe/table/blueprint_book.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
            "ingredients": [{"item": "minecraft:book"}, {"item": a.name("blueprint")}], "result": {"id": a.name("blueprint_book"), "count": 1}})


def write_all(a):
    for step in (icons, chests, roboport, robots_in_the_air, recipes):
        step(a)
