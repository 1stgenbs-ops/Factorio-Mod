"""The rocket silo and the space science endgame: rocket control units, satellites, space science packs and infinite research."""
from PIL import Image, ImageDraw

# The same columns as in assets.py, with the space science pack after the yellow one.
TECHNOLOGIES = {
    "rocket_silo": ("Rocket Silo", ["yellow_science", "rocket_fuel", "concrete", "electric_engines"], 1, 1, 500, 60,
                    ["rocket_silo", "rocket_control_unit", "satellite"], 0, 1, [], 1, 1),
    "mining_productivity_space": ("Mining Productivity (Space)", ["rocket_silo", "richer_mines"], 1, 1, 1000, 60, [], 0, 1, [], 1, 1, 1),
    "worker_robot_speed_space": ("Worker Robot Speed (Space)", ["rocket_silo", "robot_speed_5"], 1, 1, 1000, 60, [], 0, 1, [], 1, 1, 1),
    "laser_weapons_damage_space": ("Laser Weapons Damage (Space)", ["rocket_silo", "laser_turrets"], 1, 1, 1000, 60, [], 0, 1, [], 1, 1, 1),
}
MINING = {"mining_productivity_space": 10}
SPEED = {"worker_robot_speed_space": 20}
DAMAGE = {"laser_weapons_damage_space": 20}
ICONS = {"rocket_silo": "rocket_silo", "mining_productivity_space": "electric_drill", "worker_robot_speed_space": "construction_robot",
         "laser_weapons_damage_space": "laser_turret"}
MACHINES = {"rocket_silo": "Rocket Silo"}
ITEMS = {"rocket_control_unit": "Rocket Control Unit", "satellite": "Satellite", "space_science_pack": "Space Science Pack"}
PARTS = {"rocket_control_unit", "satellite"}
MADE = [
    ("rocket_control_unit", 1, 30, {"processing_unit": 1, "speed_card": 1}),
    ("satellite", 1, 30, {"light_structure": 20, "solar_panel": 10, "accumulator": 10, "processing_unit": 10, "rocket_fuel": 5}),
    ("rocket_silo", 1, 30, {"steel_plate": 50, "concrete": 50, "processing_unit": 20, "electric_engine_unit": 10, "pipe": 10}),
]


