"""Generates the Kréta+ app icons (1024px, no alpha) into the asset catalog.
Run: python3 scripts/make_icons.py  (needs Pillow)"""
import math, os, random, json
from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FONT = os.path.join(ROOT, "App/KretaPlus/Resources/Fonts/KretaDisplay-CondensedExtraBold.ttf")
ASSETS = os.path.join(ROOT, "App/KretaPlus/Resources/Assets.xcassets")

VARIANTS = {
    "AppIcon": dict(bg="#121110", ink="#F2EDE3", pen="#E5322D", grid=(242, 237, 227, 22)),
    "AppIconPaper": dict(bg="#F2EDE3", ink="#121110", pen="#E5322D", grid=(18, 17, 16, 30)),
    "AppIconHighlighter": dict(bg="#F4E04D", ink="#121110", pen="#2346D8", grid=(18, 17, 16, 26)),
}

def hexrgb(h):
    h = h.lstrip("#"); return tuple(int(h[i:i+2], 16) for i in (0, 2, 4))

def wobbly_ellipse(cx, cy, rx, ry, seed, turns=1.12):
    rnd = random.Random(seed)
    pts = []
    n = 220
    phase = rnd.uniform(0, math.tau)
    for i in range(n + 1):
        t = i / n * math.tau * turns + phase
        wob = 1 + 0.035 * math.sin(3 * t + 1.3) + 0.02 * math.sin(7 * t) + (i / n) * 0.06
        pts.append((cx + rx * wob * math.cos(t), cy + ry * wob * math.sin(t) * (1 - 0.04 * math.cos(t))))
    return pts

def make(name, v):
    S = 1024
    img = Image.new("RGB", (S, S), hexrgb(v["bg"]))
    grid = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    g = ImageDraw.Draw(grid)
    step = 64
    for x in range(0, S, step): g.line([(x, 0), (x, S)], fill=v["grid"], width=3)
    for y in range(0, S, step): g.line([(0, y), (S, y)], fill=v["grid"], width=3)
    # red margin line
    g.line([(150, 0), (150, S)], fill=hexrgb(v["pen"]) + (150,), width=6)
    img.paste(grid, (0, 0), grid)
    d = ImageDraw.Draw(img)
    font = ImageFont.truetype(FONT, 780)
    d.text((175, 520), "K", font=font, fill=hexrgb(v["ink"]), anchor="lm")
    fplus = ImageFont.truetype(FONT, 640)
    d.text((735, 560), "+", font=fplus, fill=hexrgb(v["pen"]), anchor="mm")
    # red pen circle around the plus
    pts = wobbly_ellipse(735, 525, 190, 215, seed=len(name))
    layer = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)
    ld.line(pts, fill=hexrgb(v["pen"]) + (255,), width=26, joint="curve")
    layer = layer.filter(ImageFilter.GaussianBlur(0.8))
    img.paste(layer, (0, 0), layer)
    # grain
    rnd = random.Random(7)
    noise = Image.effect_noise((S, S), 40).convert("L")
    img = Image.blend(img, Image.merge("RGB", (noise, noise, noise)), 0.05)
    folder = os.path.join(ASSETS, f"{name}.appiconset")
    os.makedirs(folder, exist_ok=True)
    img.save(os.path.join(folder, "icon.png"))
    contents = {"images": [{"filename": "icon.png", "idiom": "universal", "platform": "ios", "size": "1024x1024"}],
                "info": {"author": "xcode", "version": 1}}
    json.dump(contents, open(os.path.join(folder, "Contents.json"), "w"), indent=2)
    return img

os.makedirs(ASSETS, exist_ok=True)
json.dump({"info": {"author": "xcode", "version": 1}}, open(os.path.join(ASSETS, "Contents.json"), "w"), indent=2)
for k, v in VARIANTS.items():
    make(k, v)
# Preview images used inside the app's icon picker (asset catalogs can't load app icons as images)
for k in VARIANTS:
    folder = os.path.join(ASSETS, f"{k}Preview.imageset")
    os.makedirs(folder, exist_ok=True)
    Image.open(os.path.join(ASSETS, f"{k}.appiconset", "icon.png")).resize((240, 240), Image.LANCZOS).save(os.path.join(folder, "preview.png"))
    json.dump({"images": [{"filename": "preview.png", "idiom": "universal"}], "info": {"author": "xcode", "version": 1}},
              open(os.path.join(folder, "Contents.json"), "w"), indent=2)
# Accent colour
ac = os.path.join(ASSETS, "AccentColor.colorset"); os.makedirs(ac, exist_ok=True)
json.dump({"colors": [{"idiom": "universal", "color": {"color-space": "srgb", "components": {"red": "0.898", "green": "0.196", "blue": "0.176", "alpha": "1.000"}}}],
           "info": {"author": "xcode", "version": 1}}, open(os.path.join(ac, "Contents.json"), "w"), indent=2)
print("ok")
