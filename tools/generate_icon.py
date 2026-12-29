#!/usr/bin/env python3
"""Generate the PREVIOUS GX6 Cam launcher icon set (pre-v1.4).

NOTE (v1.4): the shipped launcher icon is the GX6 family icon —
white aperture ring, violet blades, red "6" chip on gx-black —
drawn with code as original GX6 artwork in the GX design system
(brand-2026-12-29) and exported to app/src/main/res/mipmap-*/ plus
demo/icon-512.png. This script is kept as provenance for the old
red/green aperture icon; running it would overwrite the new icon
with the old one, so do not run it for releases.

Copyright (c) 2026 GeniusX6 (Adhip Pandey) — MIT licence.

GX family colours (see gx-design-system): gx-black #070A12,
gx-red #E8262D, gx-green #22C55E. The mark is a camera lens with a
six-blade aperture in red/green/slate — deliberately distinct from
GX6 Remote's monitor-and-cursor icon. No text in the icon itself, so
it stays readable at 48 px.

Outputs (run from anywhere; paths are relative to this repo):
  app/src/main/res/mipmap-*/ic_launcher{,_round,_foreground,_background}.png
  app/src/main/res/mipmap-anydpi-v26/ic_launcher{,_round}.xml
  demo/icon-sheet.png
Requires Pillow (PIL).
"""
import math
import os

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

GX_BLACK = (7, 10, 18)
SURFACE_1 = (13, 18, 25)
SURFACE_2 = (17, 22, 31)
STROKE = (35, 45, 61)
TEXT = (242, 245, 249)
GX_RED = (232, 38, 45)
GX_RED_BRIGHT = (255, 59, 48)
GX_GREEN = (34, 197, 94)
SLATE = (51, 65, 85)

SS = 4  # supersampling factor for antialiasing


def lerp(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def background(size):
    """Full-bleed adaptive-icon background: gx-black gradient + glows."""
    s = size * SS
    # Diagonal gradient built small and upscaled (smooth by nature);
    # a per-pixel loop at supersampled size is needlessly slow.
    small = 128
    grad = Image.new("RGB", (small, small), GX_BLACK)
    px = grad.load()
    for y in range(small):
        for x in range(small):
            px[x, y] = lerp(GX_BLACK, SURFACE_2, (x + y) / (2 * small))
    img = grad.resize((s, s), Image.BILINEAR)
    glow = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(glow)
    d.ellipse([-s * 0.45, -s * 0.55, s * 0.55, s * 0.45],
              fill=GX_GREEN + (46,))
    d.ellipse([s * 0.55, s * 0.60, s * 1.5, s * 1.55],
              fill=GX_RED + (40,))
    glow = glow.filter(ImageFilter.GaussianBlur(s * 0.09))
    img = Image.alpha_composite(img.convert("RGBA"), glow)
    return img.resize((size, size), Image.LANCZOS)


def draw_lens(draw, cx, cy, r):
    """Draw the lens/aperture mark centred at (cx, cy), outer radius r."""
    # Barrel
    draw.ellipse([cx - r, cy - r, cx + r, cy + r],
                 fill=SURFACE_1 + (255,), outline=TEXT + (255,),
                 width=max(2, round(r * 0.085)))
    # Red / green accent arcs on the barrel (GX identity, top-left and
    # bottom-right, echoing the family slash without copying Remote).
    arc_box = [cx - r * 0.93, cy - r * 0.93, cx + r * 0.93, cy + r * 0.93]
    arc_w = max(2, round(r * 0.055))
    draw.arc(arc_box, start=150, end=235, fill=GX_RED_BRIGHT + (255,), width=arc_w)
    draw.arc(arc_box, start=-30, end=55, fill=GX_GREEN + (255,), width=arc_w)
    # Inner barrel
    ri = r * 0.80
    draw.ellipse([cx - ri, cy - ri, cx + ri, cy + ri],
                 fill=GX_BLACK + (255,), outline=STROKE + (255,),
                 width=max(2, round(r * 0.03)))
    # Six aperture blades around a hexagonal opening. Each blade is a
    # quad from one hexagon edge out to the inner barrel, rotated so
    # the blades overlap like a real iris.
    hex_r = r * 0.34
    blade_colours = [GX_RED, SLATE, GX_GREEN, GX_RED, SLATE, GX_GREEN]
    for i in range(6):
        a0 = math.radians(60 * i - 90)
        a1 = math.radians(60 * (i + 1) - 90)
        v0 = (cx + hex_r * math.cos(a0), cy + hex_r * math.sin(a0))
        v1 = (cx + hex_r * math.cos(a1), cy + hex_r * math.sin(a1))
        # Outer points swept forward by 38 degrees for the iris twist.
        sweep = math.radians(38)
        o0 = (cx + ri * 0.98 * math.cos(a0 + sweep),
              cy + ri * 0.98 * math.sin(a0 + sweep))
        o1 = (cx + ri * 0.98 * math.cos(a1 + sweep),
              cy + ri * 0.98 * math.sin(a1 + sweep))
        draw.polygon([v0, v1, o1, o0], fill=blade_colours[i] + (255,),
                     outline=GX_BLACK + (255,))
    # Glass centre
    draw.ellipse([cx - hex_r, cy - hex_r, cx + hex_r, cy + hex_r],
                 fill=(10, 16, 28, 255), outline=TEXT + (255,),
                 width=max(2, round(r * 0.028)))
    # Glass highlight + small green catch-light
    hr = hex_r * 0.30
    hx, hy = cx - hex_r * 0.38, cy - hex_r * 0.42
    draw.ellipse([hx - hr, hy - hr, hx + hr, hy + hr],
                 fill=(255, 255, 255, 235))
    gr = hex_r * 0.16
    gx, gy = cx + hex_r * 0.45, cy + hex_r * 0.48
    draw.ellipse([gx - gr, gy - gr, gx + gr, gy + gr],
                 fill=GX_GREEN + (255,))
    # Recording dot on the barrel, top-right
    dr = r * 0.075
    dx = cx + r * 0.66
    dy = cy - r * 0.66
    draw.ellipse([dx - dr, dy - dr, dx + dr, dy + dr],
                 fill=GX_RED_BRIGHT + (255,), outline=GX_BLACK + (255,),
                 width=max(1, round(r * 0.02)))


def foreground(size):
    """Transparent adaptive foreground; lens inside the 66dp safe zone."""
    s = size * SS
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    draw_lens(ImageDraw.Draw(img), s / 2, s / 2, s * 0.315)
    return img.resize((size, size), Image.LANCZOS)


def composite(size, round_icon=False):
    """Legacy launcher icon: background + larger lens, rounded/circular."""
    s = size * SS
    img = background(s)
    draw_lens(ImageDraw.Draw(img), s / 2, s / 2, s * 0.385)
    mask = Image.new("L", (s, s), 0)
    md = ImageDraw.Draw(mask)
    if round_icon:
        md.ellipse([0, 0, s - 1, s - 1], fill=255)
    else:
        md.rounded_rectangle([0, 0, s - 1, s - 1], radius=s * 0.22, fill=255)
    out = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out.resize((size, size), Image.LANCZOS)


ADAPTIVE_XML = """<?xml version="1.0" encoding="utf-8"?>
<!-- GX6 Cam lens icon. Copyright (c) 2026 GeniusX6 (Adhip Pandey). -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@mipmap/ic_launcher_background"/>
    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>
</adaptive-icon>
"""

DENSITIES = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}


