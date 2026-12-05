"""Generates the layered title-screen art. Run: python3 tools/gen_menu.py

Every layer is a 1024x576 canvas (design space) so the Java screen can stack them with parallax:
  sky.png          gradient sky, backlight glow, faint stars        (opaque)
  stairs.png       pastel staircase climbing from bottom-left        (transparent)
  doll_back.png    Miss Pip seen from behind (buns, ribbon, no face) (transparent)
  doll_front.png   Miss Pip facing you (face, eyes dark)             (transparent)
  doll_eyes.png    just the glowing red eyes                         (transparent)
  guard.png        crimson guard with rifle, foreground              (transparent)
  title.png        'THE PLAYGROUND' logo, 1024x256                   (transparent)
"""
import math
import os

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "playground", "textures", "gui", "menu")
S = 2                      # supersampling
W, H = 1024 * S, 576 * S
FONT = "/usr/share/fonts/TTF/FiraSans-ExtraBold.ttf"
FONT_SEMI = "/usr/share/fonts/TTF/FiraSans-SemiBold.ttf"


def canvas():
    return Image.new("RGBA", (W, H), (0, 0, 0, 0))


def save(im, name, size=(1024, 576)):
    os.makedirs(OUT, exist_ok=True)
    im.resize(size, Image.LANCZOS).save(os.path.join(OUT, name))
    print("wrote", name)


def heart_poly(cx, cy, s):
    pts = []
    for i in range(120):
        t = i / 120 * 2 * math.pi
        x = 16 * math.sin(t) ** 3
        y = 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
        pts.append((cx + x * s, cy - y * s))
    return pts


def font(path, size):
    try:
        return ImageFont.truetype(path, size)
    except OSError:
        return ImageFont.load_default()


# ------------------------------------------------------------------ sky
def sky():
    top, mid, bot = np.array([30, 18, 44.0]), np.array([92, 52, 96.0]), np.array([236, 150, 182.0])
    g = np.zeros((H, W, 4))
    for y in range(H):
        f = y / H
        c = top * (1 - f / 0.55) + mid * (f / 0.55) if f < 0.55 else mid * (1 - (f - 0.55) / 0.45) + bot * ((f - 0.55) / 0.45)
        g[y, :, :3] = c
    g[..., 3] = 255
    im = Image.fromarray(g.astype(np.uint8), "RGBA")
    rng = np.random.default_rng(456)
    d = ImageDraw.Draw(im)
    for _ in range(140):
        x, y = rng.uniform(0, W), rng.uniform(0, H * 0.45)
        r = rng.uniform(0.6, 1.6) * S
        a = int(rng.uniform(60, 200) * (1 - y / (H * 0.45)))
        d.ellipse([x - r, y - r, x + r, y + r], fill=(255, 240, 250, a))
    glow = canvas()
    gd = ImageDraw.Draw(glow)
    dx, dy = 800 * S, 540 * S
    gd.ellipse([dx - 220 * S, dy - 520 * S, dx + 220 * S, dy - 40 * S], fill=(255, 226, 196, 150))
    glow = glow.filter(ImageFilter.GaussianBlur(70 * S))
    im.alpha_composite(glow)
    # Distant painted wall line (the arena horizon).
    hz = canvas()
    hd = ImageDraw.Draw(hz)
    hd.rectangle([0, 470 * S, W, H], fill=(70, 40, 80, 120))
    hz = hz.filter(ImageFilter.GaussianBlur(6 * S))
    im.alpha_composite(hz)
    save(im, "sky.png")


# ------------------------------------------------------------------ stairs
def stairs():
    im = canvas()
    d = ImageDraw.Draw(im)
    cols = [(244, 182, 200), (169, 227, 207), (248, 227, 160), (169, 205, 240), (205, 184, 238)]
    step_w, step_h = 104 * S, 30 * S
    for i in range(8):
        x0 = -50 * S + i * step_w * 0.6
        y0 = H - (i + 1) * step_h * 0.82
        c = cols[i % 5]
        side = tuple(int(v * 0.76) for v in c)
        topc = tuple(min(255, int(v * 1.08)) for v in c)
        d.polygon([(x0, y0), (x0 + step_w, y0), (x0 + step_w + 28 * S, y0 - 18 * S), (x0 + 28 * S, y0 - 18 * S)], fill=topc + (255,))
        d.rectangle([x0, y0, x0 + step_w, H], fill=c + (255,))
        d.polygon([(x0 + step_w, y0), (x0 + step_w + 28 * S, y0 - 18 * S), (x0 + step_w + 28 * S, H), (x0 + step_w, H)], fill=side + (255,))
        # subtle step edge highlight
        d.line([(x0, y0), (x0 + step_w, y0)], fill=(255, 255, 255, 90), width=2 * S)
    save(im, "stairs.png")


# ------------------------------------------------------------------ doll
DX, DY = 800, 540   # doll feet (design space)
K = 0.86            # doll scale relative to the cover


