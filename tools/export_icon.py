#!/usr/bin/env python3
"""Generate store/README rasters and the notification bubble from the launcher mark.

Source of truth:
  app/src/main/res/drawable/ic_launcher_background.xml
  app/src/main/res/drawable/ic_launcher_foreground.xml
Colors: commons/src/main/res/values/colors.xml

Writes:
  graphics/icon.svg
  graphics/icon-512.png
  graphics/icon-1024.png
  graphics/icon.webp
  graphics/icon.stamp
  app/src/main/ic_launcher-playstore.png
  app/src/main/res/drawable/ic_message_bubble.xml

Pass --check to verify committed text outputs and the input stamp (stdlib only;
no Rsvg/Pillow). Rasterizer imports run only on the export write path.
"""
from __future__ import annotations

import argparse
import hashlib
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BACKGROUND = ROOT / 'app/src/main/res/drawable/ic_launcher_background.xml'
FOREGROUND = ROOT / 'app/src/main/res/drawable/ic_launcher_foreground.xml'
COLORS = ROOT / 'commons/src/main/res/values/colors.xml'
GRAPHICS = ROOT / 'graphics'
ICON_SVG = GRAPHICS / 'icon.svg'
ICON_STAMP = GRAPHICS / 'icon.stamp'
ICON_1024 = GRAPHICS / 'icon-1024.png'
ICON_512 = GRAPHICS / 'icon-512.png'
ICON_WEBP = GRAPHICS / 'icon.webp'
BUBBLE = ROOT / 'app/src/main/res/drawable/ic_message_bubble.xml'
PLAYSTORE = ROOT / 'app/src/main/ic_launcher-playstore.png'

RASTERS = (ICON_1024, ICON_512, ICON_WEBP, PLAYSTORE)

# Notification viewport crops the adaptive-icon padding around the mark path.
BUBBLE_VIEW = 76
BUBBLE_TRANSLATE = (-12, -7)

ANDROID_NS = '{http://schemas.android.com/apk/res/android}'
AAPT_NS = '{http://schemas.android.com/aapt}'


def _attr(tag: str, name: str) -> str:
    match = re.search(rf'\bandroid:{name}="([^"]+)"', tag)
    if not match:
        raise ValueError(f'missing android:{name} in {tag[:80]}…')
    return match.group(1)


def parse_foreground(text: str) -> tuple[float, float, float, float, str]:
    """Return translateX, translateY, scaleX, scaleY, pathData from the brand vector."""
    group = re.search(r'<group\b[^>]*>', text)
    path = re.search(r'<path\b[^>]*>', text)
    if not group or not path:
        raise ValueError(f'{FOREGROUND.relative_to(ROOT)}: expected one <group> and one <path>')
    if len(re.findall(r'<path\b', text)) != 1:
        raise ValueError(f'{FOREGROUND.relative_to(ROOT)}: brand mark must be a single path')
    g, p = group.group(0), path.group(0)
    return (
        float(_attr(g, 'translateX')),
        float(_attr(g, 'translateY')),
        float(_attr(g, 'scaleX')),
        float(_attr(g, 'scaleY')),
        _attr(p, 'pathData'),
    )


def parse_colors(text: str) -> dict[str, str]:
    found = dict(
        re.findall(
            r'<color\s+name="(\w+)">(#[0-9A-Fa-f]{6,8})</color>',
            text,
        )
    )
    for required in ('m3_primary', 'm3_surface', 'm3_on_primary'):
        if required not in found:
            raise ValueError(f'{COLORS.relative_to(ROOT)}: missing {required}')
    return found