def font(size, bold=False):
    name = "DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf"
    for base in ("/usr/share/fonts/truetype/dejavu/", ""):
        try:
            return ImageFont.truetype(base + name, size)
        except OSError:
            continue
    return ImageFont.load_default()


def icon_sheet(path):
    W, H = 1680, 1130
    sheet = Image.new("RGB", (W, H), GX_BLACK)
    d = ImageDraw.Draw(sheet)
    d.text((64, 48), "GX6 Cam — launcher icon", font=font(52, bold=True), fill=TEXT)
    d.text((64, 118), "GX lens / aperture  ·  gx-red #E8262D  ·  gx-green #22C55E  ·  gx-black #070A12",
           font=font(27), fill=(168, 179, 194))
    d.text((64, 158), "Created by GeniusX6 (Adhip Pandey)",
           font=font(27), fill=(168, 179, 194))

    big = composite(512)
    sheet.paste(big, (64, 230), big)
    d.text((64, 762), "ic_launcher 512", font=font(26), fill=TEXT)

    rnd = composite(384, round_icon=True)
    sheet.paste(rnd, (660, 230), rnd)
    d.text((660, 634), "ic_launcher_round", font=font(26), fill=TEXT)

    fg = foreground(384)
    # Show the transparent foreground over a checker so its alpha reads.
    checker = Image.new("RGB", (384, 384), (40, 46, 58))
    cd = ImageDraw.Draw(checker)
    for yy in range(0, 384, 32):
        for xx in range(0, 384, 32):
            if (xx // 32 + yy // 32) % 2:
                cd.rectangle([xx, yy, xx + 31, yy + 31], fill=(24, 29, 39))
    checker.paste(fg, (0, 0), fg)
    sheet.paste(checker, (1140, 230))
    d.text((1140, 634), "foreground (alpha)", font=font(26), fill=TEXT)

    x = 660
    for name, size in sorted(DENSITIES.items(), key=lambda kv: -kv[1]):
        icon = composite(size)
        sheet.paste(icon, (x, 810), icon)
        d.text((x, 810 + size + 10), f"{name}\n{size}px", font=font(22), fill=TEXT)
        x += size + 56
    sheet.save(path)


def main():
    res = os.path.join(ROOT, "app/src/main/res")
    for density, size in DENSITIES.items():
        folder = os.path.join(res, f"mipmap-{density}")
        os.makedirs(folder, exist_ok=True)
        composite(size).save(os.path.join(folder, "ic_launcher.png"))
        composite(size, round_icon=True).save(
            os.path.join(folder, "ic_launcher_round.png"))
        foreground(size).save(os.path.join(folder, "ic_launcher_foreground.png"))
        background(size).save(os.path.join(folder, "ic_launcher_background.png"))
        print(f"mipmap-{density}: {size}px x4")
    anydpi = os.path.join(res, "mipmap-anydpi-v26")
    os.makedirs(anydpi, exist_ok=True)
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        with open(os.path.join(anydpi, name), "w") as fh:
            fh.write(ADAPTIVE_XML)
    demo = os.path.join(ROOT, "demo")
    os.makedirs(demo, exist_ok=True)
    icon_sheet(os.path.join(demo, "icon-sheet.png"))
    print("demo/icon-sheet.png")


if __name__ == "__main__":
    main()
