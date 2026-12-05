"""Texture + models for the glass bridge panes (tempered and fragile share one look). Run: python3 tools/gen_glass.py"""
import json, os
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "playground")
img = np.zeros((16, 16, 4), float)
img[:] = (170, 225, 228, 70)
for i in range(16):
    for j in range(16):
        # soft diagonal sheen
        if 3 <= (i + j) <= 5 or 9 <= (i + j) <= 10:
            img[j, i] = (235, 252, 255, 120)
# frame
img[0, :] = img[15, :] = (96, 140, 150, 210)
img[:, 0] = img[:, 15] = (96, 140, 150, 210)
img[1, 1:15] = (205, 240, 245, 150)
os.makedirs(os.path.join(ROOT, "textures/block"), exist_ok=True)
Image.fromarray(img.astype(np.uint8), "RGBA").save(os.path.join(ROOT, "textures/block/bridge_glass.png"))
for name in ("tempered_glass", "fragile_glass"):
    json.dump({"variants": {"": {"model": f"playground:block/{name}"}}}, open(os.path.join(ROOT, "blockstates", name + ".json"), "w"), indent=2)
    json.dump({"parent": "minecraft:block/cube_all", "textures": {"all": "playground:block/bridge_glass"}},
              open(os.path.join(ROOT, "models/block", name + ".json"), "w"), indent=2)
    json.dump({"parent": f"playground:block/{name}"}, open(os.path.join(ROOT, "models/item", name + ".json"), "w"), indent=2)
print("ok")