def _resolve_color(value: str, colors: dict[str, str], used_colors: set[str]) -> tuple[str, float]:
    """Resolve @color/... or #hex into (#RRGGBB, alpha 0..1)."""
    if value.startswith('@color/'):
        name = value[len('@color/'):]
        if name not in colors:
            raise ValueError(f'{COLORS.relative_to(ROOT)}: missing {name}')
        used_colors.add(name)
        hex_val = colors[name]
    elif value.startswith('#'):
        hex_val = value
    else:
        raise ValueError(f'unsupported color value: {value}')

    raw = hex_val.lstrip('#')
    if len(raw) == 6:
        return f'#{raw.upper()}', 1.0
    if len(raw) == 8:
        alpha = int(raw[:2], 16) / 255.0
        return f'#{raw[2:].upper()}', alpha
    raise ValueError(f'invalid hex color: {hex_val}')


def _fmt_opacity(alpha: float) -> str:
    return f'{alpha:.3f}'.rstrip('0').rstrip('.') if alpha < 1.0 else '1'


def _vector_to_svg_parts(
    xml_text: str,
    colors: dict[str, str],
    id_prefix: str,
    used_colors: set[str],
) -> tuple[list[str], list[str]]:
    """Convert an Android <vector> drawable into SVG <defs> lines and body lines."""
    root = ET.fromstring(xml_text)
    defs: list[str] = []
    body: list[str] = []
    grad_counter = 0

    def emit_gradient(grad_el: ET.Element) -> str:
        nonlocal grad_counter
        grad_counter += 1
        gid = f'{id_prefix}_g{grad_counter}'
        gtype = grad_el.get(f'{ANDROID_NS}type', 'linear')
        stops: list[str] = []
        for item in grad_el.findall('item'):
            offset = item.get(f'{ANDROID_NS}offset', '0')
            c_ref = item.get(f'{ANDROID_NS}color')
            if not c_ref:
                raise ValueError(f'gradient item missing android:color in {gid}')
            rgb, alpha = _resolve_color(c_ref, colors, used_colors)
            op_attr = '' if alpha == 1.0 else f' stop-opacity="{_fmt_opacity(alpha)}"'
            stops.append(f'      <stop offset="{offset}" stop-color="{rgb}"{op_attr}/>')

        if gtype == 'linear':
            x1 = grad_el.get(f'{ANDROID_NS}startX', '0')
            y1 = grad_el.get(f'{ANDROID_NS}startY', '0')
            x2 = grad_el.get(f'{ANDROID_NS}endX', '108')
            y2 = grad_el.get(f'{ANDROID_NS}endY', '108')
            defs.append(
                f'    <linearGradient id="{gid}" gradientUnits="userSpaceOnUse" '
                f'x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}">\n'
                + '\n'.join(stops)
                + '\n    </linearGradient>'
            )
        elif gtype == 'radial':
            cx = grad_el.get(f'{ANDROID_NS}centerX', '54')
            cy = grad_el.get(f'{ANDROID_NS}centerY', '54')
            r = grad_el.get(f'{ANDROID_NS}gradientRadius', '54')
            defs.append(
                f'    <radialGradient id="{gid}" gradientUnits="userSpaceOnUse" '
                f'cx="{cx}" cy="{cy}" r="{r}">\n'
                + '\n'.join(stops)
                + '\n    </radialGradient>'
            )
        else:
            raise ValueError(f'unsupported gradient type: {gtype}')
        return gid

    def walk(parent: ET.Element, indent: str) -> None:
        for child in parent:
            if child.tag == 'group':
                tx = child.get(f'{ANDROID_NS}translateX', '0')
                ty = child.get(f'{ANDROID_NS}translateY', '0')
                sx = child.get(f'{ANDROID_NS}scaleX', '1')
                sy = child.get(f'{ANDROID_NS}scaleY', '1')
                transforms: list[str] = []
                if tx != '0' or ty != '0':
                    transforms.append(f'translate({tx} {ty})')
                if sx != '1' or sy != '1':
                    transforms.append(f'scale({sx} {sy})')
                tf = f' transform="{" ".join(transforms)}"' if transforms else ''
                body.append(f'{indent}<g{tf}>')
                walk(child, indent + '  ')
                body.append(f'{indent}</g>')
            elif child.tag == 'path':
                d = child.get(f'{ANDROID_NS}pathData')
                if not d:
                    raise ValueError('path missing android:pathData')
                attrs: list[str] = []
                fill_attr = child.get(f'{ANDROID_NS}fillColor')
                fill_alpha_attr = child.get(f'{ANDROID_NS}fillAlpha')
                grad_el = child.find(f'{AAPT_NS}attr[@name="android:fillColor"]/gradient')
                if grad_el is not None:
                    gid = emit_gradient(grad_el)
                    attrs.append(f'fill="url(#{gid})"')
                    if fill_alpha_attr is not None:
                        attrs.append(f'fill-opacity="{fill_alpha_attr}"')
                elif fill_attr is not None:
                    rgb, color_alpha = _resolve_color(fill_attr, colors, used_colors)
                    attrs.append(f'fill="{rgb}"')
                    combined_alpha = color_alpha * (float(fill_alpha_attr) if fill_alpha_attr else 1.0)
                    if combined_alpha < 1.0:
                        attrs.append(f'fill-opacity="{_fmt_opacity(combined_alpha)}"')
                fill_type = child.get(f'{ANDROID_NS}fillType')
                if fill_type == 'evenOdd':
                    attrs.append('fill-rule="evenodd"')
                body.append(f'{indent}<path {" ".join(attrs)} d="{d}"/>')

    walk(root, '  ')
    return defs, body


