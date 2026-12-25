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


def silo(a):
    """The control block: heavy steel with a launch console, and lights around the launch bay that glow while it works."""
    steel = (92, 98, 108)
    side = a.panel(steel, 901)
    d = ImageDraw.Draw(side)
    d.rectangle((3, 3, 12, 9), (24, 28, 34, 255), (50, 54, 62, 255))
    for y, x1 in ((4, 9), (6, 7), (8, 10)):
        d.line([(4, y), (x1, y)], (110, 220, 150, 255))
    d.rectangle((3, 11, 12, 13), (60, 64, 72, 255))
    for x in (4, 7, 10):
        d.point((x, 12), (230, 180, 60, 255))
    top = a.panel(a.shade(steel, 0.9), 902)
    ImageDraw.Draw(top).ellipse((4, 4, 11, 11), (40, 44, 52, 255), (140, 146, 156, 255))

    def front(lit):
        img = side.copy()
        d = ImageDraw.Draw(img)
        glow = (255, 170, 60, 255) if lit else (110, 80, 40, 255)
        for x in (1, 14):
            d.rectangle((x, 1, x, 2), glow)
        d.rectangle((6, 11, 9, 13), (200, 60, 50, 255) if lit else (110, 40, 36, 255))
        return img

    a.cube("rocket_silo", side, top, front(False), front(True))

    # Textures of the rocket that stands in the launch bay.
    for name, colour in (("rocket_hull", (222, 226, 232)), ("rocket_red", (196, 52, 44)), ("rocket_dark", (52, 56, 64)), ("rocket_flame", (255, 176, 60))):
        a.save(a.noise(16, colour, 0.04, 910), "block/" + name)


def write_all(a):
    a.save(control_unit(a), "item/rocket_control_unit")
    a.save(satellite(a), "item/satellite")
    a.save(space_science(a), "item/space_science_pack")
    for item in ("rocket_control_unit", "satellite", "space_science_pack"):
        a.write(a.ASSETS / f"models/item/{item}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{a.ID}:item/{item}"}})
    silo(a)
