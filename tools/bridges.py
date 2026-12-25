"""Recipes, guide steps and texts of the bridges to other mods. They are a file of their own, see bridges/."""
import shutil
from pathlib import Path

ID = "ferroworks_bridges"
ROOT = Path(__file__).resolve().parent.parent / "bridges/src/main/resources"


def only_with(mod):
    return {"neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": mod}]}


# One used fuel cell has given 8 GJ, as much as 200 mB of fissile fuel at Mekanism's 1 MJ (2.5 of its joules are one FE).
# The same count makes one uranium-235, which is enough for ten cells, 2,000 mB. The way back costs more, or nobody
# would need our centrifuges.
RECIPES = {
    "mekanism": {
        "oxidizing/fissile_fuel_from_uranium_235": {"type": "mekanism:oxidizing", "input": {"count": 1, "item": "ferroworks:uranium_235"},
                                                    "output": {"amount": 2000, "id": "mekanism:fissile_fuel"}},
        "oxidizing/nuclear_waste_from_used_fuel_cell": {"type": "mekanism:oxidizing", "input": {"count": 1, "item": "ferroworks:used_fuel_cell"},
                                                        "output": {"amount": 200, "id": "mekanism:nuclear_waste"}},
        "crystallizing/uranium_235": {"type": "mekanism:crystallizing", "input": {"amount": 5000, "chemical": "mekanism:fissile_fuel"},
                                      "output": {"count": 1, "id": "ferroworks:uranium_235"}},
    },
}

# Title, text, icon, the step before, and the items that count.
GUIDE = {
    "ae2": ("Orders from the network", "Put a pattern provider beside a machine. The machine makes what the patterns say, changes its recipe for that and gives the products back",
            "ae2:pattern_provider", "assembler", ["ae2:pattern_provider", "ae2:cable_pattern_provider"]),
    "mekanism": ("Steam for the neighbors", "Pressurized tubes join your pipes. Steam and sulfuric acid run both ways, and one unit of your steam is worth 75 of Mekanism's",
                 "mekanism:basic_pressurized_tube", "power", [f"mekanism:{k}_pressurized_tube" for k in ("basic", "advanced", "elite", "ultimate")]),
}


def write_all(a):
    shutil.rmtree(ROOT, ignore_errors=True)
    data, texts = ROOT / "data" / ID, {}
    for mod, recipes in RECIPES.items():
        for path, recipe in recipes.items():
            a.write(data / f"recipe/{path}.json", only_with(mod) | recipe)
    for mod, (title, about, icon, before, items) in GUIDE.items():
        key = f"advancement.{ID}.{mod}"
        texts |= {key: title, key + ".about": about}
        a.write(data / f"advancement/guide/{mod}.json", only_with(mod) | {
            "parent": f"{a.ID}:guide/{before}",
            "display": {"icon": {"id": icon}, "title": {"translate": key}, "description": {"translate": key + ".about"}},
            "criteria": {"has": {"trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": items}]}}}})
    # The tests need a room in their own name.
    (data / "structure").mkdir(parents=True)
    shutil.copy(a.DATA / a.ID / "structure/empty.nbt", data / "structure/empty.nbt")
    a.write(ROOT / "assets" / ID / "lang/en_us.json", texts)
