#!/usr/bin/env python3
"""Recolor blue/mint props of source drawings to coral palette tokens (crimson, blush, amber).

Blue (`app/src/main/assets/illustrations/`) and coral (`.../coral/`) now ship independent character
sets, so this helper is only for recoloring a source file that already belongs to the coral cast
(pass `--source-dir <dir>` and explicit file stems). Lightness and alpha are preserved.

  uv run --with pillow --with numpy --with scikit-image \\
      tools/export_coral_illustrations.py --source-dir <dir> <name…>
"""
from __future__ import annotations

import argparse
from pathlib import Path

import numpy as np
from PIL import Image
from skimage import color

ASSETS = Path(__file__).resolve().parents[1] / 'app/src/main/assets/illustrations'
CORAL = ASSETS / 'coral'

# Lab hue angles, in degrees.
BLUE_BAND = (215, 315)
MINT_BAND = (118, 227)
BLUSH, CRIMSON, AMBER = 38, 24, 76
# In this scene spam is already red, so the shield around her turns gold and stays apart from it.
GOLD_SHIELD = {'onboarding_spam'}


def ramp(value, start, width):
    return np.clip((value - start) / width, 0, 1)


def band(hue, limits, softness=12):
    low, high = limits
    return ramp(hue, low, softness) * np.clip((high - hue) / softness, 0, 1)


def turned(lab, weight, angle, chroma):
    """[lab] with its color moved to [angle] and [chroma], as far as [weight] says."""
    radians = np.radians(angle)
    lab[..., 1] = lab[..., 1] * (1 - weight) + weight * chroma * np.cos(radians)
    lab[..., 2] = lab[..., 2] * (1 - weight) + weight * chroma * np.sin(radians)


def coral(image: Image.Image, gold_shield: bool) -> Image.Image:
    rgba = np.asarray(image.convert('RGBA')).astype(float) / 255
    lab = color.rgb2lab(rgba[..., :3])
    lightness, a, b = lab[..., 0], lab[..., 1], lab[..., 2]
    chroma = np.hypot(a, b)
    hue = np.degrees(np.arctan2(b, a)) % 360
    colored = ramp(chroma, 3.5, 5)
    blue, mint = band(hue, BLUE_BAND) * colored, band(hue, MINT_BAND) * colored

    # Pale sky becomes blush and strong cobalt becomes crimson; dark navy needs crimson too, or it reads as brown.
    dark = ramp(-lightness, -48, 18)
    strong = np.maximum(ramp(chroma, 28, 22), .75 * dark)
    out = lab.copy()
    if gold_shield:
        turned(out, blue, AMBER, chroma * 1.25)
    else:
        turned(out, blue, BLUSH + (CRIMSON - BLUSH) * strong, chroma * (1.05 + .25 * dark))
    # Amber needs about twice mint's chroma to look as saturated.
    turned(out, mint, AMBER, chroma * 2.1)
    rgb = np.clip(color.lab2rgb(out), 0, 1)
    return Image.fromarray((np.dstack([rgb, rgba[..., 3]]) * 255).round().astype('uint8'), 'RGBA')


def main(argv: list[str]) -> None:
    parser = argparse.ArgumentParser(description='Recolor blue/mint props of coral-cast drawings.')
    parser.add_argument('--source-dir', type=Path, required=True, help='Folder holding blue-propped coral-cast WebPs')
    parser.add_argument('names', nargs='+', help='File stems (without .webp) to recolor into illustrations/coral/')
    args = parser.parse_args(argv)
    CORAL.mkdir(exist_ok=True)
    for name in args.names:
        drawing = coral(Image.open(args.source_dir / f'{name}.webp'), name.removesuffix('_dark') in GOLD_SHIELD)
        drawing.save(CORAL / f'{name}.webp', quality=86, method=6)
        print(f'coral/{name}.webp')


if __name__ == '__main__':
    import sys

    main(sys.argv[1:])
