"""Data of the abandoned factory ruins: where they stand, how often, and what their chests hold.

The buildings themselves are in Java (worldgen/RuinPiece.java). Run by assets.py.
"""

OVERWORLD, NETHER = "overworld_ruins", "nether_ruins"

# ruin: (biomes, spacing, separation, salt), distances in chunks
RUINS = {
    "abandoned_mining_outpost": (OVERWORLD, 30, 10, 61204713),
    "ruined_factory_compound": (OVERWORLD, 42, 16, 38412057),
    "ruined_industrial_portal": (OVERWORLD, 38, 14, 92751384),
    "nether_extraction_bunker": (NETHER, 26, 8, 47193026),
    "nether_relay_portal": (NETHER, 32, 10, 15836207),
}

NOTHING = "minecraft:empty"
FIRE_RESISTANCE = "minecraft:fire_resistance"

# chest: pools of (fewest rolls, most rolls, entries); an entry is (item, weight) or (item, weight, fewest, most).
# An item without a namespace is one of ours.
CHESTS = {
    "mining_outpost": [
        (3, 6, [("iron_plate", 10, 2, 8), ("copper_plate", 8, 2, 6), ("iron_gear", 8, 1, 5), ("circuit", 6, 1, 4),
                ("minecraft:coal", 8, 2, 8), ("magazine", 5, 2, 8), ("transport_belt", 4, 2, 8), ("burner_drill", 2)]),
        (0, 1, [("steel_plate", 3, 1, 3), ("red_science", 3, 1, 4), ("green_science", 2, 1, 3), (NOTHING, 4)]),
    ],
    "factory_compound": [
        (4, 7, [("steel_plate", 10, 2, 8), ("engine_unit", 6, 1, 4), ("advanced_circuit", 6, 1, 4), ("iron_gear", 5, 2, 8),
                ("pipe", 5, 2, 8), ("inserter", 4, 1, 3), ("green_science", 4, 1, 5), ("blue_science", 3, 1, 3)]),
        (0, 2, [("speed_card", 3), ("efficiency_card", 3), ("speed_card_2", 1), ("efficiency_card_2", 1), (NOTHING, 4)]),
        (0, 1, [("gun_turret", 2), ("laser_turret", 1), ("solar_panel", 2), (NOTHING, 7)]),
    ],
    "industrial_portal": [
        (3, 6, [("minecraft:obsidian", 10, 2, 6), ("minecraft:flint_and_steel", 4), ("pipe", 8, 2, 8), ("sulfur", 6, 1, 5),
                ("minecraft:quartz", 6, 2, 8), ("magazine", 5, 2, 8), ("minecraft:crying_obsidian", 3, 1, 3), ("minecraft:potion", 3)]),
        (0, 1, [("minecraft:potion", 1)]),
    ],
    "nether_bunker": [
        (3, 6, [("minecraft:quartz", 10, 3, 10), ("sulfur", 8, 2, 8), ("steel_plate", 7, 2, 6), ("advanced_circuit", 5, 1, 3),
                ("minecraft:blaze_powder", 5, 1, 4), ("minecraft:potion", 3), ("pipe", 4, 2, 6)]),
        (0, 1, [("minecraft:ancient_debris", 2), ("minecraft:netherite_scrap", 2), (NOTHING, 8)]),
    ],
    "nether_relay": [
        (3, 6, [("pipe", 10, 3, 10), ("fluid_pump", 4, 1, 2), ("red_wire", 6, 1, 4), ("green_wire", 6, 1, 4),
                ("arithmetic_combinator", 3), ("decider_combinator", 3), ("constant_combinator", 2),
                ("minecraft:obsidian", 6, 2, 6), ("minecraft:ender_pearl", 5, 1, 4)]),
        (0, 1, [("processing_unit", 2, 1, 2), (NOTHING, 6)]),
    ],
}


def between(low, high):
    return {"type": "minecraft:uniform", "min": low, "max": high}


def entry(mod, item, weight, *count):
    if item == NOTHING:
        return {"type": NOTHING, "weight": weight}
    made = {"type": "minecraft:item", "name": item if ":" in item else f"{mod}:{item}", "weight": weight}
    if count:
        made["functions"] = [{"function": "minecraft:set_count", "count": between(*count)}]
    elif item == "minecraft:potion":
        made["functions"] = [{"function": "minecraft:set_potion", "id": FIRE_RESISTANCE}]
    return made


def write_all(a):
    data = a.DATA / a.ID
    for ruin, (biomes, spacing, separation, salt) in RUINS.items():
        a.write(data / f"worldgen/structure/{ruin}.json", {
            "type": f"{a.ID}:ruin", "ruin": ruin, "biomes": f"#{a.ID}:has_structure/{biomes}",
            "spawn_overrides": {}, "step": "surface_structures"})
        a.write(data / f"worldgen/structure_set/{ruin}.json", {
            "placement": {"type": "minecraft:random_spread", "salt": salt, "separation": separation, "spacing": spacing},
            "structures": [{"structure": f"{a.ID}:{ruin}", "weight": 1}]})
    tags = data / "tags/worldgen/biome/has_structure"
    a.write(tags / f"{OVERWORLD}.json", {"values": ["#minecraft:is_overworld"], "remove": ["#minecraft:is_ocean", "#minecraft:is_river"]})
    a.write(tags / f"{NETHER}.json", {"values": ["#minecraft:is_nether"]})
    for chest, pools in CHESTS.items():
        a.write(data / f"loot_table/chests/{chest}.json", {
            "type": "minecraft:chest",
            "pools": [{"rolls": between(low, high), "entries": [entry(a.ID, *e) for e in entries]} for low, high, entries in pools]})