def build_icon_svg(
    background_text: str,
    foreground_text: str,
    colors: dict[str, str],
) -> tuple[str, set[str]]:
    used_colors: set[str] = {'m3_primary', 'm3_surface', 'm3_on_primary'}
    bg_defs, bg_body = _vector_to_svg_parts(background_text, colors, 'bg', used_colors)
    fg_defs, fg_body = _vector_to_svg_parts(foreground_text, colors, 'fg', used_colors)
    all_defs = bg_defs + fg_defs
    defs_block = ''
    if all_defs:
        defs_block = '  <defs>\n' + '\n'.join(all_defs) + '\n  </defs>\n'
    svg = (
        '<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 108 108">\n'
        f'{defs_block}'
        + '\n'.join(bg_body)
        + '\n'
        + '\n'.join(fg_body)
        + '\n</svg>\n'
    )
    return svg, used_colors


def build_bubble_xml(path_data: str) -> str:
    dx, dy = BUBBLE_TRANSLATE
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<!-- Generated by tools/export_icon.py from ic_launcher_foreground.xml. Do not edit. -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="24dp"\n'
        '    android:height="24dp"\n'
        f'    android:viewportWidth="{BUBBLE_VIEW}"\n'
        f'    android:viewportHeight="{BUBBLE_VIEW}">\n'
        f'    <group android:translateX="{dx}" android:translateY="{dy}">\n'
        '        <path\n'
        '            android:fillColor="@color/m3_on_primary"\n'
        '            android:fillType="evenOdd"\n'
        f'            android:pathData="{path_data}" />\n'
        '    </group>\n'
        '</vector>\n'
    )


def input_hash(
    background_text: str,
    foreground_text: str,
    colors: dict[str, str],
    used_colors: set[str],
) -> str:
    """Stable hash of the adaptive icon vectors plus all referenced colors."""
    digest = hashlib.sha256()
    digest.update(background_text.encode())
    digest.update(b'\n')
    digest.update(foreground_text.encode())
    digest.update(b'\n')
    for name in sorted(used_colors):
        digest.update(f'{name}={colors[name]}\n'.encode())
    return digest.hexdigest()


def stamp_contents(digest: str) -> str:
    return (
        '# Generated by tools/export_icon.py. Input hash of ic_launcher_background.xml,\n'
        '# ic_launcher_foreground.xml, and referenced colors from colors.xml.\n'
        f'{digest}\n'
    )


