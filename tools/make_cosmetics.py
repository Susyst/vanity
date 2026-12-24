"""Makes Vanity's built-in weapon skins and cosmetics (original art): item definitions, models and textures.

Run: python3 tools/make_cosmetics.py    (needs Pillow). Output goes to src/main/resources/assets/vanity.
"""
import json, math, os, random, shutil
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "vanity")


def out(path):
    path = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    return path


def dump(path, data):
    with open(out(path), "w") as f:
        json.dump(data, f, separators=(",", ":"))
        f.write("\n")


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


# ---------------------------------------------------------------- weapon skins (32x32, blade to the top right)

S = 32


def canvas():
    return {}


def shade(ramp, t):
    return ramp[max(0, min(len(ramp) - 1, int(t * len(ramp))))]


def paint(px, inside, ramp, edge=None):
    """inside(u, v) -> 0..1 shade or None. u runs from the grip (0) to the tip (~41), v across (- = upper left)."""
    for y in range(S):
        for x in range(S):
            u = (x + 0.5 + (S - y - 0.5)) / math.sqrt(2)
            v = (x + 0.5 - (S - y - 0.5)) / math.sqrt(2)
            t = inside(u, v)
            if t is not None:
                px[(x, y)] = shade(ramp, t)


def outline(px, color):
    edge = []
    for (x, y) in px:
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            p = (x + dx, y + dy)
            if p not in px and 0 <= p[0] < S and 0 <= p[1] < S:
                edge.append(p)
    for p in edge:
        px[p] = color


def bar(u0, u1, w, taper=0.0, tip=0.0):
    """A straight bar; the last `tip` units narrow to a point."""
    def f(u, v):
        if not u0 <= u <= u1:
            return None
        k = (u - u0) / (u1 - u0)
        half = w / 2 * (1 - taper * k)
        if tip and u > u1 - tip:
            half *= (u1 - u) / tip
        if abs(v) > half:
            return None
        return 0.5 - v / (2 * max(half, 0.6)) * 0.98
    return f


def grip(px, ramp, u0=3, u1=11, w=2.4):
    paint(px, bar(u0, u1, w), ramp)


def blob(cu, cv, ru, rv):
    def f(u, v):
        d = ((u - cu) / ru) ** 2 + ((v - cv) / rv) ** 2
        return None if d > 1 else 0.75 - 0.35 * d - (v - cv) / rv * 0.35
    return f


LEATHER = [rgb(c) for c in ("3a2418", "5a3a24", "7a5234")]
GOLD = [rgb(c) for c in ("8a5a12", "d09a24", "f6cf4e", "fff2a0")]
STEEL = [rgb(c) for c in ("5c6474", "8f99aa", "c3ccd8", "f2f6fa")]
DARK = [rgb(c) for c in ("16121f", "2a2438", "453c5c")]


def ember():
    frames = []
    for f in range(6):
        px = canvas()
        def blade(u, v):
            if not 13 <= u <= 41:
                return None
            k = (u - 13) / 28
            wob = 1.1 * math.sin(u * 0.75 - f * math.pi / 3)
            half = 3.4 * (1 - k) ** 0.6
            if abs(v - wob * k * 1.4) > half:
                return None
            return 1 - abs(v - wob * k) / max(half, 0.5) * 0.75 - k * 0.2
        paint(px, blade, [rgb(c) for c in ("a51d12", "e0461a", "ff8a24", "ffc84a", "fff3b0")])
        grip(px, DARK)
        paint(px, lambda u, v: 0.6 - v / 14 if 10.8 <= u <= 13.4 and abs(v) <= 6 - abs(u - 12) else None, [rgb(c) for c in ("2b1614", "5a2a20", "8a4028")])
        paint(px, blob(3, 0, 2.2, 2.2), [rgb("a51d12"), rgb("ff8a24"), rgb("ffe08a")])
        outline(px, rgb("2a0d0a"))
        frames.append(px)
    return frames


def frostfang():
    px = canvas()
    def blade(u, v):
        if not 13 <= u <= 42:
            return None
        k = (u - 13) / 29
        jag = 1.5 if int(u * 0.45) % 2 else 0.2
        half = (4.0 - 3.2 * k) + jag * (1 - k)
        return None if abs(v) > half else 0.55 - v / half * 0.5 + (0.12 if int(u + v * 2) % 5 == 0 else 0)
    paint(px, blade, [rgb(c) for c in ("2f6fb0", "5aa9e0", "9ad9f7", "d9f6ff", "ffffff")])
    grip(px, [rgb(c) for c in ("1d3350", "2c4d74", "48729e")])
    paint(px, lambda u, v: 0.5 - v / 14 if abs(u - 12 - abs(v) * 0.35) <= 1.3 and abs(v) <= 6.5 else None, STEEL)
    outline(px, rgb("12304f"))
    return [px]


