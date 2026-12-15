#!/usr/bin/env python3
"""
Puts raw phone captures into the plain phone frame the README uses: a dark rounded bezel with a
one-pixel highlight and a soft drop shadow, on a transparent background, 482 x 995. A landscape
capture gets a tablet's frame instead, 1030 x 686: take it on the phone with
`adb shell wm size 2560x1600; wm density 360`, and `wm size reset; wm density reset` after.

    uv run --with pillow scripts/screenshots/frame_screenshots.py RAW_DIR

RAW_DIR holds full-resolution `adb exec-out screencap -p` PNGs named after the README's shots
(home.png, places.png, tablet-trip.png, ...); each one is written to docs/screenshots/ under the same name.
No colour quantisation: it flattened the hero's gradient once.
"""
import os
import sys
from typing import NamedTuple

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "docs", "screenshots")

SS = 4                                  # supersampling, for smooth corners
HIGHLIGHT, BEZEL = (72, 76, 80, 255), (24, 26, 28, 255)
SHADOW_ALPHA, SHADOW_BLUR, SHADOW_DY = 90, 10, 4


class Frame(NamedTuple):
    size: tuple                         # final canvas
    outer: tuple                        # bezel, including its highlight
    screen: tuple
    outer_r: int
    screen_r: int


# The screen is 420 x 932: a 1080 x 2400 capture scaled down.
PHONE = Frame((482, 995), (21, 21, 461, 973), (31, 31, 451, 963), 54, 46)
# The screen is 960 x 600: a 2560 x 1600 capture scaled down.
TABLET = Frame((1030, 686), (21, 21, 1009, 649), (35, 35, 995, 635), 32, 20)


def box(b, inset=0):
    return tuple(v * SS + (inset if i < 2 else -inset) for i, v in enumerate(b))


def frame(raw):
    shot = Image.open(raw).convert("RGB")
    f = TABLET if shot.width > shot.height else PHONE
    sw, sh = (f.screen[2] - f.screen[0]) * SS, (f.screen[3] - f.screen[1]) * SS

    canvas = Image.new("RGBA", (f.size[0] * SS, f.size[1] * SS), (0, 0, 0, 0))

    shadow = Image.new("L", canvas.size, 0)
    ImageDraw.Draw(shadow).rounded_rectangle(box(f.outer), f.outer_r * SS, fill=SHADOW_ALPHA)
    shadow = shadow.filter(ImageFilter.GaussianBlur(SHADOW_BLUR * SS))
    black = Image.new("RGBA", canvas.size, (0, 0, 0, 255))
    canvas.paste(black, (0, SHADOW_DY * SS), shadow)

    d = ImageDraw.Draw(canvas)
    d.rounded_rectangle(box(f.outer), f.outer_r * SS, fill=HIGHLIGHT)
    d.rounded_rectangle(box(f.outer, SS), f.outer_r * SS - SS, fill=BEZEL)

    mask = Image.new("L", (sw, sh), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, sw - 1, sh - 1), f.screen_r * SS, fill=255)
    canvas.paste(shot.resize((sw, sh), Image.LANCZOS), (f.screen[0] * SS, f.screen[1] * SS), mask)

    return canvas.resize(f.size, Image.LANCZOS)


def main(raw_dir):
    for name in sorted(os.listdir(raw_dir)):
        if name.endswith(".png"):
            frame(os.path.join(raw_dir, name)).save(os.path.join(OUT, name), optimize=True)
            print(name)


if __name__ == "__main__":
    main(sys.argv[1])
