#!/usr/bin/env python3
"""Lens GX6 v1.5 mock renders (not device screenshots).

Draws the v1.5 GX design-system surfaces with Pillow so the polish can
be reviewed without a phone: viewfinder (dark HUD + tip card),
settings dark, settings light, and the camera error state.
Original artwork only. Copyright (c) 2026 GeniusX6 (Adhip Pandey).
"""
import math
import os
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.join(os.path.dirname(__file__), "..", "screenshots-v1.5")
W, H = 540, 1170

# GX design-system tokens
GX_BLACK = (7, 10, 18)
SURFACE1 = (13, 18, 25)
SURFACE2 = (17, 22, 31)
SURFACE3 = (26, 34, 48)
STROKE = (35, 45, 61)
RED = (232, 38, 45)
RED_STRONG = (216, 31, 38)
GREEN = (34, 197, 94)
GREEN_STRONG = (21, 128, 61)
TEXT = (242, 245, 249)
TEXT2 = (168, 179, 194)
TEXT3 = (124, 135, 152)
LIGHT_BG = (247, 248, 250)
LIGHT_CARD = (255, 255, 255)
LIGHT_STROKE = (217, 222, 231)
LIGHT_TEXT = (17, 24, 39)
LIGHT_TEXT2 = (71, 85, 105)


def font(size, bold=False):
    names = [
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold
        else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf" if bold
        else "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
    ]
    for n in names:
        if os.path.exists(n):
            return ImageFont.truetype(n, size)
    return ImageFont.load_default()


def rr(d, box, r, fill, outline=None, width=1):
    d.rounded_rectangle(box, radius=r, fill=fill, outline=outline, width=width)


def text(d, xy, s, size=28, color=TEXT, bold=False, anchor="la"):
    d.text(xy, s, font=font(size, bold), fill=color, anchor=anchor)


def wrap(d, s, size, max_w, bold=False):
    words, lines, cur = s.split(), [], ""
    f = font(size, bold)
    for w in words:
        t = (cur + " " + w).strip()
        if d.textlength(t, font=f) <= max_w:
            cur = t
        else:
            lines.append(cur)
            cur = w
    if cur:
        lines.append(cur)
    return lines


def scene(d):
    """Simple original gradient 'preview' scene: sky, sun, hills."""
    for y in range(H):
        t = y / H
        d.line([(0, y), (W, y)], fill=(int(24 + 30 * t), int(42 + 40 * t), int(72 + 30 * t)))
    d.ellipse([W - 190, 150, W - 70, 270], fill=(250, 204, 21))
    for i, (base, col) in enumerate([(760, (22, 68, 52)), (880, (16, 52, 42)), (1010, (10, 36, 30))]):
        pts = [(0, H)]
        for x in range(0, W + 1, 20):
            pts.append((x, base + int(46 * math.sin((x / W) * math.pi * (1.4 + i * 0.5) + i))))
        pts.append((W, H))
        d.polygon(pts, fill=col)


def top_bar(d):
    d.rectangle([0, 0, W, 104], fill=(10, 14, 20))
    icons = [("⚡", TEXT3), ("HDR", GREEN), ("▦", TEXT3), ("◐", GREEN)]
    x = 24
    for glyph, col in icons:
        d.ellipse([x, 20, x + 64, 84], fill=SURFACE3, outline=(70, 82, 100), width=1)
        text(d, (x + 32, 52), glyph, 24 if len(glyph) > 1 else 30, col, bold=True, anchor="mm")
        x += 80
    text(d, (W - 150, 52), "GX", 26, (255, 59, 48), bold=True, anchor="mm")
    text(d, (W - 112, 52), "6", 26, GREEN, bold=True, anchor="mm")
    d.ellipse([W - 88, 20, W - 24, 84], fill=SURFACE3, outline=(70, 82, 100), width=1)
    text(d, (W - 56, 52), "⚙", 30, TEXT, bold=True, anchor="mm")


def mp_bar(d):
    rr(d, [120, 122, 420, 186], 32, (10, 14, 20))
    for i, (label, active) in enumerate([("200M", False), ("50M", False), ("24M", True), ("12M", False)]):
        text(d, (168 + i * 72, 154), label, 26, GREEN if active else TEXT,
             bold=active, anchor="mm")