def doll(front):
    im = canvas()
    d = ImageDraw.Draw(im)
    dx, dy = DX * S, DY * S
    k = K * S
    ink = (26, 18, 32, 255)
    edge = (60, 40, 70, 255)

    def R(x0, y0, x1, y1, **kw):
        d.rectangle([dx + x0 * k, dy + y0 * k, dx + x1 * k, dy + y1 * k], **kw)

    R(-34, -150, -12, 0, fill=ink)
    R(12, -150, 34, 0, fill=ink)
    d.polygon([(dx - 120 * k, dy - 140 * k), (dx + 120 * k, dy - 140 * k), (dx + 70 * k, dy - 250 * k), (dx - 70 * k, dy - 250 * k)], fill=ink)
    # skirt pleats (rim light)
    for i in range(-3, 4):
        d.line([(dx + i * 30 * k, dy - 140 * k), (dx + i * 18 * k, dy - 245 * k)], fill=edge, width=max(1, int(1.5 * S)))
    R(-55, -330, 55, -240, fill=ink)
    R(-92, -330, -62, -200, fill=ink)
    R(62, -330, 92, -200, fill=ink)
    d.rounded_rectangle([dx - 85 * k, dy - 500 * k, dx + 85 * k, dy - 330 * k], radius=26 * k, fill=ink)
    d.ellipse([dx - 140 * k, dy - 520 * k, dx - 70 * k, dy - 450 * k], fill=ink)
    d.ellipse([dx + 70 * k, dy - 520 * k, dx + 140 * k, dy - 450 * k], fill=ink)
    if front:
        # Fringe line and dark eye sockets; the glow is a separate layer.
        d.line([(dx - 70 * k, dy - 452 * k), (dx + 70 * k, dy - 452 * k)], fill=edge, width=max(1, int(2 * S)))
        for ex in (-38, 38):
            d.ellipse([dx + (ex - 13) * k, dy - 432 * k, dx + (ex + 13) * k, dy - 406 * k], fill=(70, 10, 16, 255))
        d.arc([dx - 22 * k, dy - 392 * k, dx + 22 * k, dy - 366 * k], 20, 160, fill=edge, width=max(1, int(2 * S)))
    else:
        # The red ribbon bow on the back of her head.
        d.polygon([(dx, dy - 440 * k), (dx - 46 * k, dy - 466 * k), (dx - 46 * k, dy - 414 * k)], fill=(200, 30, 50, 255))
        d.polygon([(dx, dy - 440 * k), (dx + 46 * k, dy - 466 * k), (dx + 46 * k, dy - 414 * k)], fill=(200, 30, 50, 255))
        d.ellipse([dx - 10 * k, dy - 450 * k, dx + 10 * k, dy - 430 * k], fill=(230, 50, 70, 255))
        # the wind-up key on her back
        R(-6, -300, 6, -262, fill=(150, 120, 60, 255))
        d.ellipse([dx - 26 * k, dy - 322 * k, dx - 2 * k, dy - 298 * k], outline=(170, 140, 70, 255), width=max(1, int(3 * S)))
        d.ellipse([dx + 2 * k, dy - 322 * k, dx + 26 * k, dy - 298 * k], outline=(170, 140, 70, 255), width=max(1, int(3 * S)))
    save(im, "doll_front.png" if front else "doll_back.png")


def doll_eyes():
    im = canvas()
    d = ImageDraw.Draw(im)
    dx, dy, k = DX * S, DY * S, K * S
    for ex in (-38, 38):
        d.ellipse([dx + (ex - 11) * k, dy - 430 * k, dx + (ex + 11) * k, dy - 408 * k], fill=(255, 60, 60, 255))
    halo = im.filter(ImageFilter.GaussianBlur(9 * S))
    out = canvas()
    out.alpha_composite(halo)
    out.alpha_composite(halo)
    out.alpha_composite(im)
    save(out, "doll_eyes.png")


# ------------------------------------------------------------------ guard
def guard():
    im = canvas()
    d = ImageDraw.Draw(im)
    gx, gy = 590 * S, 600 * S
    k = 0.92 * S
    crim, dark = (163, 18, 47, 255), (118, 10, 32, 255)

    def RR(x0, y0, x1, y1, r, fill):
        d.rounded_rectangle([gx + x0 * k, gy + y0 * k, gx + x1 * k, gy + y1 * k], radius=r * k, fill=fill)

    RR(-36, -150, -6, 0, 4, dark)
    RR(6, -150, 36, 0, 4, dark)
    RR(-40, -300, 40, -140, 12, crim)
    RR(-34, -376, 34, -300, 16, crim)            # hood
    RR(-24, -362, 24, -310, 8, (16, 16, 20, 255))  # mask
    d.polygon(heart_poly(gx, gy - 337 * k, 0.9 * k), fill=(240, 240, 240, 255))
    # rifle: body, mag, stock, barrel
    RR(-130, -238, 50, -222, 3, (22, 22, 26, 255))
    RR(-62, -222, -46, -188, 3, (22, 22, 26, 255))
    RR(30, -244, 66, -220, 4, (22, 22, 26, 255))
    RR(-168, -234, -130, -228, 1, (40, 40, 46, 255))
    RR(-70, -252, 10, -230, 8, crim)               # arm
    # rim light down the guard's right side
    d.line([(gx + 40 * k, gy - 296 * k), (gx + 40 * k, gy - 144 * k)], fill=(255, 150, 170, 140), width=max(1, int(2 * S)))
    save(im, "guard.png")


# ------------------------------------------------------------------ title
def title():
    w, h = 1024 * S, 256 * S
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    big, small = font(FONT, 128 * S), font(FONT_SEMI, 34 * S)
    tx, ty = 12 * S, 6 * S
    shadow = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.text((tx + 9 * S, ty + 9 * S), "THE", font=small, fill=(16, 6, 24, 200))
    sd.text((tx + 9 * S, ty + 38 * S + 9 * S), "PLAYGROUND", font=big, fill=(16, 6, 24, 200))
    im.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(2 * S)))
    d.text((tx, ty), "THE", font=small, fill=(255, 255, 255, 255))
    d.text((tx, ty + 38 * S), "PLAYGROUND", font=big, fill=(255, 255, 255, 255))
    d.rectangle([tx + 2 * S, ty + 198 * S, tx + 330 * S, ty + 205 * S], fill=(255, 79, 139, 255))
    save(im, "title.png", (1024, 256))


if __name__ == "__main__":
    sky()
    stairs()
    doll(False)
    doll(True)
    doll_eyes()
    guard()
    title()
