"""Checks the mod's assets: every JSON parses; every model/texture/sound referenced exists; every registered
block, item and sound has its files. Run: python3 tools/check_assets.py  (exit code 1 on problems)"""
import json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.join(HERE, "..", "src", "main", "resources")
A = os.path.join(RES, "assets", "playground")
SRC = os.path.join(HERE, "..", "src", "main", "java", "com", "playgroundmod")
errors = []


def exists(ns_path, kind, ext):
    ns, _, path = ns_path.partition(":") if ":" in ns_path else ("minecraft", "", ns_path)
    if ns != "playground":
        return True  # vanilla
    return os.path.exists(os.path.join(RES, "assets", ns, kind, path + ext))


for root, _, files in os.walk(RES):
    for f in files:
        if not f.endswith(".json"):
            continue
        p = os.path.join(root, f)
        try:
            data = json.load(open(p))
        except Exception as e:
            errors.append(f"bad json {p}: {e}")
            continue
        rel = os.path.relpath(p, A) if p.startswith(A) else ""
        if rel.startswith("models"):
            par = data.get("parent")
            if par and not par.startswith("minecraft:") and not par.startswith("builtin") and not exists(par, "models", ".json"):
                errors.append(f"{rel}: missing parent {par}")
            for k, t in data.get("textures", {}).items():
                if not t.startswith("#") and not exists(t, "textures", ".png"):
                    errors.append(f"{rel}: missing texture {t}")
        if rel.startswith("blockstates"):
            for v in data.get("variants", {}).values():
                for m in (v if isinstance(v, list) else [v]):
                    if not exists(m["model"], "models", ".json"):
                        errors.append(f"{rel}: missing model {m['model']}")

sounds = json.load(open(os.path.join(A, "sounds.json")))
for name, e in sounds.items():
    for s in e["sounds"]:
        n = s if isinstance(s, str) else s["name"]
        if not exists(n, "sounds", ".ogg"):
            errors.append(f"sounds.json {name}: missing {n}.ogg")

lang = json.load(open(os.path.join(A, "lang", "en_us.json")))
java = ""
for root, _, files in os.walk(SRC):
    for f in files:
        if f.endswith(".java"):
            java += open(os.path.join(root, f)).read()
for b in re.findall(r'deco\("([a-z_]+)"', java):
    for kind, path in (("blockstates", f"blockstates/{b}.json"), ("model", f"models/item/{b}.json"), ("tex", f"textures/block/{b}.png")):
        if not os.path.exists(os.path.join(A, path)):
            errors.append(f"block {b}: missing {path}")
    if f"block.playground.{b}" not in lang:
        errors.append(f"lang: block.playground.{b}")
for it in re.findall(r'reg\("([a-z_]+)", new ', java):
    if not os.path.exists(os.path.join(A, "models", "item", it + ".json")):
        errors.append(f"item {it}: missing model")
    if f"item.playground.{it}" not in lang:
        errors.append(f"lang: item.playground.{it}")
for s in re.findall(r'SoundEvent [A-Z_]+ = reg\("([a-z_]+)"\)', java):
    if s not in sounds:
        errors.append(f"sound {s} not in sounds.json")
for t in set(re.findall(r'id\("(textures/[a-z0-9_/]+\.png)"\)', java)):
    if not os.path.exists(os.path.join(A, t)):
        errors.append(f"java references missing {t}")
for prefix in re.findall(r'id\("(textures/entity/[a-z_]+_)" \+', java):
    pass
if not os.path.exists(os.path.join(A, "icon.png")):
    errors.append("missing icon.png")

if errors:
    print("\n".join(errors))
    sys.exit(1)
print("assets OK")