def build_text_outputs(
    background_text: str,
    foreground_text: str,
    colors: dict[str, str],
) -> tuple[str, str, str]:
    _, _, _, _, path_data = parse_foreground(foreground_text)
    svg, used_colors = build_icon_svg(background_text, foreground_text, colors)
    bubble = build_bubble_xml(path_data)
    stamp = stamp_contents(input_hash(background_text, foreground_text, colors, used_colors))
    return svg, bubble, stamp


def check_exports() -> int:
    """Stdlib-only verification: text outputs + input stamp; rasters must exist."""
    background_text = BACKGROUND.read_text()
    foreground_text = FOREGROUND.read_text()
    colors = parse_colors(COLORS.read_text())
    expected_svg, expected_bubble, expected_stamp = build_text_outputs(
        background_text, foreground_text, colors
    )

    failed: list[str] = []
    text_outputs = {
        ICON_SVG: expected_svg,
        BUBBLE: expected_bubble,
        ICON_STAMP: expected_stamp,
    }
    for path, expected in text_outputs.items():
        if not path.exists():
            failed.append(f'missing {path.relative_to(ROOT)}')
            continue
        if path.read_text() != expected:
            failed.append(f'stale {path.relative_to(ROOT)} (run python3 tools/export_icon.py)')

    for path in RASTERS:
        if not path.exists():
            failed.append(f'missing {path.relative_to(ROOT)} (run python3 tools/export_icon.py)')

    if failed:
        print('Icon export check failed:', file=sys.stderr)
        for line in failed:
            print(f'  {line}', file=sys.stderr)
        return 1
    print('Icon export check passed')
    return 0


def write_rasters(svg: str) -> None:
    """Rasterize store/README images using Rsvg/Pillow or rsvg-convert/magick fallback."""
    GRAPHICS.mkdir(parents=True, exist_ok=True)
    try:
        import gi
        gi.require_version('Rsvg', '2.0')
        from gi.repository import Rsvg
        from PIL import Image

        def render(size: int, dest: Path) -> None:
            sized = svg.replace('width="512" height="512"', f'width="{size}" height="{size}"', 1)
            Rsvg.Handle.new_from_data(sized.encode()).get_pixbuf().savev(str(dest), 'png', [], [])

        render(1024, ICON_1024)
        render(512, ICON_512)
        PLAYSTORE.write_bytes(ICON_512.read_bytes())
        with Image.open(ICON_1024) as image:
            image.resize((192, 192), Image.Resampling.LANCZOS).save(ICON_WEBP, lossless=True)
    except ImportError:
        subprocess.run(['rsvg-convert', '-w', '1024', '-h', '1024', str(ICON_SVG), '-o', str(ICON_1024)], check=True)
        subprocess.run(['rsvg-convert', '-w', '512', '-h', '512', str(ICON_SVG), '-o', str(ICON_512)], check=True)
        PLAYSTORE.write_bytes(ICON_512.read_bytes())
        subprocess.run(
            ['magick', str(ICON_1024), '-resize', '192x192', '-define', 'webp:lossless=true', str(ICON_WEBP)],
            check=True,
        )


def write_exports() -> int:
    background_text = BACKGROUND.read_text()
    foreground_text = FOREGROUND.read_text()
    colors = parse_colors(COLORS.read_text())
    svg, bubble, stamp = build_text_outputs(background_text, foreground_text, colors)

    for path, content in (
        (ICON_SVG, svg),
        (BUBBLE, bubble),
        (ICON_STAMP, stamp),
    ):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(content)
        print(f'wrote {path.relative_to(ROOT)}')

    write_rasters(svg)
    for path in RASTERS:
        print(f'wrote {path.relative_to(ROOT)}')
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        '--check',
        action='store_true',
        help='verify text outputs and input stamp with the stdlib only (no Rsvg/Pillow)',
    )
    args = parser.parse_args(argv)
    if args.check:
        return check_exports()
    return write_exports()


if __name__ == '__main__':
    sys.exit(main())