def language(id):
    t = {
        "help.rocket_silo": "A 5 x 4 x 5 rocket silo with an open launch bay in its roof. Casing, glass or ports on the walls, this control block at the bottom in the middle of the front. It forms by itself. Bring light structures, rocket fuel and rocket control units through input blocks or its window; each rocket part takes one of each, and 100 parts make a rocket. Put a satellite in the payload slot and launch, by hand or with auto-launch. A rocket with a satellite brings back 1,000 space science packs",
        "help.space_science_pack": "Brought back by rockets that carry a satellite. Labs use it for the endless research at the end of the tech tree",
        "help.satellite": "Goes into the payload slot of a rocket silo. A rocket launched with it brings back space science packs",
        "help.rocket_control_unit": "One of the three things that a rocket silo builds rocket parts from, with light structures and rocket fuel",
        "silo.structures": "Frames",
        "silo.fuel": "Fuel",
        "silo.units": "Units",
        "silo.payload": "Payload",
        "silo.science": "Science",
        "silo.progress": "Rocket assembly: %s%%",
        "silo.launching": "Launching: %s%%",
        "silo.ready": "Rocket ready to launch (%s%%)",
        "silo.parts": "Rocket parts: %s of %s",
        "silo.satellite": "Satellite loaded",
        "silo.launch": "Launch",
        "silo.auto_on": "Auto-launch: on",
        "silo.auto_off": "Auto-launch: off",
        "silo.launched": "Rockets launched: %s",
        "silo.victory": "Rocket launched! Victory!",
        "silo.parts_short": "Parts: %s/%s (%s%%)",
        "silo.launched_short": "Launches: %s",
        "silo.formed": "Formed",
        "silo.incomplete": "Incomplete",
        "silo.hologram_show": "Hologram",
        "silo.hologram_hide": "Hide",
        "silo.hologram_help": "Shows or hides the ghost of the blocks this silo needs, in the world",
        "silo.guide.title": "Build guide",
        "silo.guide.shape": "5x4x5 shell of Steel Casing, glass or ports. Hollow 3x3 launch bay in the roof.",
        "silo.guide.shell_ok": "Shell: walls and edges in place",
        "silo.guide.shell_missing": "Shell: %s blocks still missing",
        "silo.guide.input_ok": "%s in the wall: items can come in by belt or inserter",
        "silo.guide.input_missing": "Optional: put an %s in a wall to feed it by belt or inserter",
        "silo.guide.output_ok": "%s in the wall: space science can come out",
        "silo.guide.output_missing": "Optional: put an %s in a wall to take space science out",
        "silo.guide.hint": "Forms by itself once complete. Click Hologram to preview it.",
        "silo.formed.title": "Silo formed",
        "silo.formed.how": "Each rocket part takes 1 Light Structure, 1 Rocket Fuel and 1 Rocket Control Unit. Add a Satellite and press Launch.",
        "silo.tip.structures": "Light Structure: one of the three parts of each rocket part",
        "silo.tip.fuel": "Rocket Fuel: one of the three parts of each rocket part",
        "silo.tip.units": "Rocket Control Unit: one of the three parts of each rocket part",
        "silo.tip.payload": "Satellite: launched with the rocket, brings back 1,000 space science packs",
        "silo.tip.science": "Space Science Pack: comes back from rockets that carried a satellite",
        "silo.why.ready": "Ready: launch the rocket",
        "silo.why.incomplete": "The silo is not built yet. See the build guide below",
        "silo.why.launching": "A rocket is launching",
        "silo.why.not_ready": "The rocket is not finished yet",
        "silo.why.full": "No room for the space science packs that come back",
        "silo.auto_help": "Launches by itself when the rocket is finished and a satellite is loaded",
        "big.worth.silo": "Builds rockets and launches them into space",
    }
    out = {f"message.{id}.{k}": v for k, v in t.items()}
    out |= {
        f"jei.{id}.info.rocket_silo": "Research Rocket Silo and build the 5 x 4 x 5 silo: the control block at the bottom in the middle of the front, casing, glass or ports on the walls, and an open launch bay in the roof. It forms by itself. "
                                     "It uses 4 MW from the electric grid to build 100 rocket parts, each from one light structure, one rocket fuel and one rocket control unit. "
                                     "Put a satellite into the payload slot and press Launch, or switch on auto-launch. A rocket with a satellite brings back 1,000 space science packs, which labs use for endless research. "
                                     "Wired to the circuit network, it gives out the assembly in percent on signal R and the rockets it has launched on signal L.",
        f"technology.{id}.rocket_silo": "Rocket Silo",
        f"technology.{id}.mining_productivity_space": "Mining Productivity (Space)",
        f"technology.{id}.worker_robot_speed_space": "Worker Robot Speed (Space)",
        f"technology.{id}.laser_weapons_damage_space": "Laser Weapons Damage (Space)",
    }
    return out


def control_unit(a):
    """A small computer: a dark board with a screen and a keypad."""
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.rectangle((2, 2, 13, 14), (58, 64, 74, 255), (26, 29, 34, 255))
    d.line([(3, 3), (12, 3)], (120, 128, 140, 255))
    d.rectangle((4, 4, 11, 8), (40, 150, 190, 255), (18, 60, 80, 255))
    d.line([(5, 6), (8, 6)], (170, 240, 255, 255))
    for y in (10, 12):
        for x in (4, 6, 8, 10):
            d.point((x, y), (210, 170, 70, 255))
    return img


def satellite(a):
    """A body with two blue solar wings and an antenna."""
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    for x0 in (0, 11):
        d.rectangle((x0, 5, x0 + 4, 11), (36, 70, 150, 255), (18, 34, 80, 255))
        d.line([(x0 + 2, 6), (x0 + 2, 10)], (80, 130, 210, 255))
        d.line([(x0 + 1, 8), (x0 + 3, 8)], (80, 130, 210, 255))
    d.rectangle((5, 6, 10, 10), (190, 196, 204, 255), (90, 96, 106, 255))
    d.rectangle((6, 4, 9, 5), (150, 156, 166, 255))
    d.line([(7, 1), (7, 3)], (220, 224, 230, 255))
    d.point((7, 0), (240, 80, 60, 255))
    d.line([(5, 7), (10, 7)], (230, 234, 240, 255))
    return img


def space_science(a):
    """The flask of the other science packs, filled with white and a few stars."""
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.rectangle((6, 2, 9, 3), (150, 110, 74, 255))
    d.rectangle((6, 4, 9, 6), (196, 212, 222, 255))
    c = (236, 240, 246)
    d.polygon([(6, 7), (9, 7), (13, 13), (2, 13)], c + (255,), (120, 130, 146, 255))
    d.line([(6, 9), (5, 11)], (255, 255, 255, 255))
    d.point((9, 11), (150, 190, 255, 255))
    d.point((7, 12), (255, 226, 120, 255))
    return img