def reaper():
    px = canvas()
    paint(px, bar(3, 36, 2.2), DARK)
    def blade(u, v):
        # A crescent hooking off the top of the shaft toward the upper left
        d1 = math.hypot(u - 24, v + 1.5)
        d2 = math.hypot(u - 21.2, v + 1.0)
        if v > 1.5 or d1 > 13 or d2 < 11.4:
            return None
        return min(0.99, (d2 - 11.4) / 4.6 * 0.9 + 0.05)
    paint(px, blade, [rgb(c) for c in ("e7a8ff", "b45cf0", "7a2fc0", "4a1a86")])
    paint(px, blob(35, 0, 2.6, 2.6), [rgb("4a1a86"), rgb("b45cf0"), rgb("f3d2ff")])
    paint(px, blob(3.5, 0, 1.9, 1.9), [rgb("4a1a86"), rgb("b45cf0")])
    outline(px, rgb("0d0816"))
    return [px]


def katana():
    px = canvas()
    def blade(u, v):
        if not 14 <= u <= 43:
            return None
        c = -0.012 * (u - 14) ** 2 * 0.35
        half = 1.7 if u < 39 else 1.7 * (43 - u) / 4
        return None if abs(v - c) > half else 0.5 - (v - c) / 3.4
    paint(px, blade, STEEL)
    paint(px, lambda u, v: (0.9 if int(u * 0.9) % 2 else 0.2) if 2.5 <= u <= 12.5 and abs(v) <= 1.4 else None, [rgb("7a1420"), rgb("b8202e"), rgb("f0e2c8")])
    paint(px, lambda u, v: 0.6 - v / 10 if 12.3 <= u <= 14.3 and abs(v) <= 3.4 else None, GOLD)
    outline(px, rgb("1a1c24"))
    return [px]


def plasma():
    frames = []
    for f in range(4):
        px = canvas()
        g = (0, 0.15, 0.3, 0.15)[f]
        def blade(u, v):
            if not 13 <= u <= 42 or abs(v) > 2.4:
                return None
            if u > 40.5 and abs(v) > 1.2:
                return None
            return 1 - abs(v) / 2.4 * (0.9 - g)
        paint(px, blade, [rgb(c) for c in ("0fa36b", "25d78e", "7dffc6", "f0fff9")])
        paint(px, bar(2.5, 13, 3.2), STEEL)
        paint(px, lambda u, v: 0.1 if (5 <= u <= 6 or 8 <= u <= 9) and abs(v) <= 1.6 else None, DARK)
        paint(px, blob(11.2, 0, 1.2, 1.2), [rgb("ff5a4a"), rgb("ffb0a0")])
        outline(px, rgb("0a3a2a"))
        frames.append(px)
    return frames


def candy():
    px = canvas()
    def cane(u, v):
        on = 3 <= u <= 33 and abs(v) <= 1.9
        d = math.hypot(u - 33, v + 4.6)
        hook = u >= 32.6 and 2.7 <= d <= 6.5
        end = 29 <= u <= 33 and abs(v + 9.2) <= 1.9
        if not (on or hook or end):
            return None
        s = u if on else u + v
        return 0.95 if int(s * 0.42 + v * 0.25 + 100) % 2 else 0.2
    paint(px, cane, [rgb("c21f32"), rgb("e8384a"), rgb("fdf3f0")])
    paint(px, blob(12, 3, 2.4, 2.2), [rgb("1f7a3c"), rgb("35a857")])
    paint(px, blob(12, -3, 2.4, 2.2), [rgb("1f7a3c"), rgb("35a857")])
    paint(px, blob(12, 0, 1.5, 1.5), GOLD)
    outline(px, rgb("5a0f1a"))
    return [px]


def crystal():
    px = canvas()
    def blade(u, v):
        if not 13 <= u <= 43:
            return None
        half = 5.0 if u < 34 else 5.0 * (43 - u) / 9
        if u < 16:
            half = 2.4 + (u - 13) * 0.85
        if abs(v) > half:
            return None
        facet = (u * 0.7 + v) % 9
        return 0.35 + (0.4 if v < 0 else 0.0) + (0.2 if facet < 2 else 0)
    paint(px, blade, [rgb(c) for c in ("8a2f9e", "b14fd0", "dc86f0", "f6c4ff", "fff0ff")])
    grip(px, LEATHER, 2, 11, 2.6)
    paint(px, lambda u, v: 0.6 - v / 16 if 10.8 <= u <= 13 and abs(v) <= 7 else None, GOLD)
    paint(px, blob(2.8, 0, 2.1, 2.1), GOLD)
    outline(px, rgb("35103f"))
    return [px]