def bottom_bar(d, mode="PHOTO"):
    d.rectangle([0, H - 330, W, H], fill=(10, 14, 20))
    # lens pills
    rr(d, [96, H - 322, 444, H - 252], 35, SURFACE3)
    for i, (label, active) in enumerate([(".6", False), ("1×", True), ("2", False), ("3", False), ("5", False)]):
        cx = 140 + i * 66
        if active:
            d.ellipse([cx - 30, H - 318, cx + 30, H - 256], fill=(51, 65, 85), outline=GREEN, width=2)
        text(d, (cx, H - 287), label, 26, TEXT, bold=active, anchor="mm")
    # modes
    modes = ["SLO-MO", "VIDEO", "PHOTO", "PORTRAIT", "NIGHT"]
    x = 14
    for m in modes:
        active = m == mode
        label = ("• " + m) if active else m
        text(d, (x, H - 205), label, 19, TEXT if active else TEXT3, bold=active, anchor="lm")
        x += int(d.textlength(label, font=font(19, active))) + 20
    # gallery / shutter / flip
    rr(d, [52, H - 142, 122, H - 72], 16, SURFACE2, outline=(90, 100, 118), width=2)
    text(d, (87, H - 107), "▦", 30, TEXT3, bold=True, anchor="mm")
    d.ellipse([W // 2 - 58, H - 165, W // 2 + 58, H - 49], outline=(255, 255, 255), width=7)
    d.ellipse([W // 2 - 44, H - 151, W // 2 + 44, H - 63], fill=(255, 255, 255))
    d.ellipse([W - 122, H - 142, W - 52, H - 72], fill=SURFACE3, outline=(70, 82, 100), width=1)
    text(d, (W - 87, H - 107), "⟲", 34, TEXT, bold=True, anchor="mm")


def tip_card(d):
    rr(d, [24, H - 680, W - 24, H - 356], 36, SURFACE1, outline=STROKE, width=2)
    text(d, (56, H - 646), "T I P", 20, GREEN, bold=True)
    text(d, (56, H - 606), "Your real lenses are", 34, TEXT, bold=True)
    text(d, (56, H - 564), "one tap away", 34, TEXT, bold=True)
    lines = wrap(d, "The .6 · 1× · 2 · 3 · 5 pills switch the phone's actual "
                    "lenses — not digital zoom.", 23, W - 112)
    y = H - 518
    for ln in lines:
        text(d, (56, y), ln, 23, TEXT2)
        y += 30
    rr(d, [56, H - 436, 262, H - 378], 16, RED_STRONG)
    text(d, (159, H - 407), "Got it", 27, (255, 255, 255), bold=True, anchor="mm")
    rr(d, [278, H - 436, 484, H - 378], 16, SURFACE3, outline=STROKE, width=2)
    text(d, (381, H - 407), "Show next time", 25, TEXT, bold=True, anchor="mm")


def viewfinder():
    img = Image.new("RGB", (W, H), GX_BLACK)
    d = ImageDraw.Draw(img)
    scene(d)
    top_bar(d)
    mp_bar(d)
    tip_card(d)
    bottom_bar(d)
    return img


def settings(light=False):
    bg = LIGHT_BG if light else GX_BLACK
    card = LIGHT_CARD if light else SURFACE2
    stroke = LIGHT_STROKE if light else STROKE
    tx = LIGHT_TEXT if light else TEXT
    tx2 = LIGHT_TEXT2 if light else TEXT2
    chip = (238, 241, 245) if light else SURFACE3
    img = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(img)
    # sheet panel
    rr(d, [16, 36, W - 16, H - 16], 36, (255, 255, 255) if light else SURFACE1,
       outline=stroke, width=2)
    rr(d, [W // 2 - 27, 56, W // 2 + 27, 62], 3, (51, 65, 85) if not light else (182, 192, 209))
    text(d, (48, 92), "Lens GX6 settings", 33, tx, bold=True)
    text(d, (48, 140), "Version 1.5 · free, unlimited", 22, tx2)
    rr(d, [W - 150, 84, W - 48, 148], 16, chip, outline=stroke, width=2)
    text(d, (W - 99, 116), "Done", 26, tx, bold=True, anchor="mm")

    y = 196
    def section(title):
        nonlocal y
        text(d, (48, y), title, 22, (21, 128, 61) if light else GREEN, bold=True)
        y += 40

    def cardbox(h):
        nonlocal y
        rr(d, [48, y, W - 48, y + h], 24, card, outline=stroke, width=2)
        top = y
        y += h + 30
        return top

    section("RECOMMENDED FOR THIS PHONE")
    top = cardbox(190)
    text(d, (76, top + 26), "Balanced best for this phone", 25, tx, bold=True)
    text(d, (76, top + 68), "24M · 1× main · Natural", 26, (21, 128, 61) if light else GREEN, bold=True)
    rr(d, [76, top + 112, W - 76, top + 172], 16, RED_STRONG)
    text(d, (W // 2, top + 142), "Apply Recommended", 27, (255, 255, 255), bold=True, anchor="mm")

    section("APPEARANCE")
    top = cardbox(170)
    for i, (label, active) in enumerate([("System", True), ("Dark", False), ("Light", False)]):
        x0 = 76 + i * 132
        rr(d, [x0, top + 24, x0 + 120, top + 88], 32,
           GREEN_STRONG if active else chip, outline=None if active else stroke, width=2)
        text(d, (x0 + 60, top + 56), label, 24,
             (255, 255, 255) if active else tx, bold=active, anchor="mm")
    for i, ln in enumerate(wrap(d, "Viewfinder stays dark over the live preview.", 23, W - 152)):
        text(d, (76, top + 108 + i * 30), ln, 23, tx2)

    section("HELP")
    top = cardbox(150)
    text(d, (76, top + 24), "Tips: Got it / Show next time", 25, tx2)
    rr(d, [76, top + 66, W - 76, top + 130], 16, chip, outline=stroke, width=2)
    text(d, (W // 2, top + 98), "Show tips again", 26, tx, bold=True, anchor="mm")

    section("UPDATES")
    text(d, (48, y), "Lens GX6 1.5 — you're up to date", 24, tx, bold=True)
    y += 44
    rr(d, [48, y, W - 48, y + 64], 16, RED_STRONG)
    text(d, (W // 2, y + 32), "Check for updates", 27, (255, 255, 255), bold=True, anchor="mm")
    return img


def error_state():
    img = Image.new("RGB", (W, H), GX_BLACK)
    d = ImageDraw.Draw(img)
    scene(d)
    top_bar(d)
    bottom_bar(d)
    # loading pill
    rr(d, [118, 300, 422, 364], 32, (10, 14, 20))
    d.arc([142, 314, 178, 350], 40, 320, fill=GREEN, width=5)
    text(d, (194, 332), "Opening camera…", 24, TEXT, bold=True, anchor="lm")
    # error card
    rr(d, [24, H - 660, W - 24, H - 356], 24, SURFACE2, outline=STROKE, width=2)
    text(d, (W // 2, H - 612), "▲", 44, (255, 59, 48), bold=True, anchor="mm")
    text(d, (W // 2, H - 552), "Camera is busy", 34, TEXT, bold=True, anchor="mm")
    lines = wrap(d, "Another app may be holding the camera. "
                    "Close it, then tap Retry.", 24, W - 140)
    y = H - 500
    for ln in lines:
        text(d, (W // 2, y), ln, 24, TEXT2, anchor="ma")
        y += 32
    rr(d, [56, H - 436, W - 56, H - 378], 16, RED_STRONG)
    text(d, (W // 2, H - 407), "Retry", 27, (255, 255, 255), bold=True, anchor="mm")
    return img


def main():
    os.makedirs(OUT, exist_ok=True)
    shots = {
        "01-viewfinder-tip-dark.png": viewfinder(),
        "02-settings-dark.png": settings(light=False),
        "03-settings-light.png": settings(light=True),
        "04-loading-error-dark.png": error_state(),
    }
    for name, img in shots.items():
        path = os.path.join(OUT, name)
        img.save(path)
        print(path, img.size)
    with open(os.path.join(OUT, "README.md"), "w") as f:
        f.write(
            "# Lens GX6 v1.5 — mock renders\n\n"
            "Created by GeniusX6 (Adhip Pandey). These are **mock renders** "
            "drawn from the v1.5 GX design-system tokens "
            "(`tools/render_mockups_v15.py`), not device screenshots — "
            "no phone was available in the build environment. They show "
            "the intended surfaces: viewfinder with one-time tip card, "
            "Settings in dark and light appearance, and the loading + "
            "error states. Verify on a real device before publishing "
            "as store screenshots.\n")


if __name__ == "__main__":
    main()
