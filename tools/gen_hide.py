"""Textures + models for Hide and Seek (maze door, maze exit, key, knife). Run: python3 tools/gen_hide.py"""
import json, os
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "playground")
rng = np.random.default_rng(10)

def save(img, rel):
    path = os.path.join(ROOT, rel); os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA" if img.shape[2] == 4 else "RGB").save(path)

def js(obj, rel):
    path = os.path.join(ROOT, rel); os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f: json.dump(obj, f, indent=2)

def door(base, trim, sign):
    img = np.zeros((16, 16, 3), float); img[:] = base
    img += rng.normal(0, 3, (16, 16, 1))
    img[0, :] = trim; img[-1, :] = trim; img[:, 0] = trim; img[:, -1] = trim
    for (y0, y1) in ((2, 7), (9, 14)):          # two recessed panels
        img[y0:y1, 3:13] -= 18
        img[y0, 3:13] -= 12; img[y1 - 1, 3:13] += 10
    if sign == "key":                           # brass keyhole plate
        img[7:10, 11:14] = (214, 178, 92); img[8, 12] = (40, 30, 20); img[9, 12] = (40, 30, 20)
    else:                                       # green EXIT bar with a white arrow
        img[7:10, 2:14] = (40, 170, 90)
        img[8, 4:11] = (240, 255, 240); img[7, 9] = img[9, 9] = (240, 255, 240)
    return img

save(door((236, 160, 184), (200, 120, 150), "key"), "textures/block/maze_door.png")
save(door((120, 205, 200), (70, 150, 150), "exit"), "textures/block/maze_exit.png")

def blank():
    return np.zeros((16, 16, 4), float)

key = blank()
gold, dark = (232, 196, 92, 255), (160, 120, 40, 255)
for y in range(3, 8):
    for x in range(2, 7):
        if (x - 4) ** 2 + (y - 5) ** 2 <= 5: key[y, x] = gold
key[5, 4] = (0, 0, 0, 0)
for i in range(6, 14):
    key[i - 1, i] = gold; key[i, i] = dark
key[12, 10] = key[13, 9] = gold; key[11, 12] = key[12, 11] = gold
save(key, "textures/item/maze_key.png")

knife = blank()
for i in range(4, 14):          # blade along the diagonal
    knife[15 - i - 1, i] = (215, 220, 228, 255)
    knife[15 - i, i] = (160, 166, 176, 255)
    if i > 5: knife[15 - i - 1, i - 1] = (240, 244, 250, 255)
knife[11, 4] = knife[12, 4] = knife[11, 3] = (60, 60, 64, 255)   # guard
for i in range(0, 4):           # pink handle
    knife[12 + (i if i < 3 else 2), 3 - i if i < 3 else 0] = (232, 92, 140, 255)
knife[13, 2] = knife[14, 1] = (180, 60, 100, 255)
save(knife, "textures/item/knife.png")

for b in ("maze_door", "maze_exit"):
    js({"variants": {"": {"model": f"playground:block/{b}"}}}, f"blockstates/{b}.json")
    js({"parent": "minecraft:block/cube_all", "textures": {"all": f"playground:block/{b}"}}, f"models/block/{b}.json")
    js({"parent": f"playground:block/{b}"}, f"models/item/{b}.json")
js({"parent": "minecraft:item/generated", "textures": {"layer0": "playground:item/maze_key"}}, "models/item/maze_key.json")
js({"parent": "minecraft:item/handheld", "textures": {"layer0": "playground:item/knife"}}, "models/item/knife.json")
print("hide assets written")