def rosethorn():
    px = canvas()
    paint(px, bar(12, 42, 3.4, 0.35, 7), [rgb(c) for c in ("1d5a33", "2f8a4a", "63c274", "b8f0b0")])
    for u0, side in ((18, 1), (23, -1), (28, 1), (33, -1)):
        paint(px, lambda u, v, u0=u0, side=side: 0.7 if 0 <= (u - u0) <= 3 and 1 <= side * v <= 1.2 + (3 - (u - u0)) * 0.95 else None, [rgb("2f8a4a"), rgb("8adf8a")])
    grip(px, LEATHER)
    paint(px, blob(12.5, 0, 4.2, 4.2), [rgb(c) for c in ("8c1230", "c81f46", "ee4a70")])
    paint(px, lambda u, v: 0.2 if 1.4 < math.hypot(u - 12.5, v) < 2.4 and u + v > 11 else None, [rgb("7a0f2a"), rgb("ff9db4")])
    paint(px, blob(12.5, 0, 0.9, 0.9), [rgb("ffc0d0")])
    outline(px, rgb("12301c"))
    return [px]


def halberd():
    px = canvas()
    paint(px, bar(1, 36, 2.0), LEATHER)
    paint(px, bar(33, 44, 3.6, 0.2, 7), STEEL)
    def axe(u, v):
        if v > -0.8 or v < -9.5:
            return None
        spread = 2.2 + (-v) * 0.62
        return None if abs(u - 30) > spread or math.hypot(u - 30, v + 1) > 9.4 else 0.25 + (-v) / 9.5 * 0.7
    paint(px, axe, GOLD)
    paint(px, lambda u, v: 0.5 if 0.8 <= v <= 6.5 and abs(u - 30) <= (6.5 - v) * 0.5 else None, GOLD)
    outline(px, rgb("2c1a0c"))
    return [px]


def bone():
    px = canvas()
    def blade(u, v):
        if not 12 <= u <= 40:
            return None
        top = -5.4 + (0.9 if int(u * 0.6) % 3 == 0 else 0)
        if u > 34:
            top += (u - 34) * 0.75
        return None if not top <= v <= 1.6 else 0.35 + (-v) / 9 + (0.15 if int(u * 1.3 + v) % 7 == 0 else 0)
    paint(px, blade, [rgb(c) for c in ("9a8f78", "c9bfa4", "e9e2cc", "fbf8ec")])
    paint(px, bar(3, 13, 2.6), [rgb("b5aa90"), rgb("e9e2cc")])
    paint(px, blob(3.2, 1.6, 1.9, 1.9), [rgb("c9bfa4"), rgb("fbf8ec")])
    paint(px, blob(3.2, -1.6, 1.9, 1.9), [rgb("c9bfa4"), rgb("fbf8ec")])
    outline(px, rgb("3b3426"))
    return [px]


def starwand():
    frames = []
    for f in range(4):
        px = canvas()
        paint(px, bar(3, 28, 2.2), [rgb("4a3a9a"), rgb("6e5ad0"), rgb("a596f4")])
        def star(u, v):
            du, dv = u - 33, v
            r = math.hypot(du, dv)
            a = math.atan2(dv, du)
            lim = 4.0 + 4.2 * max(0, math.cos(a * 5)) ** 1.6 if True else 0
            return None if r > lim else 1 - r / 9 - (0.12 if f in (1, 2) else 0)
        paint(px, star, GOLD)
        sx = [(38, -6), (27, 6), (40, 5), (28, -7)][f]
        paint(px, blob(sx[0], sx[1], 1.0, 1.0), [rgb("fff2a0"), rgb("ffffff")])
        outline(px, rgb("3a2708"))
        frames.append(px)
    return frames


def hammer():
    px = canvas()
    paint(px, bar(2, 30, 2.6), LEATHER)
    paint(px, lambda u, v: 0.5 - v / 22 + (0.12 if abs(u - 31) < 2 else 0) if 25 <= u <= 37 and abs(v) <= 9.5 else None, [rgb(c) for c in ("3d4658", "5f6c84", "8b9ab4", "c0cce0")])
    paint(px, lambda u, v: 0.7 if 25 <= u <= 37 and 6.4 <= abs(v) <= 7.8 else None, GOLD)
    bolt = [(35, -3), (33, -1), (32, 0), (31.5, 1.5), (30, 0.5), (28.5, 2)]
    for bu, bv in bolt:
        paint(px, blob(bu, bv, 1.3, 1.3), [rgb("7fe8ff"), rgb("e6fcff")])
    paint(px, blob(2.8, 0, 1.9, 1.9), GOLD)
    outline(px, rgb("161b26"))
    return [px]


WEAPONS = {"ember_blade": ember, "frostfang": frostfang, "void_reaper": reaper, "katana": katana, "plasma_blade": plasma, "candy_cane": candy,
           "crystal_greatsword": crystal, "rosethorn": rosethorn, "golden_halberd": halberd, "bone_cleaver": bone, "star_wand": starwand, "storm_hammer": hammer}

# Bigger in the hand than a normal sword, so 32x32 art reads as a big weapon
BIG = {
    "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 7.0, 2.0], "scale": [1.45, 1.45, 0.95]},
    "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 7.0, 2.0], "scale": [1.45, 1.45, 0.95]},
    "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.5, 1.13], "scale": [0.74, 0.74, 0.68]},
    "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.5, 1.13], "scale": [0.74, 0.74, 0.68]},
}


