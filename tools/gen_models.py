"""Writes blockstates, block/item models (incl. the 3D gun models), sounds.json and lang/en_us.json.
Run: python3 tools/gen_models.py
Block and sound lists are read from the Java sources so new entries are picked up automatically.
"""
import json
import os
import re

HERE = os.path.dirname(__file__)
SRC = os.path.join(HERE, "..", "src", "main", "java", "com", "playgroundmod")
ROOT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "playground")


def write(rel, obj):
    path = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def blocks():
    src = open(os.path.join(SRC, "block", "ModBlocks.java")).read()
    return re.findall(r'deco\("([a-z_]+)"', src)


def sounds():
    src = open(os.path.join(SRC, "ModSounds.java")).read()
    return re.findall(r'reg\("([a-z_]+)"\)', src)


def title(name):
    return " ".join(w.capitalize() for w in name.split("_"))


# ---------------------------------------------------------------- guns
def sw(i):
    """UV rect of swatch i in the 32x32 atlas (8 per row, 4px = 2 UV units)."""
    u, v = (i % 8) * 2, (i // 8) * 2
    return [u + 0.25, v + 0.25, u + 1.75, v + 1.75]


def el(frm, to, swatch, rot=None, name=None, faces=None):
    e = {"from": frm, "to": to, "faces": {}}
    for f in ("north", "south", "east", "west", "up", "down"):
        s = (faces or {}).get(f, swatch)
        e["faces"][f] = {"uv": sw(s), "texture": "#0"}
    if rot:
        e["rotation"] = rot
    if name:
        e["name"] = name
    return e


# Rifle swatches: 0 matte black, 1 dark grey, 2 grey, 3 light grey, 4 metal highlight, 5 deepest black,
# 6 red dot, 7 tan, 8 polymer, 9 chrome, 10 very dark, 11 olive
def rifle():
    E = [
        el([7.6, 10.1, -4.5], [8.4, 10.9, -1.5], 2, name="barrel_tip"),
        el([7.25, 9.75, -6], [8.75, 11.25, -4.5], 5, name="muzzle_brake", faces={"north": 10}),
        el([7.7, 9.3, -1.5], [8.3, 9.9, 1], 1, name="gas_tube"),
        el([6.75, 8.6, -1.5], [9.25, 11.4, 6.5], 0, name="handguard"),
        el([6.6, 9.4, -0.8], [6.75, 10.6, 5.8], 1, name="vent_l"),
        el([9.25, 9.4, -0.8], [9.4, 10.6, 5.8], 1, name="vent_r"),
        el([7.1, 11.4, -1.5], [8.9, 12.0, 13.5], 2, name="top_rail"),
        el([7.3, 12.0, -0.5], [8.7, 13.4, 0.3], 0, name="front_sight"),
        el([7.0, 8.0, 6.5], [9.0, 11.4, 13.5], 8, name="upper_receiver"),
        el([7.1, 7.0, 6.8], [8.9, 8.0, 12.5], 1, name="lower_receiver"),
        el([9.0, 10.2, 8.0], [9.35, 10.9, 10.5], 4, name="ejection_port"),
        el([9.0, 9.0, 11.5], [9.6, 9.5, 12.5], 3, name="selector"),
        el([7.4, 10.6, 13.5], [8.6, 11.2, 14.5], 2, name="charging_handle"),
        el([7.2, 4.2, 7.4], [8.8, 7.0, 9.6], 0, name="mag_top"),
        el([7.2, 1.6, 7.6], [8.8, 4.5, 9.8], 0, rot={"angle": 22.5, "axis": "x", "origin": [8, 4.2, 8.6]}, name="mag_bottom"),
        el([7.15, 1.2, 7.6], [8.85, 1.8, 9.8], 5, rot={"angle": 22.5, "axis": "x", "origin": [8, 4.2, 8.6]}, name="mag_base"),
        el([7.55, 7.0, 10.0], [8.45, 7.3, 12.2], 1, name="trigger_guard"),
        el([7.85, 7.2, 10.6], [8.15, 7.9, 10.9], 4, name="trigger"),
        el([7.25, 3.6, 12.0], [8.75, 7.2, 13.6], 0, rot={"angle": -22.5, "axis": "x", "origin": [8, 7, 12.6]}, name="grip"),
        el([7.6, 9.6, 13.5], [8.4, 10.6, 15.5], 2, name="buffer_tube"),
        el([7.1, 8.6, 15.0], [8.9, 11.2, 19.5], 0, name="stock"),
        el([7.3, 7.6, 17.0], [8.7, 8.6, 19.5], 1, name="stock_cheek_low"),
        el([7.0, 7.4, 19.5], [9.0, 11.4, 20.2], 5, name="butt_pad"),
        el([7.25, 12.0, 8.2], [8.75, 13.8, 11.0], 0, name="optic_body"),
        el([7.5, 12.3, 8.0], [8.5, 13.5, 8.2], 6, name="optic_lens"),
        el([7.5, 12.3, 11.0], [8.5, 13.5, 11.2], 9, name="optic_rear"),
        el([7.4, 7.4, 1.0], [8.6, 8.6, 3.0], 1, name="foregrip_mount"),
        el([7.5, 5.0, 1.4], [8.5, 7.4, 2.6], 0, name="foregrip"),
        el([6.4, 9.6, 2.5], [6.75, 10.4, 4.5], 9, name="flashlight"),
    ]
    return E


def pistol():
    # 0 gold, 1 light gold, 2 dark gold, 3 black, 4 dark grey, 5 burgundy, 6 white, 7 bronze
    E = [
        el([7.55, 10.0, -1.0], [8.45, 11.4, 8.5], 0, name="barrel", faces={"north": 3}),
        el([7.3, 11.4, -0.6], [8.7, 11.7, 8.5], 1, name="rib"),
        el([7.7, 11.7, -0.6], [8.3, 12.3, 0.2], 1, name="front_sight"),
        el([7.6, 9.4, 0.5], [8.4, 10.0, 7.0], 2, name="ejector_rod"),
        el([6.9, 8.8, 8.5], [9.1, 11.8, 11.6], 4, name="cylinder", faces={"north": 2, "south": 2}),
        el([6.8, 9.6, 8.9], [9.2, 11.0, 11.2], 3, name="cylinder_flutes"),
        el([7.25, 8.4, 8.0], [8.75, 12.0, 14.0], 0, name="frame"),
        el([7.2, 10.0, 11.8], [8.8, 11.0, 13.0], 1, name="engraving"),
        el([7.7, 12.0, 12.5], [8.3, 13.2, 14.0], 2, rot={"angle": 22.5, "axis": "x", "origin": [8, 12, 13.5]}, name="hammer"),
        el([7.6, 7.4, 9.8], [8.4, 7.8, 12.6], 0, name="trigger_guard"),
        el([7.6, 7.8, 9.8], [8.4, 8.4, 10.2], 0, name="guard_front"),
        el([7.85, 7.8, 11.0], [8.15, 8.5, 11.3], 6, name="trigger"),
        el([7.3, 3.4, 12.2], [8.7, 8.6, 14.4], 3, rot={"angle": -22.5, "axis": "x", "origin": [8, 8.4, 13.2]}, name="grip"),
        el([7.2, 4.4, 12.6], [8.8, 7.4, 13.8], 5, rot={"angle": -22.5, "axis": "x", "origin": [8, 8.4, 13.2]}, name="grip_panel"),
        el([7.25, 2.9, 12.2], [8.75, 3.5, 14.4], 1, rot={"angle": -22.5, "axis": "x", "origin": [8, 8.4, 13.2]}, name="grip_cap"),
    ]
    return E


def gun_model(tex, elements, long_gun):
    if long_gun:
        display = {
            "thirdperson_righthand": {"rotation": [180, 0, 0], "translation": [0, -1.0, 3.5], "scale": [0.85, 0.85, 0.85]},
            "thirdperson_lefthand": {"rotation": [180, 0, 0], "translation": [0, -1.0, 3.5], "scale": [0.85, 0.85, 0.85]},
            "firstperson_righthand": {"rotation": [0, 4, 0], "translation": [-1.5, 1.6, -3.2], "scale": [0.75, 0.75, 0.75]},
            "firstperson_lefthand": {"rotation": [0, -4, 0], "translation": [1.5, 1.6, -3.2], "scale": [0.75, 0.75, 0.75]},
            "gui": {"rotation": [0, -90, 0], "translation": [0.6, -0.6, 0], "scale": [0.6, 0.6, 0.6]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.45, 0.45, 0.45]},
            "fixed": {"rotation": [0, -90, 0], "translation": [0, 0, 0], "scale": [0.8, 0.8, 0.8]},
            "head": {"rotation": [0, -90, 0], "translation": [0, 8, 0], "scale": [0.8, 0.8, 0.8]},
        }
    else:
        display = {
            "thirdperson_righthand": {"rotation": [180, 0, 0], "translation": [0, -0.5, 2.6], "scale": [0.75, 0.75, 0.75]},
            "thirdperson_lefthand": {"rotation": [180, 0, 0], "translation": [0, -0.5, 2.6], "scale": [0.75, 0.75, 0.75]},
            "firstperson_righthand": {"rotation": [0, 5, 0], "translation": [-1.5, 2.6, -2.5], "scale": [0.85, 0.85, 0.85]},
            "firstperson_lefthand": {"rotation": [0, -5, 0], "translation": [1.5, 2.6, -2.5], "scale": [0.85, 0.85, 0.85]},
            "gui": {"rotation": [0, -90, 0], "translation": [-0.8, 0.2, 0], "scale": [0.95, 0.95, 0.95]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
            "fixed": {"rotation": [0, -90, 0], "translation": [0, 0, 0], "scale": [1.0, 1.0, 1.0]},
        }
    return {
        "credit": "The Playground - generated by tools/gen_models.py",
        "texture_size": [32, 32],
        "textures": {"0": "playground:item/" + tex, "particle": "playground:item/" + tex},
        "elements": elements,
        "display": display,
    }


ITEM_NAMES = {
    "guard_rifle": "Guard Rifle",
    "conductor_pistol": "The Conductor's Revolver",
    "rifle_magazine": "Rifle Magazine",
    "pistol_rounds": "Revolver Rounds",
    "invitation_card": "Invitation Card",
    "gold_chip": "Gold Prize Chip",
}

BLOCK_NAMES = {
    "dorm_tile": "Dormitory Tile", "dorm_wall": "Dormitory Wall", "bunk_frame": "Bunk Frame",
    "bunk_mattress": "Bunk Mattress", "ceiling_light": "Ceiling Light", "sky_mural": "Painted Sky",
    "cloud_mural": "Painted Cloud", "playground_mural": "Playground Mural", "court_sand": "Court Sand",
    "court_line": "Court Line", "field_dirt": "Field Dirt", "village_wall": "Village Wall",
    "village_roof": "Village Roof", "facility_concrete": "Facility Concrete", "facility_door": "Facility Door",
    "control_panel": "Control Panel", "neon_pink": "Pink Neon", "neon_teal": "Teal Neon", "gold_panel": "Gold Panel",
    "asphalt": "Asphalt", "road_line": "Road Line", "city_window": "Lit Window", "subway_tile": "Subway Tile",
}


def main():
    for b in blocks():
        write(f"blockstates/{b}.json", {"variants": {"": {"model": f"playground:block/{b}"}}})
        write(f"models/block/{b}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"playground:block/{b}"}})
        write(f"models/item/{b}.json", {"parent": f"playground:block/{b}"})
    for it in ("rifle_magazine", "pistol_rounds", "invitation_card", "gold_chip"):
        write(f"models/item/{it}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"playground:item/{it}"}})
    write("models/item/guard_rifle.json", gun_model("guard_rifle", rifle(), True))
    write("models/item/conductor_pistol.json", gun_model("conductor_pistol", pistol(), False))

    snd = {}
    for s in sounds():
        entry = {"sounds": [{"name": f"playground:{s}"}], "subtitle": f"subtitles.playground.{s}"}
        if s in ("pip_song", "waltz", "music_box", "announce", "alarm", "bell"):
            entry["sounds"][0]["stream"] = s in ("waltz",)
        snd[s] = entry
    write("sounds.json", snd)

    lang = {
        "itemGroup.playground.main": "The Playground",
        "entity.playground.contestant": "Contestant",
        "entity.playground.guard": "Masked Guard",
        "entity.playground.staff": "Staff",
        "entity.playground.doll": "Miss Pip",
        "entity.playground.car": "Car",
        "key.categories.playground": "The Playground",
        "key.playground.reload": "Reload",
        "key.playground.skip": "Skip cutscene",
    }
    for k, v in ITEM_NAMES.items():
        lang[f"item.playground.{k}"] = v
    for b in blocks():
        lang[f"block.playground.{b}"] = BLOCK_NAMES.get(b, title(b))
    subs = {
        "rifle_shot": "Rifle fires", "pistol_shot": "Revolver fires", "reload": "Reloading", "dry_fire": "Click",
        "pip_song": "Miss Pip sings", "pip_scan": "Miss Pip turns", "bell": "Bell rings", "alarm": "Alarm",
        "announce": "Loudspeaker chimes", "music_box": "Music box plays", "waltz": "Waltz plays", "drum": "Drum",
        "coin_rain": "Coins pour", "heartbeat": "Heartbeat", "whoosh": "Whoosh", "sting": "Sting",
    }
    for s in sounds():
        lang[f"subtitles.playground.{s}"] = subs.get(s, title(s))
    # Keep any keys other people added to the lang file.
    path = os.path.join(ROOT, "lang", "en_us.json")
    if os.path.exists(path):
        old = json.load(open(path))
        for k, v in old.items():
            lang.setdefault(k, v)
    write("lang/en_us.json", dict(sorted(lang.items())))


if __name__ == "__main__":
    main()
