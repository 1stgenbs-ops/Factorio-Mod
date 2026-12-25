"""Rails, train stops, rail signals, locomotives and wagons."""
from PIL import Image, ImageDraw


def write_all(a):
    ID = a.ID
    steel = (62, 67, 76)
    # Rails: wooden sleepers with two steel rails.
    bed = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(bed)
    for y in (1, 5, 9, 13):
        d.rectangle((0, y, 15, y + 1), (92, 66, 42, 255))
    save = a.save
    save(bed, "block/rail_sleepers")
    rails = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(rails)
    for x in (3, 11):
        d.rectangle((x, 0, x + 1, 15), (168, 172, 180, 255))
        d.line((x, 0, x, 15), (110, 114, 122, 255))
    save(rails, "block/rail_steel")
    ballast = a.noise(16, (70, 68, 64), 0.08, 91)
    save(ballast, "block/rail_ballast")

    def piece(name, elements):
        a.model("block/" + name, {"bed": "rail_sleepers", "rail": "rail_steel", "ballast": "rail_ballast"}, elements)

    # Straight along north-south, and arms to each side.
    piece("rail_base", [a.box((0, 0, 0), (16, 1, 16), "ballast")])
    piece("rail_ns", [a.box((2, 1, 0), (14, 1.5, 16), "bed"), a.box((3, 1.5, 0), (5, 3, 16), "rail"), a.box((11, 1.5, 0), (13, 3, 16), "rail")])
    piece("rail_ew", [a.box((0, 1, 2), (16, 1.5, 14), "bed"), a.box((0, 1.5, 3), (16, 3, 5), "rail"), a.box((0, 1.5, 11), (16, 3, 13), "rail")])
    parts = [{"apply": a.ref("rail_base")},
             {"when": {"north": "false", "south": "false", "east": "false", "west": "false"}, "apply": a.ref("rail_ns")},
             {"when": {"north": "true"}, "apply": a.ref("rail_ns")},
             {"when": {"south": "true"}, "apply": a.ref("rail_ns")},
             {"when": {"east": "true"}, "apply": a.ref("rail_ew")},
             {"when": {"west": "true"}, "apply": a.ref("rail_ew")},
             {"when": {"north": "false", "south": "false", "east": "true"}, "apply": a.ref("rail_ew")},
             {"when": {"north": "false", "south": "false", "west": "true"}, "apply": a.ref("rail_ew")}]
    # A corner or a straight east-west should not also draw north-south: the ns piece is only for north/south connections or lone rails.
    parts = [{"apply": a.ref("rail_base")},
             {"when": {"north": "true"}, "apply": a.ref("rail_ns")},
             {"when": {"south": "true"}, "apply": a.ref("rail_ns")},
             {"when": {"east": "true"}, "apply": a.ref("rail_ew")},
             {"when": {"west": "true"}, "apply": a.ref("rail_ew")},
             {"when": {"north": "false", "south": "false", "east": "false", "west": "false"}, "apply": a.ref("rail_ns")}]
    a.write(a.ASSETS / "blockstates/rail.json", {"multipart": parts})
    a.item_model("rail", "rail_ns")

    # Train stop: a post with a sign.
    body = a.look.frame(steel, 93, 2)
    save(body, "block/train_stop")
    sign = Image.new("RGBA", (16, 16), (40, 90, 160, 255))
    d = ImageDraw.Draw(sign)
    d.rectangle((2, 5, 13, 10), (230, 234, 238, 255))
    save(sign, "block/train_stop_sign")
    a.model("block/train_stop", {"base": "train_stop", "sign": "train_stop_sign"},
            [a.box((6, 0, 6), (10, 10, 10), "base"), a.box((1, 9, 5), (15, 16, 11), {"north": "sign", "south": "sign", "*": "base"})])
    a.variants("train_stop", {"": "train_stop"})
    a.item_model("train_stop", "train_stop")

    # Rail signal: a post with a lamp that is green while the block behind it is free and red otherwise.
    for suffix, colour in (("_red", (220, 40, 40)), ("", (40, 210, 70))):
        img = Image.new("RGBA", (16, 16), colour + (255,))
        save(img, "block/rail_signal" + suffix)
        lamp = a.look.glow(a.box((5.5, 10, 3.5), (10.5, 15, 5), "lamp")) if hasattr(a.look, "glow") else a.box((5.5, 10, 3.5), (10.5, 15, 5), "lamp")
        a.model("block/rail_signal" + suffix, {"base": "train_stop", "lamp": "rail_signal" + suffix},
                [a.box((6.5, 0, 6.5), (9.5, 15, 9.5), "base"), a.box((5, 9, 5), (11, 16, 11), "base"), lamp])
    a.variants("rail_signal", {"active=false": "rail_signal_red", "active=true": "rail_signal"})
    a.item_model("rail_signal", "rail_signal")

    # Rolling stock items and the textures that the renderer uses.
    for name, colour in (("train_steel", steel), ("train_dark", (34, 37, 42)), ("train_red", (176, 48, 42)), ("train_yellow", (214, 164, 48)),
                         ("train_blue", (52, 96, 150)), ("train_lamp", (255, 240, 190)), ("train_wheel", (24, 24, 26))):
        save(a.look.frame(colour, 95, 1, rivets=False) if name in ("train_steel",) else Image.new("RGBA", (16, 16), colour + (255,)), "block/" + name)
    for name, colour, kind in (("locomotive", (176, 48, 42), 0), ("cargo_wagon", (214, 164, 48), 1), ("fluid_wagon", (52, 96, 150), 2)):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        d.rectangle((1, 11, 14, 13), (24, 24, 26, 255))
        d.rectangle((1, 5, 14, 11), colour + (255,))
        d.rectangle((1, 5, 14, 6), tuple(min(255, c + 40) for c in colour) + (255,))
        if kind == 0:
            d.rectangle((10, 2, 14, 5), (60, 64, 72, 255))
            d.rectangle((3, 3, 5, 5), (40, 42, 48, 255))
            d.point((14, 8), (255, 240, 190, 255))
        if kind == 2:
            d.rectangle((2, 6, 13, 10), (90, 140, 190, 255))
        d.ellipse((2, 12, 5, 15), (20, 20, 22, 255))
        d.ellipse((10, 12, 13, 15), (20, 20, 22, 255))
        save(img, "item/" + name)
        a.item_model(name)

    # Factorio rails: 1 stone, 1 steel plate and 1 iron stick make 2 rails. The placeable rail is the only rail item.
    a.table_recipe("rail", 2, ["S", "T", "I"], S="minecraft:cobblestone", T="steel_plate", I="iron_stick")
    a.table_recipe("train_stop", 1, ["CPC", "SSS"], C="circuit", P="small_pole", S="steel_plate")
    a.table_recipe("rail_signal", 1, [" R ", " G ", " S "], R="circuit", G="iron_plate", S="steel_plate")
    a.table_recipe("locomotive", 1, ["SSS", "SES", "WWW"], S="steel_plate", E="engine_unit", W="iron_gear")
    a.table_recipe("cargo_wagon", 1, ["I I", "III", "W W"], I="iron_plate", W="iron_gear")
    a.table_recipe("fluid_wagon", 1, ["P P", "PPP", "W W"], P="pipe", W="iron_gear")

    lang_path = a.ASSETS / "lang/en_us.json"
    import json
    lang = json.loads(lang_path.read_text())
    lang.update({
        "block.ferroworks.rail": "Rail", "block.ferroworks.train_stop": "Train Stop", "block.ferroworks.rail_signal": "Rail Signal",
        "item.ferroworks.locomotive": "Locomotive", "item.ferroworks.cargo_wagon": "Cargo Wagon", "item.ferroworks.fluid_wagon": "Fluid Wagon",
        "block.ferroworks.locomotive": "Locomotive", "block.ferroworks.cargo_wagon": "Cargo Wagon", "block.ferroworks.fluid_wagon": "Fluid Wagon",
        "technology.ferroworks.railway": "Railway", "technology.ferroworks.automated_rail_transportation": "Automated Rail Transportation",
        "message.ferroworks.help.rail": "Joins the rails next to it. Locomotives and wagons are put on rails",
        "message.ferroworks.help.train_stop": "Place it next to a rail and give it a name. Trains stop here when the name is in their schedule",
        "message.ferroworks.help.rail_signal": "Place it next to a rail, looking along the track. Trains that pass it stop while another train is in the stretch behind it",
        "message.ferroworks.help.locomotive": "Burns coal, wood, solid fuel or rocket fuel. Put it on a rail. It couples with rolling stock next to it",
        "message.ferroworks.help.cargo_wagon": "Holds 40 stacks. Put it on a rail. Inserters load and unload it while the train stands at a train stop",
        "message.ferroworks.help.fluid_wagon": "Holds 25 buckets. Put it on a rail. Pumps and pipes fill and empty it while the train stands at a train stop",
        "message.ferroworks.train.needs_rail": "Put it on a rail",
        "message.ferroworks.train.taken": "That rail is taken",
        "message.ferroworks.train.name": "Station name",
        "message.ferroworks.train.add_stop": "Add a stop",
        "message.ferroworks.train.set": "Set",
        "message.ferroworks.train.automatic": "Automatic",
        "message.ferroworks.train.manual": "Manual",
        "message.ferroworks.train.next": "Next stop",
        "message.ferroworks.train.schedule": "Schedule",
        "message.ferroworks.train.parked": "Stopped at a train stop",
        "message.ferroworks.train.not_parked": "Only loaded and unloaded at a train stop",
        "message.ferroworks.train.stop_parked": "A train with %s cars stands here",
        "message.ferroworks.train.stop_passing": "A train with %s cars is here",
        "message.ferroworks.train.stop_none": "No train here",
        "message.ferroworks.train.wait.time": "Wait",
        "message.ferroworks.train.wait.full": "Full cargo",
        "message.ferroworks.train.wait.empty": "Empty cargo",
        "message.ferroworks.train.wait.inactivity": "Inactive",
        "message.ferroworks.train.wait.circuit": "Circuit",
        "message.ferroworks.train.state.manual": "Manual",
        "message.ferroworks.train.state.no_schedule": "No schedule",
        "message.ferroworks.train.state.no_locomotive": "No locomotive",
        "message.ferroworks.train.state.no_fuel": "No fuel",
        "message.ferroworks.train.state.no_path": "No path to the stop",
        "message.ferroworks.train.state.no_stop": "No stop with that name",
        "message.ferroworks.train.state.waiting": "Waiting at the stop",
        "message.ferroworks.train.state.red_signal": "Waiting at a red signal",
        "message.ferroworks.train.state.moving": "On the way",
        "message.ferroworks.train.state.blocked": "Blocked by another train",
        "message.ferroworks.train.signal_green": "Green: the track behind it is free",
        "message.ferroworks.train.signal_red": "Red: another train is in the track behind it",
        "jei.ferroworks.info.railway": "Lay rails, which join each other. Put train stops next to the track and name them. Put a locomotive and wagons on the rails; cars next to each other couple. "
                                      "In the locomotive window add stops to the schedule, choose when it leaves each stop, and switch it to automatic. "
                                      "Inserters and pumps reach wagons only while the train stands at a train stop. Sneak-right-click a car to take it back.",
        "jei.ferroworks.info.rail_signal": "Rail signals divide the track into blocks. A signal is green while the stretch behind it is free and red while another train is there. "
                                          "Automated trains stop before a red signal and go on when it turns green. Wired to the circuit network, a red signal gives out the signal red.",
    })
    a.write(lang_path, lang)