def _steel_panel(seed, base=(58, 64, 74)):
    """Dark steel plate with fine noise."""
    import random
    rnd = random.Random(seed)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            n = rnd.randint(-5, 5)
            px[x, y] = (base[0] + n, base[1] + n, base[2] + n, 255)
    return img


def _hazard(d, y0, y1):
    """Diagonal amber and black hazard stripes."""
    for y in range(y0, y1 + 1):
        for x in range(16):
            amber = ((x + y) // 2) % 2 == 0
            d.point((x, y), (232, 170, 40, 255) if amber else (28, 30, 34, 255))


def silo(a):
    """The control block: dark steel launch controller with a recessed telemetry screen, vents, hazard trim and status LEDs."""
    side = _steel_panel(901)
    d = ImageDraw.Draw(side)
    d.rectangle((0, 0, 15, 15), outline=(30, 33, 38, 255))
    d.line([(1, 1), (14, 1)], (104, 112, 124, 255))
    # Vents
    for y in (3, 5, 7):
        d.line([(3, y), (12, y)], (26, 28, 33, 255))
        d.line([(3, y + 1), (12, y + 1)], (84, 90, 100, 255))
    # Rivets
    for x, y in ((1, 1), (14, 1), (1, 10), (14, 10)):
        d.point((x, y), (140, 146, 156, 255))
    _hazard(d, 12, 14)

    top = _steel_panel(902, (52, 57, 66))
    d = ImageDraw.Draw(top)
    d.rectangle((0, 0, 15, 15), outline=(30, 33, 38, 255))
    d.ellipse((3, 3, 12, 12), (34, 37, 43, 255), (120, 126, 136, 255))
    d.ellipse((6, 6, 9, 9), (20, 22, 26, 255))
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        d.point((x, y), (140, 146, 156, 255))

    back = side.copy()

    def front(lit):
        img = _steel_panel(903)
        d = ImageDraw.Draw(img)
        d.rectangle((0, 0, 15, 15), outline=(28, 30, 35, 255))
        d.line([(1, 1), (14, 1)], (108, 116, 128, 255))
        # Recessed telemetry screen
        d.rectangle((2, 2, 13, 9), (12, 16, 20, 255), (96, 104, 116, 255))
        screen = (90, 230, 170, 255) if lit else (40, 110, 90, 255)
        dim = (50, 140, 110, 255) if lit else (28, 70, 60, 255)
        d.line([(3, 4), (8, 4)], screen)
        d.line([(3, 6), (11, 6)], dim)
        d.line([(3, 8), (6, 8)], screen)
        d.point((11, 4), (255, 200, 80, 255) if lit else (120, 90, 40, 255))
        d.point((12, 8), (120, 210, 255, 255) if lit else (50, 90, 110, 255))
        # Status LEDs: power, formed, ready
        leds = [((80, 220, 110), (30, 80, 44)), ((80, 200, 255), (30, 70, 96)), ((255, 170, 50), (100, 66, 24))]
        for i, (on, off) in enumerate(leds):
            x = 3 + i * 3
            d.rectangle((x, 10, x + 1, 11), (on if lit or i == 0 else off) + (255,))
        # Launch button
        d.rectangle((11, 10, 13, 11), (220, 60, 50, 255) if lit else (120, 40, 36, 255))
        _hazard(d, 13, 15)
        return img

    a.save(side, "block/rocket_silo_side")
    a.save(top, "block/rocket_silo_top")
    a.save(back, "block/rocket_silo_back")
    for suffix, img in (("", front(False)), ("_on", front(True))):
        a.save(img, f"block/rocket_silo_front{suffix}")
        tex = {"front": f"{a.ID}:block/rocket_silo_front{suffix}", "side": f"{a.ID}:block/rocket_silo_side",
               "top": f"{a.ID}:block/rocket_silo_top", "back": f"{a.ID}:block/rocket_silo_back",
               "screen": f"{a.ID}:block/rocket_silo_front{suffix}", "particle": f"{a.ID}:block/rocket_silo_side"}
        elements = [
            {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {
                "north": {"texture": "#front", "uv": [0, 0, 16, 16]},
                "south": {"texture": "#back", "uv": [0, 0, 16, 16]},
                "east": {"texture": "#side", "uv": [0, 0, 16, 16]},
                "west": {"texture": "#side", "uv": [0, 0, 16, 16]},
                "up": {"texture": "#top", "uv": [0, 0, 16, 16]},
                "down": {"texture": "#side", "uv": [0, 0, 16, 16]}}},
            # Console hood over the telemetry screen, standing out a little from the front.
            {"from": [1, 6, -1], "to": [15, 14.5, 0], "faces": {
                "north": {"texture": "#screen", "uv": [1, 1.5, 15, 10]},
                "east": {"texture": "#side", "uv": [0, 2, 1, 10]},
                "west": {"texture": "#side", "uv": [15, 2, 16, 10]},
                "up": {"texture": "#side", "uv": [1, 0, 15, 1]},
                "down": {"texture": "#side", "uv": [1, 15, 15, 16]}}},
            # Corner posts
            {"from": [-0.5, 0, -0.5], "to": [1.5, 16, 1.5], "faces": {f: {"texture": "#side"} for f in ("north", "south", "east", "west", "up", "down")}},
            {"from": [14.5, 0, -0.5], "to": [16.5, 16, 1.5], "faces": {f: {"texture": "#side"} for f in ("north", "south", "east", "west", "up", "down")}},
        ]
        a.write(a.ASSETS / f"models/block/rocket_silo{suffix}.json", {"parent": "minecraft:block/block", "textures": tex, "elements": elements})
    a.variants("rocket_silo", {"active=false": "rocket_silo", "active=true": "rocket_silo_on"})
    a.item_model("rocket_silo", "rocket_silo")

    # Textures of the rocket and of the launch bay.
    def plate(colour, seed, seam=True):
        img = _steel_panel(seed, colour)
        if seam:
            dd = ImageDraw.Draw(img)
            line = tuple(max(0, c - 28) for c in colour) + (255,)
            hi = tuple(min(255, c + 18) for c in colour) + (255,)
            for y in (5, 11):
                dd.line([(0, y), (15, y)], line)
                dd.line([(0, y + 1), (15, y + 1)], hi)
            for y in (2, 8, 14):
                for x in (2, 8, 13):
                    dd.point((x, y), line)
        return img

    a.save(plate((226, 230, 236), 910), "block/rocket_hull")
    a.save(plate((196, 52, 44), 911), "block/rocket_red")
    a.save(plate((46, 50, 58), 912), "block/rocket_dark")
    a.save(plate((236, 128, 36), 913, False), "block/rocket_stripe")
    core = Image.new("RGBA", (16, 16), (255, 246, 214, 255))
    a.save(core, "block/rocket_core")
    flame = Image.new("RGBA", (16, 16))
    fd = ImageDraw.Draw(flame)
    for y in range(16):
        for x in range(16):
            edge = min(x, 15 - x)
            c = (255, 236, 150) if edge > 4 else (255, 150, 40) if edge > 1 else (230, 90, 30)
            fd.point((x, y), c + (255,))
    a.save(flame, "block/rocket_flame")
    pad = _steel_panel(920, (40, 43, 50))
    pd = ImageDraw.Draw(pad)
    pd.rectangle((0, 0, 15, 15), outline=(70, 74, 84, 255))
    pd.ellipse((4, 4, 11, 11), outline=(90, 96, 106, 255))
    for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        pd.point((x, y), (150, 156, 166, 255))
    a.save(pad, "block/silo_pad")
    gantry = _steel_panel(921, (78, 84, 94))
    gd = ImageDraw.Draw(gantry)
    for x in (0, 15):
        gd.line([(x, 0), (x, 15)], (40, 43, 50, 255))
    for y in range(0, 16, 4):
        gd.line([(1, y), (14, y)], (56, 60, 68, 255))
    a.save(gantry, "block/silo_gantry")
    beacon = Image.new("RGBA", (16, 16), (255, 176, 48, 255))
    bd = ImageDraw.Draw(beacon)
    bd.rectangle((4, 4, 11, 11), (255, 226, 140, 255))
    a.save(beacon, "block/silo_beacon")


def write_all(a):
    a.save(control_unit(a), "item/rocket_control_unit")
    a.save(satellite(a), "item/satellite")
    a.save(space_science(a), "item/space_science_pack")
    for item in ("rocket_control_unit", "satellite", "space_science_pack"):
        a.write(a.ASSETS / f"models/item/{item}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{a.ID}:item/{item}"}})
    silo(a)
