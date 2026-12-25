"""The part of assets.py that belongs to robots: the robots themselves, roboports and logistic chests.

The data on top is merged into the tables of assets.py. The functions get that module as `a`, because it cannot be imported from here.
"""
from PIL import Image, ImageDraw

# The same columns as in assets.py.
TECHNOLOGIES = {
    "robotics": ("Robotics", ["electric_engines", "batteries"], 1, 1, 75, 30, ["flying_robot_frame"], 0, 1),
}
ITEMS = {"flying_robot_frame": "Flying Robot Frame"}
# What productivity cards help with.
PARTS = {"flying_robot_frame"}
# Recipes of assemblers: output, count, seconds, ingredients
MADE = [
    ("flying_robot_frame", 1, 20, {"electric_engine_unit": 1, "battery": 2, "steel_plate": 1, "circuit": 3}),
]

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


def icons(a):
    a.save(a.pixels(FRAME, "2a2f38 58626f 8a94a2 b9c2cd 9fb4c4 dcecf4 2c3a4a 5ed8e8"), "item/flying_robot_frame")


def write_all(a):
    for step in (icons,):
        step(a)