def weapons():
    for name, make in WEAPONS.items():
        frames = make()
        image = Image.new("RGBA", (S, S * len(frames)))
        for i, px in enumerate(frames):
            for (x, y), c in px.items():
                image.putpixel((x, i * S + y), c + (255,))
        path = out(f"textures/item/weapon/{name}.png")
        image.save(path)
        if len(frames) > 1:
            dump(f"textures/item/weapon/{name}.png.mcmeta", {"animation": {"frametime": 3, "interpolate": False}})
        dump(f"models/item/weapon/{name}.json", {"parent": "vanity:item/big_weapon", "textures": {"layer0": f"vanity:item/weapon/{name}"}})
        dump(f"items/weapon/{name}.json", {"model": {"type": "minecraft:model", "model": f"vanity:item/weapon/{name}"}})
    dump("models/item/big_weapon.json", {"parent": "minecraft:item/handheld", "display": BIG})


# ---------------------------------------------------------------- cosmetics (3D models)
# Head models: the head is x 4..12, y 0..8, z 4..12 (front is -z). Body models: the body is x 4..12, y 2..14, z 6..10.
# Colors: a 4x4 sheet of 4x4-pixel swatches; "tint" swatches are near-white and take the cosmetic's color.

class Model:
    def __init__(self):
        self.colors = []
        self.elements = []

    def color(self, c):
        if c not in self.colors:
            self.colors.append(c)
        return self.colors.index(c)

    def box(self, x0, y0, z0, x1, y1, z1, c, rot=None, glow=0):
        tint = c.startswith("*")
        i = self.color(c.lstrip("*"))
        u, v = (i % 4) * 4, (i // 4) * 4
        faces = {}
        for face, (w, h) in {"north": (x1 - x0, y1 - y0), "south": (x1 - x0, y1 - y0), "east": (z1 - z0, y1 - y0), "west": (z1 - z0, y1 - y0),
                             "up": (x1 - x0, z1 - z0), "down": (x1 - x0, z1 - z0)}.items():
            if w <= 0 or h <= 0:
                continue
            faces[face] = {"uv": [u, v, u + max(1, min(4, round(w))), v + max(1, min(4, round(h)))], "texture": "#0"}
            if tint:
                faces[face]["tintindex"] = 0
        e = {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces}
        if rot:
            axis, angle, origin = rot
            e["rotation"] = {"axis": axis, "angle": angle, "origin": list(origin)}
        if glow:
            e["light_emission"] = glow
        self.elements.append(e)

    def sym(self, x0, y0, z0, x1, y1, z1, c, rot=None, glow=0):
        """The box and its mirror image on the other side."""
        self.box(x0, y0, z0, x1, y1, z1, c, rot, glow)
        r = rot
        if rot:
            axis, angle, o = rot
            r = (axis, angle if axis == "x" else -angle, (16 - o[0], o[1], o[2]))
        self.box(16 - x1, y0, z0, 16 - x0, y1, z1, c, r, glow)

    def mirrored(self):
        m = Model()
        m.colors = self.colors
        for e in self.elements:
            e = json.loads(json.dumps(e))
            f, t = e["from"], e["to"]
            f[0], t[0] = 16 - t[0], 16 - f[0]
            e["faces"] = {{"east": "west", "west": "east"}.get(k, k): v for k, v in e["faces"].items()}
            if "rotation" in e:
                r = e["rotation"]
                if r["axis"] != "x":
                    r["angle"] = -r["angle"]
                r["origin"][0] = 16 - r["origin"][0]
            m.elements.append(e)
        return m

    def save(self, name, default=None, texture=None):
        texture = texture or name
        rnd = random.Random(name)
        image = Image.new("RGBA", (16, 16))
        for i, c in enumerate(self.colors):
            for y in range(4):
                for x in range(4):
                    k = 1 + rnd.uniform(-0.07, 0.05) - (0.06 if y == 3 else 0)
                    image.putpixel(((i % 4) * 4 + x, (i // 4) * 4 + y), tuple(max(0, min(255, int(q * k))) for q in rgb(c)) + (255,))
        image.save(out(f"textures/item/cosmetic/{texture}.png"))
        dump(f"models/item/cosmetic/{name}.json", {"gui_light": "side", "textures": {"0": f"vanity:item/cosmetic/{texture}", "particle": f"vanity:item/cosmetic/{texture}"}, "elements": self.elements})
        model = {"type": "minecraft:model", "model": f"vanity:item/cosmetic/{name}"}
        if default:
            model["tints"] = [{"type": "minecraft:dye", "default": int(default, 16) - (1 << 24)}]
        dump(f"items/cosmetic/{name}.json", {"model": model})


W, W2 = "*ffffff", "*d8d8d8"   # tinted light and darker shade


def ring(m, y0, y1, r, c, thick=1.0, glow=0):
    """An octagon ring around the head."""
    side = r * 0.8284 + 0.02
    a, b = 8 - side / 2, 8 + side / 2
    for angle in (0, 45):
        rot = ("y", angle, (8, 8, 8)) if angle else None
        m.box(a, y0, 8 - r, b, y1, 8 - r + thick, c, rot, glow)
        m.box(a, y0, 8 + r - thick, b, y1, 8 + r, c, rot, glow)
        m.box(8 - r, y0, a, 8 - r + thick, y1, b, c, rot, glow)
        m.box(8 + r - thick, y0, a, 8 + r, y1, b, c, rot, glow)


def cosmetics():
    m = Model()                                            # crown
    for x0, z0, x1, z1 in ((2.8, 2.8, 13.2, 3.8), (2.8, 12.2, 13.2, 13.2), (2.8, 3.8, 3.8, 12.2), (12.2, 3.8, 13.2, 12.2)):
        m.box(x0, 7.6, z0, x1, 10, z1, W)
    for x in (2.8, 7.2, 11.6):
        for z in (2.8, 12.2):
            m.box(x, 10, z, x + 1.6, 12.4 if x == 7.2 else 11.6, z + 1, W2)
    for x in (2.8, 12.2):
        m.box(x, 10, 7.2, x + 1, 12.4, 8.8, W2)
    m.box(7.1, 8, 2.4, 8.9, 9.6, 2.9, "e0304a")
    m.sym(3.8, 8.2, 2.5, 5, 9.4, 2.9, "3a8ff0")
    m.save("crown", "f6c63c")

    m = Model()                                            # top hat
    m.box(1.5, 8.9, 1.5, 14.5, 9.9, 14.5, W)
    m.box(4, 9.9, 4, 12, 18, 12, W)
    m.box(3.8, 9.9, 3.8, 12.2, 11.7, 12.2, "b8283c")
    m.save("top_hat", "2a2a34")

    m = Model()                                            # halo
    ring(m, 13, 14, 4.8, W, 1.1, 15)
    m.save("halo", "ffe88a")

    m = Model()                                            # cat ears
    for w, y in ((3.4, 0), (2.4, 1.4), (1.4, 2.6)):
        m.sym(5.1 - w / 2, 8.8 + y, 7.2, 5.1 + w / 2, 8.8 + y + 1.5, 8.8, W, ("z", 0, (5, 9, 8)))
    m.sym(4.3, 9, 6.9, 5.9, 10.6, 7.3, "f29ab0")
    m.save("cat_ears", "3a3540")

    m = Model()                                            # bunny ears
    m.sym(4.6, 8.8, 7.4, 6.8, 16.4, 8.8, W, ("z", 22.5, (6, 9, 8)))
    m.sym(5.1, 9.6, 7.1, 6.3, 15.6, 7.5, "f7a8bc", ("z", 22.5, (6, 9, 8)))
    m.save("bunny_ears", "f4f0ec")

    m = Model()                                            # horns
    m.sym(3.4, 7.8, 5, 5.6, 10.4, 7.2, W, ("z", 22.5, (4.5, 8, 6)))
    m.sym(2.4, 10, 5.3, 4, 12.2, 6.9, W)
    m.sym(2.8, 12, 5.6, 3.8, 14, 6.6, W2, ("z", -22.5, (3.3, 12, 6)))
    m.save("horns", "c42a30")

    m = Model()                                            # wizard hat
    m.box(0.8, 8.9, 0.8, 15.2, 9.8, 15.2, W)
    m.box(3.6, 9.8, 3.6, 12.4, 12.6, 12.4, W)
    m.box(3.4, 9.8, 3.4, 12.6, 11.2, 12.6, "f0c040")
    m.box(4.9, 12.6, 5.1, 11.1, 15.8, 11.3, W)
    m.box(6.1, 15.8, 6.9, 9.9, 18.8, 10.7, W, ("x", -22.5, (8, 15.8, 9)))
    m.box(6.9, 18.2, 9, 9.1, 21, 11.2, W2, ("x", -45, (8, 18.6, 10)))
    m.box(7, 13.2, 4.8, 9, 15.2, 5.2, "fff2a0", ("z", 45, (8, 14.2, 5)), 10)
    m.save("wizard_hat", "4a3aa8")

    m = Model()                                            # santa hat
    m.box(2.7, 7.4, 2.7, 13.3, 9.8, 13.3, "fbfbfb")
    m.box(3.6, 9.8, 3.6, 12.4, 12.4, 12.4, W)
    m.box(4.8, 12.4, 4.8, 11.6, 14.8, 11.4, W)
    m.box(7.4, 13.2, 6, 13, 16, 10.4, W, ("z", -22.5, (8, 14, 8)))
    m.box(12, 10.6, 6.6, 14.6, 14.4, 9.6, W2)
    m.box(11.8, 7.8, 6.6, 15, 11, 9.8, "ffffff")
    m.save("santa_hat", "d02434")

    m = Model()                                            # antlers
    m.sym(4.4, 8.6, 7.4, 5.6, 14, 8.6, W, ("z", 22.5, (5, 9, 8)))
    m.sym(0.6, 12.6, 7.5, 1.6, 17.4, 8.5, W)
    m.sym(1.4, 13, 7.5, 3.6, 14, 8.5, W)
    m.sym(3.6, 13, 7.5, 4.5, 16.4, 8.5, W2)
    m.sym(-1.4, 14.4, 7.5, 0.8, 15.3, 8.5, W2)
    m.sym(-1.4, 15, 7.5, -0.6, 17, 8.5, W2)
    m.save("antlers", "8a5c38")

    m = Model()                                            # flower crown
    ring(m, 8, 9.2, 6.6, "3f8f48", 0.9)
    rnd = random.Random(4)
    for k in range(10):
        a = math.tau * k / 10
        x, z = 8 + 6.4 * math.cos(a), 8 + 6.4 * math.sin(a)
        c = W if k % 2 else ("ffd45a", "b48af0", "ffffff")[k // 2 % 3]
        m.box(x - 1.3, 8.1, z - 1.3, x + 1.3, 10.1, z + 1.3, c, ("y", 45 if k % 2 else 0, (x, 9, z)))
        m.box(x - 0.5, 10.1, z - 0.5, x + 0.5, 10.5, z + 0.5, "f0a030")
    m.save("flower_crown", "ff7fa8")

    m = Model()                                            # headphones
    m.box(2.6, 9, 7, 13.4, 10.2, 9, "2c2f3a")
    m.sym(2.2, 4, 7.1, 3, 9.6, 8.9, "2c2f3a")
    m.sym(1.4, 1.6, 5.6, 3.2, 6.4, 10.4, W)
    m.sym(0.9, 2.6, 6.6, 1.5, 5.4, 9.4, "f4f6fa")
    m.save("headphones", "36c8f0")

    # Face
    m = Model()
    m.box(3.1, 4.6, 2.5, 12.9, 5.3, 3.2, "16161c")
    m.sym(4, 2.9, 2.4, 7.4, 5, 3, W)
    m.sym(4.4, 4.1, 2.3, 5.4, 4.7, 2.5, "8f98b0")
    m.sym(2.7, 4.5, 2.8, 3.2, 5.2, 9, "16161c")
    m.save("shades", "1c1c28")

    m = Model()
    for y0, y1 in ((2.4, 2.9), (4.9, 5.4)):
        m.sym(4, y0, 2.4, 7.3, y1, 3, W)
    m.sym(3.8, 2.6, 2.4, 4.3, 5.2, 3, W)
    m.sym(7, 2.6, 2.4, 7.5, 5.2, 3, W)
    m.box(7.4, 4, 2.4, 8.6, 4.5, 3, W)
    m.sym(2.7, 4.4, 2.6, 3.8, 4.9, 3.1, W2)
    m.sym(2.7, 4.4, 2.8, 3.2, 4.9, 9, W2)
    m.save("glasses", "d8a840")

    m = Model()
    m.box(8.7, 2.8, 2.5, 11.9, 5.4, 3, W)
    m.box(2.9, 5.2, 2.7, 13.1, 5.9, 3.1, W2)
    m.box(2.8, 5.2, 13, 13.2, 5.9, 13.3, W2)
    m.sym(2.7, 5.2, 2.7, 3, 5.9, 13.3, W2)
    m.save("eyepatch", "1c1a20")

    m = Model()
    m.box(2.8, -0.4, 2.6, 13.2, 3.1, 3.2, W)
    m.sym(2.6, -0.4, 2.6, 3.2, 3.1, 13.3, W)
    m.box(2.8, 0.8, 12.9, 13.2, 3.1, 13.5, W)
    m.box(6.4, 0.2, 13.5, 9.6, 2.6, 14.6, W2)
    m.box(5.8, -4, 13.8, 7.6, 0.6, 14.4, W2, ("z", -22.5, (7, 0, 14)))
    m.box(8.4, -3, 13.8, 10.2, 0.6, 14.4, W, ("z", 22.5, (9, 0, 14)))
    m.save("bandana", "b8283c")

    # Back: wings are two models (right and left) so they flap; the hinge is at x 8, z 11
    def wings(name, default, build):
        right = Model()
        build(right)
        right.save(name + "_right", default, name)
        right.mirrored().save(name + "_left", default, name)

    def angel(m):
        m.box(8.4, 11, 11, 17, 13, 12, W)
        m.box(15.5, 12, 11.05, 20.5, 14, 11.95, W, ("z", 22.5, (16, 12, 11.5)))
        for k in range(9):
            x = 9 + k * 1.35
            length = 5.5 + 6.5 * math.sin((k + 1) / 9 * math.pi * 0.72)
            top = 11.5 + (0.45 * max(0, k - 5))
            m.box(x, top - length, 11.1 + (k % 2) * 0.25, x + 1.6, top, 11.6 + (k % 2) * 0.25, W if k % 2 else W2)
        for k in range(6):
            m.box(9 + k * 1.5, 8.2 - (k % 2) * 0.6, 10.85, 10.6 + k * 1.5, 11.4, 11.15, W)
    wings("angel_wings", "f6f8ff", angel)

    def dragon(m):
        m.box(8.2, 11, 11, 16, 12.4, 12.2, W2, ("z", 22.5, (8.2, 11.6, 11.6)))
        m.box(14.8, 13.8, 11.1, 15.9, 16.6, 12.1, "e8e0d0")
        for k, (angle, length) in enumerate(((0, 9), (-22.5, 11), (-45, 11.5))):
            m.box(15, 13.6, 11.2, 15 + length, 14.6, 12, W2, ("z", angle, (15, 14.1, 11.6)))
        steps = 11
        for k in range(steps):
            x = 8.8 + k * 1.35
            t = k / (steps - 1)
            top = 11.6 + 2.6 * min(1, t * 2) if t < 0.5 else 14.2
            bottom = 2.6 + 2.2 * abs(math.sin(k * 0.78)) + 5.5 * max(0, t - 0.55) * 1.6
            m.box(x, bottom, 11.5, x + 1.4, top, 11.8, W)
    wings("dragon_wings", "7a2038", dragon)

    def butterfly(m):
        for k in range(10):
            x = 8.4 + k * 1.25
            t = (k + 0.5) / 10
            half = 5.6 * math.sin(math.pi * min(1, t * 0.85 + 0.08)) ** 0.8
            m.box(x, 13.6 - half * 0.75 + t * 2.5, 11.3, x + 1.27, 13.6 + half * 0.85 + t * 2.5, 11.7, W)
            m.box(x + 0.1, 13.6 + half * 0.85 + t * 2.5 - 0.9, 11.2, x + 1.17, 13.6 + half * 0.85 + t * 2.5 + 0.2, 11.8, "1c1826")
        for k in range(7):
            x = 8.4 + k * 1.25
            t = (k + 0.5) / 7
            half = 3.6 * math.sin(math.pi * min(1, t * 0.85 + 0.1)) ** 0.8
            m.box(x, 6.2 - half - t * 1.6, 11.35, x + 1.27, 7.4 + half * 0.6 - t * 1.6, 11.75, W2)
            m.box(x + 0.1, 6.2 - half - t * 1.6 - 0.2, 11.25, x + 1.17, 6.2 - half - t * 1.6 + 0.8, 11.85, "1c1826")
        for x, y in ((13, 16), (16, 17.4), (12.4, 5.4)):
            m.box(x, y, 11.1, x + 1.4, y + 1.4, 11.9, "ffffff")
    wings("butterfly_wings", "ff8a2a", butterfly)

    m = Model()
    m.box(4.4, 3.4, 11, 11.6, 12, 14.6, W)
    m.box(4.2, 9.6, 10.9, 11.8, 12.6, 14.9, W2)
    m.box(5.4, 4, 14.6, 10.6, 8, 16, W2)
    m.box(7.3, 8.8, 14.8, 8.7, 10.6, 15.3, "f0c040")
    m.sym(3, 3.8, 11.6, 4.4, 7.4, 14, W2)
    m.sym(4.5, 4, 5.2, 5.7, 14.6, 5.6, W2)
    m.sym(4.5, 14.2, 5.2, 5.7, 14.8, 11.2, W2)
    m.save("backpack", "a0623a")

    m = Model()
    m.sym(3.6, 3, 11.2, 7.4, 12.4, 15, W)
    m.sym(4.2, 12.4, 11.8, 6.8, 13.8, 14.4, "e04038")
    m.sym(3.4, 9.4, 11, 7.6, 10.4, 15.2, "3a4050")
    m.sym(4.4, 1.6, 12, 6.6, 3, 14.2, "3a4050")
    m.sym(4.9, -1.6, 12.5, 6.1, 1.6, 13.7, "ffb030", None, 15)
    m.sym(5.2, -3.4, 12.8, 5.8, -1.6, 13.4, "fff0a0", None, 15)
    m.box(7.2, 6, 11, 8.8, 9, 12.6, "3a4050")
    m.save("jetpack", "c8d0dc")

    # Pets: small, floating by your shoulder, centered on 8 8 8, front is -z
    m = Model()                                            # slime blob
    m.box(4, 4, 4, 12, 11, 12, W)
    m.box(4.8, 11, 4.8, 11.2, 12, 11.2, W2)
    m.sym(5, 7.4, 3.8, 6.6, 9.4, 4.1, "1c2430")
    m.sym(5.1, 8.6, 3.7, 5.7, 9.2, 3.9, "ffffff")
    m.box(7.2, 6, 3.8, 8.8, 6.6, 4.1, "1c2430")
    m.save("blob", "6fd86a")

    m = Model()                                            # ghost
    m.box(4.4, 5, 4.4, 11.6, 13, 11.6, W, None, 6)
    m.box(5.2, 13, 5.2, 10.8, 13.9, 10.8, W, None, 6)
    for x in (4.4, 7.2, 10):
        for z in (4.4, 10):
            m.box(x, 3.2, z, x + 1.6, 5, z + 1.6, W2, None, 6)
    m.sym(5.4, 8.6, 4.2, 6.8, 10.8, 4.5, "20242e")
    m.box(7.3, 6.8, 4.2, 8.7, 8, 4.5, "20242e")
    m.sym(3.2, 7.4, 6.8, 4.4, 9, 8.8, W2, None, 6)
    m.save("ghost", "eef2ff")

    m = Model()                                            # duck
    m.box(5, 4, 5, 11, 8, 12, W)
    m.box(6.5, 6.4, 11.8, 9.5, 8.6, 13.2, W2)
    m.box(5.6, 8, 3.8, 10.4, 12.4, 8.4, W)
    m.box(6.4, 9, 2, 9.6, 10.2, 3.9, "f08a24")
    m.sym(5.4, 10.2, 4.6, 5.7, 11.4, 5.8, "1c1c24")
    m.sym(4.4, 5, 6.4, 5, 7.4, 10.8, W2)
    m.sym(5.8, 3, 6.6, 7.2, 4, 9, "f08a24")
    m.save("duck", "ffd83a")

    m = Model()                                            # penguin
    m.box(4.8, 3.6, 5.2, 11.2, 9.6, 11, W)
    m.box(5.4, 3.8, 4.9, 10.6, 9.2, 5.3, "f6f8fa")
    m.box(5.2, 9.6, 5, 10.8, 14, 10.6, W)
    m.box(5.8, 9.8, 4.7, 10.2, 12.4, 5.1, "f6f8fa")
    m.box(7.1, 10.4, 3.4, 8.9, 11.4, 4.9, "f09a2c")
    m.sym(6, 11.4, 4.6, 6.9, 12.4, 4.9, "14161c")
    m.sym(4, 4.6, 6.6, 4.8, 9.2, 9.4, W2, ("z", -22.5, (4.8, 9, 8)))
    m.sym(5.2, 2.8, 4.4, 7.4, 3.6, 8, "f09a2c")
    m.save("penguin", "2c3448")


# ---------------------------------------------------------------- drawn rune particles (8x8, tinted by the rune's color)

ART = {
    "sparkle": ["........", "...1....", "...2....", ".12321..", "...2....", "...1....", "........", "........"],
    "heart": [".22..22.", "23322332", "23333332", "23333332", ".233332.", "..2332..", "...22...", "........"],
    "snowflake": ["...33...", ".3.33.3.", "..3333..", "33333333", "33333333", "..3333..", ".3.33.3.", "...33..."],
    "petal": ["........", "....22..", "..23332.", ".233332.", ".233322.", ".12322..", ".112....", "........"],
    "bubble": ["..2222..", ".2....2.", "2.33...2", "2.3....2", "2......2", "2......2", ".2....2.", "..2222.."],
    "feather": [".....33.", "....3332", "...33322", "..333322", ".333322.", ".33322..", ".2222...", "2......."],
    "butterfly": ["33....33", "333..333", "33322333", ".332233.", "..3223..", ".332233.", ".33..33.", "........"],
    "moon": ["..333...", ".333....", "333.....", "333.....", "333....3", "3333..33", ".333333.", "..3333.."],
    "pixel": ["........", ".333333.", ".333333.", ".333333.", ".333332.", ".333322.", ".333222.", "........"],
}


def particles():
    for name, rows in ART.items():
        frames = [rows]
        if name == "butterfly":
            frames = [rows, ["." + r[0:3].replace(".", "")[:2].rjust(2, ".") + r[3:5] + r[5:8].replace(".", "")[:2].ljust(2, ".") + "." for r in rows]] * 2
        image = Image.new("RGBA", (8, 8 * len(frames)))
        for i, f in enumerate(frames):
            for y, row in enumerate(f):
                for x, c in enumerate(row):
                    if c != ".":
                        g = {"1": 170, "2": 205, "3": 255}[c]
                        image.putpixel((x, i * 8 + y), (g, g, g, 255 if c != "1" else 170))
        image.save(out(f"particle_art/{name}.png"))


if __name__ == "__main__":
    for d in ("items/weapon", "items/cosmetic", "models/item/weapon", "models/item/cosmetic", "textures/item/weapon", "textures/item/cosmetic"):
        shutil.rmtree(os.path.join(ROOT, d), ignore_errors=True)
    weapons()
    os.makedirs(os.path.join(ROOT, "textures/item/cosmetic"), exist_ok=True)
    cosmetics()
    particles()
