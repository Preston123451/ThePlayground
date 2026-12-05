"""Generates every texture of The Playground: entity skins, Miss Pip, the car, blocks and flat items.
Run: python3 tools/gen_textures.py   (deterministic; re-running overwrites the same files)
"""
import os
import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "playground")
rng = np.random.default_rng(456)


def save(img, rel):
    path = os.path.join(ROOT, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA").save(path)
    print("wrote", rel)


def hexc(h, a=255):
    h = h.lstrip("#")
    return np.array([int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a], float)


def shade(c, f):
    c = np.array(c, float).copy()
    c[:3] = c[:3] * f
    return c


def mix(a, b, t):
    return np.array(a, float) * (1 - t) + np.array(b, float) * t


# ---------------------------------------------------------------- box-UV painting
class Canvas:
    def __init__(self, w, h):
        self.img = np.zeros((h, w, 4), float)

    def px(self, x, y, c):
        if 0 <= y < self.img.shape[0] and 0 <= x < self.img.shape[1]:
            self.img[y, x] = c

    def rect(self, x, y, w, h, c):
        self.img[y:y + h, x:x + w] = c

    def box(self, u, v, w, h, d, paint):
        """paint(face, lx, ly, fw, fh) -> RGBA or None. Faces: top bottom right front left back."""
        faces = {
            "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
            "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
            "left": (u + d + w, v + d, d, h), "back": (u + d + w + d, v + d, w, h),
        }
        for name, (fx, fy, fw, fh) in faces.items():
            for ly in range(fh):
                for lx in range(fw):
                    c = paint(name, lx, ly, fw, fh)
                    if c is not None:
                        self.px(fx + lx, fy + ly, c)


def noisy(c, amt=6, alpha=None):
    n = rng.normal(0, amt)
    out = np.array(c, float).copy()
    out[:3] += n
    if alpha is not None:
        out[3] = alpha
    return out


# ---------------------------------------------------------------- humans
SKIN_TONES = ["#f5d3b8", "#eac09b", "#d9a47c", "#c68a5e", "#a86b44", "#8a5333", "#6b3d24", "#f0c9a8"]
HAIR = ["#1b1714", "#2b201a", "#3b2a1e", "#5a3b22", "#8a6a3c", "#b8b2a8", "#e8e2d8", "#6e1e1a", "#2a2a33", "#c9a15a"]
TRACK = hexc("#2c8c8a")
TRACK_DARK = hexc("#1f6b69")
WHITE = hexc("#f2f2ee")


def face_paint(skin, hair, style, eye="#2a1d14", glasses=False, beard=None, lips=None, age=0.0):
    """Returns a paint fn for the 8x8x8 head base layer."""
    skin_c, hair_c = hexc(skin), hexc(hair)

    def paint(face, x, y, w, h):
        base = noisy(skin_c, 3)
        # Soft shading toward the bottom/jaw.
        base = shade(base, 1.0 - 0.04 * (y / 8))
        if face == "top":
            return noisy(hair_c, 5) if style != "bald" else noisy(shade(skin_c, 0.95), 3)
        if face == "bottom":
            return shade(base, 0.85)
        if face == "back":
            if style == "bald":
                return base if y > 1 else noisy(hair_c, 4) if age < 0.5 else base
            cut = {"short": 5, "long": 8, "bun": 6, "buzz": 4, "bob": 7, "bald": 0, "ponytail": 8}[style]
            return noisy(hair_c, 5) if y < cut else base
        if face in ("left", "right"):
            if style == "bald":
                return base
            cut = {"short": 3, "long": 8, "bun": 3, "buzz": 2, "bob": 6, "ponytail": 3}[style]
            edge = (x >= 5) if face == "right" else (x <= 2)
            if y < 2 or (y < cut and edge) or (style in ("long", "bob") and y < cut and (x >= 3 if face == "right" else x <= 4)):
                return noisy(hair_c, 5)
            if y == 4 and (x == 3 if face == "right" else x == 4):
                return shade(base, 0.85)  # ear
            if beard and y >= 5:
                return noisy(hexc(beard), 4)
            return base
        # front
        fringe = {"short": 1, "long": 2, "bun": 1, "buzz": 1, "bob": 2, "bald": 0, "ponytail": 1}[style]
        if y < fringe or (style in ("long", "bob") and (x == 0 or x == 7) and y < 7):
            return noisy(hair_c, 5)
        if style == "short" and y == 1 and x in (0, 1, 6, 7):
            return noisy(hair_c, 5)
        if y == 2 and x in (1, 2, 5, 6):
            return shade(hexc(hair), 1.1) if age < 0.6 else hexc("#9a948a")  # brows
        if y == 3:
            if x in (1, 5):
                return WHITE
            if x in (2, 6):
                return hexc(eye)
        if glasses and y in (3, 4) and x in (0, 3, 4, 7):
            return hexc("#202020")
        if glasses and y == 3 and x in (1, 2, 5, 6):
            pass
        if y == 4 and x in (3, 4):
            return shade(base, 0.88)  # nose
        if beard and (y >= 5 and (y == 7 or x in (0, 1, 6, 7) or y == 6 and x not in (3, 4))):
            return noisy(hexc(beard), 4)
        if y == 6 and x in (3, 4):
            return hexc(lips) if lips else shade(base, 0.72)
        if age > 0.6 and y == 5 and x in (1, 6):
            return shade(base, 0.9)  # wrinkles
        return base
    return paint


def hat_layer_hair(hair, style):
    hair_c = hexc(hair)

    def paint(face, x, y, w, h):
        if style in ("bald", "buzz"):
            return None
        if face == "top":
            return noisy(shade(hair_c, 1.08), 6) if (x + y) % 3 else None
        if face == "back":
            lim = {"short": 3, "long": 8, "bun": 4, "bob": 6, "ponytail": 8}[style]
            if style == "ponytail" and 3 <= x <= 4:
                return noisy(hair_c, 6)
            return noisy(shade(hair_c, 1.05), 6) if y < lim and (x + y) % 2 == 0 else None
        if face in ("left", "right"):
            lim = {"short": 2, "long": 7, "bun": 2, "bob": 6, "ponytail": 2}[style]
            return noisy(hair_c, 6) if y < lim and (x + 2 * y) % 3 == 0 else None
        if face == "front":
            return noisy(shade(hair_c, 1.1), 6) if y == 0 and x % 2 == 0 else None
        return None
    return paint


def tracksuit_body(number_seed, zip_col=None):
    digits = rng.integers(0, 3, size=(3, 4))

    def paint(face, x, y, w, h):
        c = noisy(TRACK, 4)
        c = shade(c, 1.0 - 0.06 * (y / 12))
        if face == "front":
            if x in (3, 4) and y < 11:
                return noisy(shade(TRACK, 0.86), 3)  # zip line
            if y == 0 and x in (2, 3, 4, 5):
                return noisy(WHITE, 3)  # collar
            # number patch
            if 1 <= y <= 3 and 5 <= x <= 7:
                if y == 2 and x == 6:
                    return hexc("#222222")
                if (y in (1, 3)) and x == 6 and digits[y - 1, 0]:
                    return hexc("#333333")
                return noisy(WHITE, 2)
            if y == 11:
                return noisy(shade(TRACK, 0.8), 3)  # waistband
        if face in ("right", "left") and x == 1:
            return noisy(WHITE, 3)  # side stripe
        if face == "back":
            if y == 0 and 2 <= x <= 5:
                return noisy(WHITE, 3)
            if 2 <= y <= 6 and 2 <= x <= 5:
                # big number area on the back
                if (x in (2, 5) and y in (3, 5)) or (y in (2, 4, 6) and x in (3, 4)):
                    return hexc("#f6f6f0")
            if y == 11:
                return noisy(shade(TRACK, 0.8), 3)
        if face == "bottom":
            return noisy(shade(TRACK, 0.7), 3)
        return c
    return paint


def tracksuit_arm(skin):
    def paint(face, x, y, w, h):
        if y >= 11 or face == "bottom":
            return noisy(hexc(skin), 3)
        if y == 10:
            return noisy(shade(TRACK, 0.82), 3)  # cuff
        if face == "right" and x in (1, 2):
            return noisy(WHITE, 3)  # stripe on the outside
        if face == "top":
            return noisy(TRACK, 4)
        return noisy(shade(TRACK, 1.0 - 0.05 * y / 12), 4)
    return paint


def tracksuit_arm_left(skin):
    def paint(face, x, y, w, h):
        if y >= 11 or face == "bottom":
            return noisy(hexc(skin), 3)
        if y == 10:
            return noisy(shade(TRACK, 0.82), 3)
        if face == "left" and x in (1, 2):
            return noisy(WHITE, 3)
        return noisy(shade(TRACK, 1.0 - 0.05 * y / 12), 4)
    return paint


def tracksuit_leg(outer):
    def paint(face, x, y, w, h):
        if face == "bottom":
            return hexc("#d8d8d2")
        if y >= 10:
            c = noisy(WHITE, 4)
            if y == 11:
                return hexc("#cfcfc8")
            if face == "front" and y == 10 and x in (1, 2):
                return hexc("#bdbdb6")
            return c
        if y == 9:
            return noisy(shade(TRACK, 0.82), 3)
        if face == outer and x in (1, 2):
            return noisy(WHITE, 3)
        return noisy(shade(TRACK, 0.95 - 0.06 * y / 12), 4)
    return paint


def jacket_overlay():
    def paint(face, x, y, w, h):
        if face == "front" and y == 0 and x in (1, 2, 5, 6):
            return noisy(WHITE, 3)  # collar flaps stand out
        if face == "front" and y == 11 and x % 2 == 0:
            return noisy(shade(TRACK, 0.7), 2, 200)
        return None
    return paint


def player_skin(head, hat, body, rarm, larm, rleg, lleg, jacket=None, rarm_o=None, larm_o=None, rleg_o=None, lleg_o=None):
    c = Canvas(64, 64)
    c.box(0, 0, 8, 8, 8, head)
    if hat:
        c.box(32, 0, 8, 8, 8, hat)
    c.box(16, 16, 8, 12, 4, body)
    c.box(40, 16, 4, 12, 4, rarm)
    c.box(32, 48, 4, 12, 4, larm)
    c.box(0, 16, 4, 12, 4, rleg)
    c.box(16, 48, 4, 12, 4, lleg)
    if jacket:
        c.box(16, 32, 8, 12, 4, jacket)
    if rarm_o:
        c.box(40, 32, 4, 12, 4, rarm_o)
    if larm_o:
        c.box(48, 48, 4, 12, 4, larm_o)
    if rleg_o:
        c.box(0, 32, 4, 12, 4, rleg_o)
    if lleg_o:
        c.box(0, 48, 4, 12, 4, lleg_o)
    return c.img


CONTESTANTS = [
    # skin, hair, style, eye, glasses, beard, lips, age
    (0, 0, "short", "#2a1d14", False, None, None, 0.3),
    (2, 1, "long", "#2a1d14", False, None, "#b4615c", 0.3),
    (4, 0, "buzz", "#1c120c", False, "#1b1714", None, 0.4),
    (1, 3, "short", "#3a5a7a", False, None, None, 0.2),     # Tomas (variant 3)
    (5, 0, "bob", "#1c120c", True, None, "#8c4a44", 0.4),
    (3, 1, "ponytail", "#2a1d14", False, None, "#a95c55", 0.25),  # Mae (5)
    (0, 6, "bun", "#3a3030", True, None, "#b07070", 0.9),  # Grandma Sun (6)
    (6, 0, "short", "#1c120c", False, "#1b1714", None, 0.5),
    (2, 7, "long", "#356b3c", False, None, "#9c3b3b", 0.35),  # Iris (8)
    (1, 9, "bob", "#3a5a7a", False, None, "#c0392b", 0.3),     # Ruby (9)
    (3, 4, "short", "#2a1d14", True, None, None, 0.3),         # Lucky (10)
    (7, 5, "bald", "#2a1d14", True, "#b8b2a8", None, 0.85),
    (4, 1, "buzz", "#1c120c", False, "#2b201a", None, 0.45),   # Viktor (12)
    (5, 2, "short", "#2a1d14", False, None, None, 0.2),
    (6, 0, "buzz", "#1c120c", False, None, None, 0.5),         # Sergeant (14)
    (0, 0, "short", "#111111", False, None, None, 0.25),       # Jun (15)
]


def contestant(i):
    sk, hr, style, eye, gl, beard, lips, age = CONTESTANTS[i]
    skin = SKIN_TONES[sk]
    hair = HAIR[hr]
    if age > 0.8 and hr not in (5, 6):
        hair = "#b8b2a8"
    return player_skin(
        face_paint(skin, hair, style, eye, gl, beard, lips, age), hat_layer_hair(hair, style),
        tracksuit_body(i), tracksuit_arm(skin), tracksuit_arm_left(skin),
        tracksuit_leg("right"), tracksuit_leg("left"), jacket=jacket_overlay())


# ---------------------------------------------------------------- guards
CRIMSON = hexc("#a3122f")
CRIMSON_D = hexc("#7c0c22")
BLACK = hexc("#141416")
SUITS = {
    "spade": ["..#..", ".###.", "#####", "#.#.#", "..#.."],
    "club": [".###.", ".###.", "#####", "##.##", "..#.."],
    "diamond": ["..#..", ".###.", "#####", ".###.", "..#.."],
}


def guard(kind):
    sym = SUITS[kind]
    trim = hexc("#e9c46a") if kind == "diamond" else hexc("#2a2a2e")

    def head(face, x, y, w, h):
        if face == "front":
            # Mesh mask: black with a fine diamond grid sheen.
            c = hexc("#0f0f12") if (x + y) % 2 else hexc("#1d1d22")
            if y == 0 or y == 7 or x == 0 or x == 7:
                c = hexc("#2b2b31")
            sx, sy = x - 1, y - 1
            if 0 <= sx < 5 and 0 <= sy < 5 and sym[sy][sx] == "#":
                return hexc("#f4f4f4") if kind != "diamond" else hexc("#f7e7b0")
            return c
        return noisy(CRIMSON_D, 4)

    def hood(face, x, y, w, h):
        if face == "front":
            if y == 0 or x == 0 or x == 7:
                return noisy(CRIMSON, 4)
            return None
        if face == "bottom":
            return None
        c = noisy(CRIMSON, 5)
        if face in ("left", "right") and y == 7:
            return noisy(CRIMSON_D, 3)
        if face == "back" and x in (3, 4) and y > 1:
            return noisy(CRIMSON_D, 3)  # seam
        return c

    def body(face, x, y, w, h):
        c = noisy(shade(CRIMSON, 1.0 - 0.08 * y / 12), 5)
        if y == 7 or y == 8:
            if face == "front" and x in (3, 4) and y == 7:
                return trim if kind == "diamond" else hexc("#8a8a90")  # buckle
            return noisy(BLACK, 3)  # belt
        if face == "front":
            if x in (3, 4) and y < 7:
                return noisy(CRIMSON_D, 3)  # zip
            if y == 2 and x in (1, 2) and kind != "spade":
                return noisy(hexc("#d9d9d9"), 3)  # chest badge
            if kind == "diamond" and y == 0:
                return trim
            if x in (1, 6) and y in (3, 4):
                return noisy(CRIMSON_D, 3)  # pocket flaps
        if face == "back" and 1 <= y <= 5 and 2 <= x <= 5:
            sx, sy = x - 2, y - 1
            if sy < 5 and sx < 4 and sym[sy][min(4, sx + (1 if sx >= 2 else 0))] == "#":
                return noisy(CRIMSON_D, 2)
        return c

    def arm(face, x, y, w, h):
        if y >= 9 or face == "bottom":
            return noisy(BLACK, 3)  # gloves
        if kind == "diamond" and y == 8:
            return trim
        return noisy(shade(CRIMSON, 1.0 - 0.07 * y / 12), 5)

    def leg(face, x, y, w, h):
        if y >= 9 or face == "bottom":
            c = noisy(BLACK, 3)
            if y == 9:
                c = noisy(hexc("#26262b"), 2)
            return c
        return noisy(shade(CRIMSON, 0.95 - 0.07 * y / 12), 5)

    def collar(face, x, y, w, h):
        if face == "front" and y == 0:
            return trim if kind == "diamond" else noisy(CRIMSON_D, 3)
        if face in ("left", "right") and 3 <= y <= 5 and x == 1:
            return noisy(BLACK, 2)  # radio strap
        return None

    return player_skin(head, hood, body, arm, arm, leg, leg, jacket=collar)


# ---------------------------------------------------------------- staff
def suit_skin(skin, hair, style, suit, shirt, tie, mask=None, cap=None, robe=False, ears=None):
    suit_c, shirt_c, tie_c = hexc(suit), hexc(shirt), hexc(tie)
    base_face = face_paint(skin, hair, style)

    def head(face, x, y, w, h):
        if mask is not None and face == "front":
            return mask(x, y)
        return base_face(face, x, y, w, h)

    def hat(face, x, y, w, h):
        if cap and face != "bottom":
            if face == "top":
                return noisy(hexc(cap), 3)
            if y <= 2:
                return noisy(hexc(cap), 3) if not (face == "front" and y == 2) else hexc("#0b0b0b")
            return None
        if ears and face in ("top", "left", "right", "front"):
            return ears(face, x, y)
        return hat_layer_hair(hair, style)(face, x, y, w, h)

    def body(face, x, y, w, h):
        c = noisy(shade(suit_c, 1.0 - 0.07 * y / 12), 4)
        if face == "front":
            if robe:
                if abs(x - 3.5) < 0.6 + y * 0.25 and y < 6:
                    return noisy(shirt_c, 3)
                if y == 6 or y == 7:
                    return noisy(hexc("#e0b04a"), 3)  # sash
                return noisy(shade(suit_c, 1.0 + 0.08 * ((x + y) % 2)), 3)
            v = abs(x - 3.5)
            if y < 6 and v < 2.6 - y * 0.35 + 0.8:
                if x in (3, 4) and 1 <= y <= 6:
                    return noisy(tie_c, 3)
                return noisy(shirt_c, 3)
            if y in (8, 9) and x in (3, 4):
                return noisy(shade(suit_c, 0.8), 2)  # button
            if y == 3 and x == 1:
                return hexc("#f0f0f0")  # pocket square
        return c

    def arm(face, x, y, w, h):
        if y >= 11 or face == "bottom":
            return noisy(hexc(skin), 3) if not robe else noisy(hexc(skin), 3)
        if y == 10 and not robe:
            return noisy(shirt_c, 3)  # cuff
        return noisy(shade(suit_c, 1.0 - 0.06 * y / 12), 4)

    def leg(face, x, y, w, h):
        if y >= 11 or face == "bottom":
            return hexc("#101010") if not robe else hexc("#3a2a12")
        if robe and y < 7:
            return noisy(suit_c, 4)
        return noisy(shade(suit_c, 0.85 if not robe else 0.9), 4)

    def lapel(face, x, y, w, h):
        if robe or face != "front":
            return None
        if y < 6 and (x == 1 or x == 6) and y > 0:
            return noisy(shade(suit_c, 0.85), 2)
        return None

    return player_skin(head, hat, body, arm, arm, leg, leg, jacket=lapel)


def gold_mask(x, y):
    gold = hexc("#d9ae4a")
    if y in (3,) and x in (1, 2, 5, 6):
        return hexc("#151008")  # eye slits
    if (x in (0, 7) and y in (1, 2)) or (y == 0):
        return noisy(hexc("#f1d37a"), 4)  # filigree rim
    if y == 5 and 2 <= x <= 5:
        return hexc("#8a6a22")  # carved mouth line
    if (x + y) % 4 == 0 and y in (1, 6, 7):
        return hexc("#b48a30")
    return noisy(shade(gold, 1.0 + 0.06 * ((x * 3 + y) % 3 - 1)), 3)


def animal_mask(x, y):
    gold = hexc("#e2b33c")
    if y == 3 and x in (1, 2, 5, 6):
        return hexc("#1a1208") if x in (2, 5) else hexc("#7a5a1a")
    if y >= 5 and 2 <= x <= 5:
        return noisy(shade(gold, 0.9), 3) if not (y == 5 and x in (3, 4)) else hexc("#3a2a10")  # snout + nose
    if y == 0 or (y == 1 and x in (0, 7)):
        return noisy(hexc("#f4d478"), 3)
    return noisy(gold, 5)


def lion_ears(face, x, y):
    if face == "top":
        return noisy(hexc("#c99528"), 6) if (x + y) % 2 == 0 else None
    if face in ("left", "right"):
        return noisy(hexc("#b98522"), 5) if y < 5 and (x + y) % 2 == 0 else None
    if face == "front" and y == 0 and x in (0, 1, 6, 7):
        return noisy(hexc("#e2b33c"), 3)
    return None


# ---------------------------------------------------------------- Miss Pip
def miss_pip():
    c = Canvas(64, 64)
    porcelain = hexc("#f7e9df")
    hair = hexc("#16110f")
    mint = hexc("#8fd8c0")
    mint_d = hexc("#6cbfa5")
    red = hexc("#d8263d")

    def head(face, x, y, w, h):
        p = noisy(porcelain, 2)
        if face == "top":
            return noisy(hair, 4) if not (x == 5 or x == 6) else noisy(shade(hair, 1.6), 3)  # parting shine
        if face == "bottom":
            return shade(p, 0.9)
        if face == "back":
            if y >= 10:
                return noisy(hair, 4) if x not in (0, 11) else p
            return noisy(shade(hair, 1.0 + 0.25 * (x % 3 == 0)), 4)
        if face in ("left", "right"):
            if y < 5 or (y < 10 and ((face == "right" and x < 7) or (face == "left" and x > 4))):
                return noisy(shade(hair, 1.0 + 0.3 * ((x + y) % 4 == 0)), 4)
            return p
        # front: the face
        if y < 3 or (y < 5 and (x < 2 or x > 9)) or (y == 3 and x in (2, 3, 8, 9)):
            return noisy(shade(hair, 1.0 + 0.3 * ((x * 2 + y) % 5 == 0)), 4)  # bangs
        if y < 10 and (x == 0 or x == 11):
            return noisy(hair, 4)
        # eyes: big, glassy, two rows
        if y in (5, 6, 7) and (2 <= x <= 4 or 7 <= x <= 9):
            ex = x - 2 if x <= 4 else x - 7
            if y == 5:
                return hexc("#1d1410")  # upper lid line / lashes
            if y == 6:
                return hexc("#fdfdfd") if ex == 0 else hexc("#2a1a14") if ex == 1 else hexc("#5a3b2b")
            return hexc("#3a261c") if ex != 2 else hexc("#f0f0f0")
        if y == 8 and x in (2, 9):
            return hexc("#f29aa8")  # blush
        if y == 8 and x in (3, 8):
            return hexc("#f6b5bf")
        if y == 9 and x in (5, 6):
            return red  # tiny mouth
        if y == 10 and x in (5, 6):
            return hexc("#b31e31")
        if y == 4 and x in (2, 3, 8, 9):
            return hexc("#3b2a22")  # brows
        return p

    c.box(0, 0, 12, 12, 12, head)
    c.box(48, 0, 4, 4, 4, lambda f, x, y, w, h: noisy(shade(hair, 1.0 + 0.3 * ((x + y) % 3 == 0)), 4))
    c.box(48, 8, 6, 3, 1, lambda f, x, y, w, h: noisy(red if not (x in (2, 3) and f in ("back", "front")) else shade(red, 0.75), 4))

    def body(face, x, y, w, h):
        m = noisy(mint, 4)
        if face == "top":
            return noisy(porcelain, 2)
        if y <= 1:
            if face == "front" and y == 1 and x in (3, 4):
                return red  # bow at the collar
            return noisy(hexc("#fbfbf6"), 3)  # white Peter Pan collar
        if face == "front" and x in (1, 6) and y >= 2:
            return noisy(hexc("#fbfbf6"), 2)  # pinafore straps (blouse under)
        if face == "front" and y in (4, 6) and x in (3, 4):
            return hexc("#e9c46a")  # buttons
        if face == "back" and 2 <= y <= 6 and 2 <= x <= 5:
            # brass wind-up key: a ring and a shaft
            key = [".##.", "#..#", ".##.", "..#.", ".##."][y - 2] if y - 2 < 5 else "...."
            if key[x - 2] == "#":
                return noisy(hexc("#c9a040"), 6)
        return shade(m, 1.0 - 0.05 * y / 8)

    c.box(0, 24, 8, 8, 6, body)

    def skirt(face, x, y, w, h):
        if face == "top":
            return noisy(mint_d, 3)
        if face == "bottom":
            return noisy(hexc("#fbfbf6"), 2) if (x + y) % 2 else noisy(hexc("#ececea"), 2)  # petticoat
        pleat = 1.0 + (0.12 if x % 3 == 0 else -0.06 if x % 3 == 2 else 0)
        if y == h - 1:
            return noisy(hexc("#fbfbf6"), 2)  # lace hem
        if y == h - 2:
            return noisy(red, 3) if x % 2 else noisy(shade(red, 0.85), 2)  # ribbon band
        return noisy(shade(mint, pleat), 3)

    c.box(0, 38, 14, 6, 12, skirt)

    def arm(face, x, y, w, h):
        if y < 3:
            return noisy(hexc("#fbfbf6"), 2) if y < 2 else noisy(mint, 3)  # puff sleeve
        if face == "bottom":
            return porcelain
        if y >= 11:
            return noisy(shade(porcelain, 0.95), 2)
        if face == "front" and y == 6:
            return shade(porcelain, 0.85)  # elbow joint line
        return noisy(porcelain, 2)

    c.box(28, 24, 3, 12, 3, arm)

    def leg(face, x, y, w, h):
        if face == "bottom" or y >= 10:
            return noisy(red, 3) if face != "bottom" else hexc("#5a0f19")
        if y >= 4:
            return noisy(hexc("#fdfdfb"), 2) if not (y == 4) else hexc("#e2e2dc")  # socks with fold
        if face == "front" and y == 1:
            return shade(porcelain, 0.85)  # knee joint
        return noisy(porcelain, 2)

    c.box(40, 24, 3, 12, 3, leg)
    tex = c.img

    eyes = Canvas(64, 64)

    def eyepaint(face, x, y, w, h):
        if face != "front":
            return None
        if y in (6, 7) and (2 <= x <= 4 or 7 <= x <= 9):
            ex = x - 2 if x <= 4 else x - 7
            return hexc("#ff2a2a") if ex == 1 else hexc("#ff7a6a") if y == 6 else hexc("#c80000")
        return None

    eyes.box(0, 0, 12, 12, 12, eyepaint)
    return tex, eyes.img


# ---------------------------------------------------------------- car
def car():
    c = Canvas(256, 128)
    blue = hexc("#14284f")
    blue_l = hexc("#24457f")
    chrome = hexc("#c9ced6")
    glass = hexc("#1b2633")

    def body(face, x, y, w, h):
        if face == "top":
            # hood (front, small y) / roof gap / trunk; metallic gradient
            t = x / max(1, w - 1)
            c0 = mix(blue_l, blue, abs(t - 0.5) * 2)
            if y in (14, 15) or y in (54, 55):
                return shade(c0, 0.8)  # panel seams
            return noisy(c0, 3)
        if face == "bottom":
            return hexc("#0b0b0e")
        if face == "front":
            # grille + headlights (front is -Z)
            if y >= 8:
                return hexc("#111216")  # bumper
            if 2 <= y <= 5 and (x < 7 or x > 26):
                return hexc("#fff6d8") if y in (3, 4) else chrome  # headlights
            if 2 <= y <= 6 and 10 <= x <= 23:
                return hexc("#0d0e11") if (x % 2 == 0 or y in (2, 6)) else chrome  # grille
            if y == 7:
                return chrome
            return noisy(blue, 3)
        if face == "back":
            if y >= 8:
                return hexc("#111216")
            if 2 <= y <= 5 and (x < 7 or x > 26):
                return hexc("#e3222c") if y != 5 else hexc("#ff9a40")  # tail lights
            if 3 <= y <= 4 and 13 <= x <= 20:
                return hexc("#e8e8e0")  # plate
            if y == 7:
                return chrome
            return noisy(blue, 3)
        # sides (length 70 along x)
        if y == 0:
            return chrome  # beltline trim
        if y >= 7:
            # wheel arches around 13 and 57
            for wc in (13, 57):
                if abs(x - wc) <= 5:
                    return hexc("#08080a")
            return hexc("#101115") if y >= 9 else noisy(shade(blue, 0.8), 2)  # sill
        if x in (24, 46) and y < 7:
            return shade(blue, 0.6)  # door seams
        if y == 3 and x in (30, 31, 50, 51):
            return chrome  # handles
        return noisy(shade(blue, 1.0 - 0.06 * y), 3)

    c.box(0, 0, 34, 10, 70, body)

    def cabin(face, x, y, w, h):
        if face == "top":
            return noisy(mix(blue_l, blue, 0.4), 3)
        if face == "bottom":
            return hexc("#202024")
        if y <= 1 or (face in ("left", "right") and (x <= 1 or x >= w - 2 or x in (17, 18))) or (face in ("front", "back") and (x <= 1 or x >= w - 2)):
            return noisy(blue, 3) if y > 0 else chrome  # pillars / roof edge
        if y >= h - 1:
            return chrome
        # glass with a diagonal reflection
        refl = ((x + y * 2) % 13) < 2
        return shade(glass, 1.8) if refl else noisy(glass, 3)

    c.box(0, 80, 30, 12, 36, cabin)

    def wheel(face, x, y, w, h):
        if face in ("left", "right"):
            dx, dy = x - 3.5, y - 3.5
            r = (dx * dx + dy * dy) ** 0.5
            if r < 1.2:
                return hexc("#e0e3e8")
            if r < 2.6:
                spoke = (abs(dx) < 0.6 or abs(dy) < 0.6 or abs(abs(dx) - abs(dy)) < 0.6)
                return hexc("#b6bcc6") if spoke else hexc("#30333a")
            return hexc("#141416")
        return hexc("#1a1a1c") if (y % 2) else hexc("#232326")  # tread

    c.box(140, 80, 4, 8, 8, wheel)
    c.box(140, 96, 6, 3, 1, lambda f, x, y, w, h: hexc("#fff8e0"))
    return c.img


# ---------------------------------------------------------------- blocks (16x16)
def tile(base, grout, n=4, wear=0.0, amt=5):
    img = np.zeros((16, 16, 4))
    img[:] = hexc(base)
    img[..., :3] += rng.normal(0, amt, (16, 16, 1))
    step = 16 // n
    for i in range(16):
        for j in range(16):
            if i % step == 0 or j % step == 0:
                img[i, j] = noisy(hexc(grout), 3)
    # per-tile tint variation
    for ti in range(n):
        for tj in range(n):
            f = 1 + rng.normal(0, 0.025)
            img[ti * step + 1:(ti + 1) * step, tj * step + 1:(tj + 1) * step, :3] *= f
    if wear:
        m = rng.random((16, 16)) < wear
        img[m, :3] *= 0.9
    img[..., 3] = 255
    return img


def solid(color, amt=6):
    img = np.zeros((16, 16, 4))
    img[:] = hexc(color)
    img[..., :3] += rng.normal(0, amt, (16, 16, 1))
    return img


def blocks():
    out = {}
    out["dorm_tile"] = tile("#b9c3c9", "#8e9aa2", 2, 0.08)
    out["dorm_wall"] = solid("#c8cfc4", 3)
    for y in range(16):
        if y % 8 == 7:
            out["dorm_wall"][y, :, :3] *= 0.92
    out["dorm_wall"][:, :, :3] *= np.linspace(1.02, 0.97, 16)[:, None, None]
    bf = solid("#6e747c", 4)
    bf[:, 6:10, :3] = hexc("#9aa1aa")[:3] + rng.normal(0, 4, (16, 4, 1))
    bf[:, 7, :3] += 25
    for y in (3, 12):
        bf[y, :, :3] = hexc("#50555c")[:3]
    out["bunk_frame"] = bf
    m = solid("#eef0ee", 3)
    m[::4, :, :3] *= 0.94
    m[0, :, :3] = hexc("#cfd6de")[:3]
    m[15, :, :3] = hexc("#cfd6de")[:3]
    m[:, ::5, :3] *= 0.97
    out["bunk_mattress"] = m
    cl = solid("#f7f7f2", 2)
    cl[0, :] = cl[15, :] = cl[:, 0] = cl[:, 15] = hexc("#a4a9ad")
    cl[1:15, 1:15, :3] = np.clip(cl[1:15, 1:15, :3] + 8, 0, 255)
    cl[7:9, 1:15, :3] = hexc("#e6e9ea")[:3]
    out["ceiling_light"] = cl
    # Sky mural: soft vertical gradient with brush texture.
    sky = np.zeros((16, 16, 4))
    top, bot = hexc("#7fb6e8"), hexc("#b9dcf5")
    for y in range(16):
        sky[y] = mix(top, bot, y / 15)
    sky[..., :3] += rng.normal(0, 2.5, (16, 16, 1))
    for _ in range(6):  # brush streaks
        y = rng.integers(0, 16)
        sky[y, :, :3] += 3
    sky[..., 3] = 255
    out["sky_mural"] = sky
    cloud = sky.copy()
    yy, xx = np.mgrid[0:16, 0:16]
    blob = np.zeros((16, 16))
    for cx, cy, r in ((5, 9, 4.2), (9, 7, 4.8), (12, 10, 3.6), (3, 11, 3.0)):
        blob = np.maximum(blob, 1 - ((xx - cx) ** 2 + (yy - cy) ** 2) / r ** 2)
    a = np.clip(blob * 2.2, 0, 1)[..., None]
    white = np.array([250, 251, 253, 255.0])
    under = (yy > 9)[..., None] * 0.07
    cloud = cloud * (1 - a) + white * a
    cloud[..., :3] -= (a[..., 0] * under[..., 0] * 255)[..., None] * 0.3
    cloud[..., 3] = 255
    out["cloud_mural"] = cloud
    # Playground mural: pastel ground with crayon doodles (sun, house, stick figures, flowers).
    pm = solid("#f6d6e4", 3)
    doodles = [
        ("#ffd54a", [(2, 2), (3, 2), (2, 3), (3, 3), (1, 2), (4, 3), (2, 1), (3, 4)]),
        ("#7fb3e8", [(10, 9), (11, 9), (12, 9), (10, 10), (12, 10), (10, 11), (11, 11), (12, 11), (11, 8)]),
        ("#6cbf6e", [(4, 13), (4, 12), (5, 11), (3, 11), (12, 14), (12, 13), (13, 12), (11, 12)]),
        ("#e55e7a", [(7, 4), (7, 5), (6, 6), (8, 6), (7, 7), (6, 8), (8, 8), (13, 3), (13, 4), (12, 5), (14, 5)]),
    ]
    for col, pts in doodles:
        for x, y in pts:
            pm[y, x] = noisy(hexc(col), 6)
    out["playground_mural"] = pm
    out["pastel_pink"] = tile("#f4b6c8", "#e597ae", 2, 0.05, 3)
    out["pastel_mint"] = tile("#a9e3cf", "#8ccdb7", 2, 0.05, 3)
    out["pastel_yellow"] = tile("#f8e3a0", "#e8cd7e", 2, 0.05, 3)
    out["pastel_blue"] = tile("#a9cdf0", "#8bb4dd", 2, 0.05, 3)
    out["pastel_lilac"] = tile("#cdb8ee", "#b29cd9", 2, 0.05, 3)
    sand = solid("#e2cf9c", 9)
    sand[rng.random((16, 16)) < 0.12, :3] *= 0.88
    sand[rng.random((16, 16)) < 0.08, :3] *= 1.08
    out["court_sand"] = sand
    line = sand.copy()
    line[..., :3] = mix(line[..., :3], np.array([246, 244, 236.0]), 0.85)
    line[..., :3] += rng.normal(0, 3, (16, 16, 1))
    out["court_line"] = line
    dirt = solid("#8a6a48", 10)
    dirt[rng.random((16, 16)) < 0.15, :3] *= 0.8
    dirt[rng.random((16, 16)) < 0.06] = hexc("#a88a64")
    out["field_dirt"] = dirt
    vw = solid("#ece6da", 4)
    for y in range(16):
        if y % 5 == 4:
            vw[y, :, :3] *= 0.9
    vw[12:, :, :3] = hexc("#cfa9a0")[:3] + rng.normal(0, 4, (4, 16, 1))  # painted skirting
    out["village_wall"] = vw
    vr = solid("#3f6ea3", 5)
    for y in range(16):
        if y % 4 == 3:
            vr[y, :, :3] *= 0.72
        else:
            off = 2 if (y // 4) % 2 else 0
            for x in range(16):
                if (x + off) % 4 == 0:
                    vr[y, x, :3] *= 0.85
    out["village_roof"] = vr
    fc = solid("#8d8f93", 7)
    fc[rng.random((16, 16)) < 0.05, :3] *= 0.8
    fc[0, :, :3] *= 0.85
    out["facility_concrete"] = fc
    door = solid("#c0283a", 4)
    door[:, 0] = door[:, 15] = hexc("#8a1828")
    door[0, :] = door[15, :] = hexc("#8a1828")
    for y in (4, 11):
        door[y, 2:14, :3] = hexc("#9e1f30")[:3]
    door[7:9, 12:14] = hexc("#d9d9d9")
    out["facility_door"] = door
    cp = solid("#1c1f24", 3)
    for (x0, y0, col) in ((1, 1, "#2fb3a8"), (9, 1, "#ff4f8b"), (1, 9, "#e9c46a"), (9, 9, "#2fb3a8")):
        cp[y0:y0 + 6, x0:x0 + 6] = hexc("#0b0d10")
        for k in range(6):
            yv = y0 + 1 + int(2.5 + 2 * np.sin(k + x0))
            cp[min(y0 + 5, yv), x0 + k] = hexc(col)
        cp[y0 + 5, x0:x0 + 6] = shade(hexc(col), 0.6)
    out["control_panel"] = cp
    for name, col in (("neon_pink", "#ff4f8b"), ("neon_teal", "#2fe0cf")):
        n = solid(col, 2)
        n[..., :3] = mix(n[..., :3], np.array([255, 255, 255.0]), 0.0)
        n[6:10, :, :3] = np.clip(n[6:10, :, :3] + 70, 0, 255)
        n[0:2, :, :3] *= 0.6
        n[14:16, :, :3] *= 0.6
        out[name] = n
    gp = solid("#d6a83e", 5)
    for y in range(16):
        gp[y, :, :3] *= 1.0 + 0.1 * np.sin(y * 0.9)
    gp[0, :, :3] *= 1.2
    gp[15, :, :3] *= 0.8
    out["gold_panel"] = gp
    asph = solid("#2b2c2f", 8)
    asph[rng.random((16, 16)) < 0.1, :3] += 20
    out["asphalt"] = asph
    rl = asph.copy()
    rl[:, 5:11] = hexc("#f2c94c")
    rl[:, 5:11, :3] += rng.normal(0, 6, (16, 6, 1))
    out["road_line"] = rl
    cw = solid("#3a3a40", 3)
    cw[1:15, 1:15] = hexc("#ffd98a")
    cw[1:15, 1:15, :3] += np.linspace(14, -18, 14)[:, None, None]
    cw[8, 1:15] = hexc("#3a3a40")
    cw[1:15, 8] = hexc("#3a3a40")
    cw[10:15, 2:6] = hexc("#e3a85a")  # curtain
    out["city_window"] = cw
    out["subway_tile"] = tile("#eef0ea", "#b7bdb6", 4, 0.06, 2)
    return out


# ---------------------------------------------------------------- items (flat)
def item_canvas():
    return np.zeros((16, 16, 4))


def items():
    out = {}
    mag = item_canvas()
    for y in range(2, 15):
        off = int((y - 2) * 0.25)
        for x in range(6 + off, 11 + off):
            c = hexc("#2a2b2f") if x not in (6 + off,) else hexc("#45474d")
            if y in (2, 3):
                c = hexc("#b08a3a") if x in (8 + off, 9 + off) and y == 2 else hexc("#3a3b40")
            out_c = noisy(c, 3)
            mag[y, x] = out_c
        mag[y, 5 + off] = hexc("#101012")
        mag[y, 11 + off] = hexc("#101012")
    for y in (6, 9, 12):
        mag[y, 7 + int((y - 2) * 0.25):10 + int((y - 2) * 0.25), :3] *= 0.75
    mag[1, 7:10] = hexc("#d4ae52")
    out["rifle_magazine"] = mag
    pr = item_canvas()
    for i, x0 in enumerate((3, 6, 9, 12)):
        tip = 2 + (i % 2)
        for y in range(tip, 9):
            for x in range(x0, x0 + 2):
                if y < tip + 2:
                    pr[y, x] = hexc("#c98d3a") if x == x0 + 1 else hexc("#e8b45a")
                else:
                    pr[y, x] = hexc("#f0d070") if x == x0 else hexc("#c9a53a")
    for y in range(8, 15):
        for x in range(2, 15):
            c = hexc("#7a1d24") if y > 8 else hexc("#5a1218")
            if y == 11 and 4 <= x <= 12:
                c = hexc("#e9c46a")
            pr[y, x] = noisy(c, 3)
    pr[8:15, 2] = hexc("#4a0e14")
    pr[14, 2:15] = hexc("#4a0e14")
    out["pistol_rounds"] = pr
    card = item_canvas()
    for y in range(3, 13):
        for x in range(1, 15):
            card[y, x] = noisy(hexc("#f4ecd8"), 2)
    card[3, 1:15] = card[12, 1:15] = hexc("#d8ccb0")
    card[3:13, 1] = card[3:13, 14] = hexc("#d8ccb0")
    heart = [".#.#.", "#####", "#####", ".###.", "..#.."]
    for j, row in enumerate(heart):
        for i, ch in enumerate(row):
            if ch == "#":
                card[5 + j, 3 + i] = hexc("#d1263b")
    card[6, 4] = hexc("#f26c7c")
    for x in (9, 10, 11, 12):  # phone number scribble
        card[6, x] = hexc("#3a3430")
        card[8, x] = hexc("#3a3430") if x != 11 else hexc("#f4ecd8")
    card[10, 9:13] = hexc("#7a7268")
    out["invitation_card"] = card
    chip = item_canvas()
    yy, xx = np.mgrid[0:16, 0:16]
    r = np.sqrt((xx - 7.5) ** 2 + (yy - 7.5) ** 2)
    for y in range(16):
        for x in range(16):
            if r[y, x] <= 7:
                ang = np.arctan2(y - 7.5, x - 7.5)
                c = hexc("#e6b94a")
                if r[y, x] > 5.8:
                    c = hexc("#b8882a") if int((ang + 3.2) * 2.5) % 2 else hexc("#f6e3a0")  # edge notches
                elif r[y, x] > 4.6:
                    c = hexc("#c99a34")
                elif r[y, x] < 2.2:
                    c = hexc("#fff0b8")
                chip[y, x] = noisy(shade(c, 1.0 + 0.06 * (x - y) / 8), 2)
    out["gold_chip"] = chip
    return out


# ---------------------------------------------------------------- 3D gun swatch atlases (32x32)
def swatch_atlas(colors):
    """8 swatches per row of 4x4 px each. Colors list -> RGBA atlas; slight per-pixel grain + top highlight."""
    img = np.zeros((32, 32, 4))
    for i, col in enumerate(colors):
        sx, sy = (i % 8) * 4, (i // 8) * 4
        base = hexc(col)
        for y in range(4):
            for x in range(4):
                c = noisy(base, 3)
                if y == 0:
                    c[:3] *= 1.12
                if y == 3:
                    c[:3] *= 0.9
                img[sy + y, sx + x] = c
    return img


RIFLE_COLORS = ["#1a1b1e", "#2a2c31", "#3c3f46", "#5a5e66", "#8b9099", "#121214", "#ff3b3b", "#6b5a3a",
                "#24262a", "#c8ccd2", "#0d0e10", "#3a4a2a"]
PISTOL_COLORS = ["#d4a83a", "#f2d27a", "#9a7420", "#141416", "#2b2b30", "#5a1a1a", "#e8e8e8", "#7a5a20"]


def main():
    for i in range(16):
        save(contestant(i), f"textures/entity/contestant_{i}.png")
    for k in SUITS:
        save(guard(k), f"textures/entity/guard_{k}.png")
    save(suit_skin("#f0cfb2", "#1b1714", "short", "#f4f2ec", "#121214", "#121214", mask=gold_mask), "textures/entity/conductor.png")
    save(suit_skin("#eac09b", "#2b201a", "short", "#6d727a", "#f6f6f2", "#2a3a5a"), "textures/entity/gentleman.png")
    save(suit_skin("#d9a47c", "#1b1714", "short", "#6a1428", "#f0d68a", "#e0b04a", mask=animal_mask, robe=True, ears=lion_ears), "textures/entity/vip.png")
    save(suit_skin("#c68a5e", "#1b1714", "buzz", "#17171a", "#e8e8e8", "#17171a", cap="#111114"), "textures/entity/driver.png")
    pip, pip_eyes = miss_pip()
    save(pip, "textures/entity/miss_pip.png")
    save(pip_eyes, "textures/entity/miss_pip_eyes.png")
    save(car(), "textures/entity/car.png")
    for name, img in blocks().items():
        img[..., 3] = 255
        save(img, f"textures/block/{name}.png")
    for name, img in items().items():
        save(img, f"textures/item/{name}.png")
    save(swatch_atlas(RIFLE_COLORS), "textures/item/guard_rifle.png")
    save(swatch_atlas(PISTOL_COLORS), "textures/item/conductor_pistol.png")
    icon()
    cover()




# ---------------------------------------------------------------- icon + cover (run: python3 tools/gen_textures.py art)
def heart_poly(cx, cy, s):
    import math
    pts = []
    for i in range(200):
        t = i / 200 * 2 * math.pi
        x = 16 * math.sin(t) ** 3
        y = 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
        pts.append((cx + x * s, cy - y * s))
    return pts


def figure(d, cx, base, h, col):
    """Tiny tracksuit figure: head, torso, arms, legs."""
    u = h / 10
    d.ellipse([cx - 1.1 * u, base - 10 * u, cx + 1.1 * u, base - 7.8 * u], fill=col)
    d.rounded_rectangle([cx - 1.4 * u, base - 7.6 * u, cx + 1.4 * u, base - 3.6 * u], radius=u * 0.5, fill=col)
    d.rounded_rectangle([cx - 2.2 * u, base - 7.4 * u, cx - 1.5 * u, base - 4.2 * u], radius=u * 0.3, fill=col)
    d.rounded_rectangle([cx + 1.5 * u, base - 7.4 * u, cx + 2.2 * u, base - 4.2 * u], radius=u * 0.3, fill=col)
    d.rounded_rectangle([cx - 1.3 * u, base - 3.8 * u, cx - 0.15 * u, base], radius=u * 0.3, fill=col)
    d.rounded_rectangle([cx + 0.15 * u, base - 3.8 * u, cx + 1.3 * u, base], radius=u * 0.3, fill=col)


def icon():
    from PIL import ImageDraw
    S = 4
    W = 256 * S
    im = Image.new("RGBA", (W, W), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle([8 * S, 8 * S, 248 * S, 248 * S], radius=44 * S, fill=(22, 20, 30, 255))
    cols = [(244, 166, 196), (169, 227, 207), (248, 227, 160), (169, 205, 240), (205, 184, 238)]
    for i, c in enumerate(cols):
        d.arc([30 * S, 30 * S, 226 * S, 226 * S], start=-90 + i * 72 + 4, end=-90 + (i + 1) * 72 - 4, fill=c, width=18 * S)
    d.polygon(heart_poly(128 * S, 120 * S, 4.6 * S), fill=(214, 38, 61, 255))
    d.polygon(heart_poly(122 * S, 112 * S, 1.2 * S), fill=(245, 110, 128, 255))
    figure(d, 128 * S, 196 * S, 46 * S, (47, 179, 168, 255))
    d.rounded_rectangle([112 * S, 196 * S, 144 * S, 200 * S], radius=2 * S, fill=(242, 242, 238, 255))
    im = im.resize((256, 256), Image.LANCZOS)
    path = os.path.join(ROOT, "icon.png")
    im.save(path)
    print("wrote icon.png")


def cover():
    from PIL import ImageDraw, ImageFont, ImageFilter
    S = 2
    W, H = 1280 * S, 640 * S
    top, bot = np.array([46, 30, 60.0]), np.array([240, 160, 190.0])
    grad = np.zeros((H, W, 4))
    for y in range(H):
        grad[y, :, :3] = top * (1 - y / H) + bot * (y / H)
    grad[..., 3] = 255
    im = Image.fromarray(grad.astype(np.uint8), "RGBA")
    d = ImageDraw.Draw(im)
    # Pastel staircase blocks, climbing from bottom-left.
    cols = [(244, 182, 200), (169, 227, 207), (248, 227, 160), (169, 205, 240), (205, 184, 238)]
    step_w, step_h = 120 * S, 34 * S
    for i in range(9):
        x0 = -40 * S + i * step_w * 0.62
        y0 = H - (i + 1) * step_h * 0.78
        c = cols[i % 5]
        side = tuple(int(v * 0.78) for v in c)
        topc = tuple(min(255, int(v * 1.08)) for v in c)
        d.polygon([(x0, y0), (x0 + step_w, y0), (x0 + step_w + 34 * S, y0 - 22 * S), (x0 + 34 * S, y0 - 22 * S)], fill=topc)
        d.rectangle([x0, y0, x0 + step_w, H], fill=c)
        d.polygon([(x0 + step_w, y0), (x0 + step_w + 34 * S, y0 - 22 * S), (x0 + step_w + 34 * S, H), (x0 + step_w, H)], fill=side)
    # The doll silhouette (right), backlit.
    dx, dy = 1030 * S, 600 * S
    doll = (28, 20, 34, 255)
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse([dx - 230 * S, dy - 560 * S, dx + 230 * S, dy - 60 * S], fill=(255, 235, 200, 120))
    glow = glow.filter(ImageFilter.GaussianBlur(60 * S))
    im.alpha_composite(glow)
    d = ImageDraw.Draw(im)
    d.rectangle([dx - 34 * S, dy - 150 * S, dx - 12 * S, dy], fill=doll)
    d.rectangle([dx + 12 * S, dy - 150 * S, dx + 34 * S, dy], fill=doll)
    d.polygon([(dx - 120 * S, dy - 140 * S), (dx + 120 * S, dy - 140 * S), (dx + 70 * S, dy - 250 * S), (dx - 70 * S, dy - 250 * S)], fill=doll)
    d.rectangle([dx - 55 * S, dy - 330 * S, dx + 55 * S, dy - 240 * S], fill=doll)
    d.rectangle([dx - 92 * S, dy - 330 * S, dx - 62 * S, dy - 200 * S], fill=doll)
    d.rectangle([dx + 62 * S, dy - 330 * S, dx + 92 * S, dy - 200 * S], fill=doll)
    d.rounded_rectangle([dx - 85 * S, dy - 500 * S, dx + 85 * S, dy - 330 * S], radius=26 * S, fill=doll)
    d.ellipse([dx - 140 * S, dy - 520 * S, dx - 70 * S, dy - 450 * S], fill=doll)
    d.ellipse([dx + 70 * S, dy - 520 * S, dx + 140 * S, dy - 450 * S], fill=doll)
    for ex in (-38, 38):
        d.ellipse([dx + (ex - 11) * S, dy - 430 * S, dx + (ex + 11) * S, dy - 408 * S], fill=(255, 40, 40, 255))
    # Crimson guard silhouette with rifle, mid-right foreground.
    gx, gy = 780 * S, 640 * S
    crim = (163, 18, 47, 255)
    d.rounded_rectangle([gx - 40 * S, gy - 300 * S, gx + 40 * S, gy - 140 * S], radius=12 * S, fill=crim)
    d.rectangle([gx - 36 * S, gy - 150 * S, gx - 6 * S, gy], fill=(124, 12, 34, 255))
    d.rectangle([gx + 6 * S, gy - 150 * S, gx + 36 * S, gy], fill=(124, 12, 34, 255))
    d.rounded_rectangle([gx - 34 * S, gy - 376 * S, gx + 34 * S, gy - 300 * S], radius=16 * S, fill=crim)
    d.rounded_rectangle([gx - 24 * S, gy - 362 * S, gx + 24 * S, gy - 310 * S], radius=8 * S, fill=(18, 18, 22, 255))
    d.polygon(heart_poly(gx, gy - 337 * S, 0.9 * S), fill=(240, 240, 240, 255))
    d.rectangle([gx - 120 * S, gy - 236 * S, gx + 60 * S, gy - 222 * S], fill=(20, 20, 24, 255))  # rifle
    d.rectangle([gx - 60 * S, gy - 222 * S, gx - 44 * S, gy - 190 * S], fill=(20, 20, 24, 255))
    d.rectangle([gx - 70 * S, gy - 250 * S, gx + 10 * S, gy - 230 * S], fill=crim)  # arm
    # Title
    font_path = "/usr/share/fonts/TTF/FiraSans-ExtraBold.ttf"
    try:
        big = ImageFont.truetype(font_path, 118 * S)
        small = ImageFont.truetype(font_path.replace("ExtraBold", "SemiBold"), 34 * S)
    except OSError:
        big = small = ImageFont.load_default()
    tx, ty = 70 * S, 70 * S
    for off, col in ((8, (20, 10, 26, 200)), (0, (255, 255, 255, 255))):
        d.text((tx + off * S, ty + off * S), "THE", font=small, fill=col)
        d.text((tx + off * S, ty + 36 * S + off * S), "PLAYGROUND", font=big, fill=col)
    d.rectangle([tx, ty + 178 * S, tx + 300 * S, ty + 184 * S], fill=(255, 79, 139, 255))
    d.text((tx, ty + 198 * S), "Twelve games. Three seasons. One winner.", font=small, fill=(255, 240, 246, 255))
    d.text((tx, ty + 246 * S), "A Minecraft mod  ·  Fabric 1.21.1", font=small, fill=(255, 220, 232, 220))
    im = im.resize((1280, 640), Image.LANCZOS)
    out = os.path.join(os.path.dirname(__file__), "..", "docs", "cover.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    im.save(out)
    print("wrote docs/cover.png")


if __name__ == "__main__" and len(__import__("sys").argv) > 1 and __import__("sys").argv[1] == "art":
    icon()
    cover()


if __name__ == "__main__" and len(__import__("sys").argv) == 1:
    main()
