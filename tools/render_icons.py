#!/usr/bin/env python3
"""Render the four launcher icons: app/src/main/res/drawable-nodpi/ic_launcher_*foreground.webp and graphics/icon-1024.png.

Soft 3D bubbles under studio light, seen straight on, on Android's 108 dp icon canvas. A launcher shows
the middle 72 dp and may move the bubbles over the plate, so only the bubbles and their shadow are saved,
with alpha; the plate behind them is a gradient of launcher_* color tokens. Each icon is rendered with
its plate and without its bubbles, and whatever the bubbles changed is what gets saved.

Needs Blender as a Python module, and takes a few minutes on a CPU:
  uv run --python 3.13 --with bpy --with pillow --with scikit-image --with scipy tools/render_icons.py [icon…]
Then run tools/export_icon.py. The flat silhouettes in ic_launcher_mark*.xml use the numbers in ICONS.
"""
from __future__ import annotations

import sys
import tempfile
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'app/src/main/res/drawable-nodpi'
STORE = ROOT / 'graphics/icon-1024.png'

SIZE = 648  # Six pixels per dp: sharp enough for the splash, where the icon is drawn large.
VISIBLE = 3.32  # Scene units across the visible 72 dp.
WHITE = '#F1F2F6'
BACK, FRONT, ALONE = (.37, .34, .16), (-.23, -.20, .46), (0, .02, .24)

# Paint of each plate, bottom and top. The studio light changes them; launcher_* in colors.xml are the lit result,
# which `tools/render_icons.py plates` prints.
PLATES = {'blue': ('#1A5CEB', '#4796FF'), 'red': ('#EA3521', '#FF7059'), 'white': ('#F4F5F9', '#FFFFFF')}

# name: (plate, [(bubble color, place, scale, mirrored)])
ICONS = {
    '': ('blue', [('#A9CCFF', BACK, .80, True), (WHITE, FRONT, .90, False)]),
    'red_': ('red', [('#FFB9AB', BACK, .80, True), (WHITE, FRONT, .90, False)]),
    'single_': ('red', [(WHITE, ALONE, 1.0, False)]),
    'white_': ('white', [('#FFB5A4', BACK, .82, True), ('#F23F2B', FRONT, .92, False)]),
}


def linear(color: str) -> list[float]:
    channels = [int(color[i:i + 2], 16) / 255 for i in (1, 3, 5)]
    return [((c + .055) / 1.055) ** 2.4 if c > .04045 else c / 12.92 for c in channels]


def bubble_mesh(step=.0125, depth=.30, edge=.285):
    """A pillow with three round corners and one small one, lower left."""
    from scipy.ndimage import gaussian_filter
    from skimage import measure
    xs, ys, zs = np.arange(-1.15, 1.15, step), np.arange(-.97, .97, step), np.arange(-.45, .66, step)
    x, y = np.meshgrid(xs, ys, indexing='ij')
    corner = np.where((x < 0) & (y < 0), .17, .64)
    qx, qy = np.abs(x) - 1 + corner, np.abs(y) - .82 + corner
    flat = np.minimum(np.maximum(qx, qy), 0) + np.hypot(np.maximum(qx, 0), np.maximum(qy, 0)) - corner
    inside = np.clip((-flat - .02) / .16, 0, 1)
    flat = flat * (1 - inside) + gaussian_filter(flat, .075 / step) * inside
    front = depth + .20 * np.clip(1 - (x / 1.08) ** 2, 0, 1) * np.clip(1 - (y / .92) ** 2, 0, 1)
    volume = np.empty((len(xs), len(ys), len(zs)), np.float32)
    for i, z in enumerate(zs):
        a, b = flat + edge, np.abs(z * depth / front if z > 0 else z) - depth + edge
        volume[:, :, i] = np.minimum(np.maximum(a, b), 0) + np.hypot(np.maximum(a, 0), np.maximum(b, 0)) - edge
    points, faces, *_ = measure.marching_cubes(volume, 0, spacing=(step,) * 3)
    return points + np.array([xs[0], ys[0], zs[0]]), faces[:, ::-1]


def render(plate: str, bubbles, path: Path, part: str, size: int, samples: int, canvas: int = 108):
    """[part] is `full`, `plate` (no bubbles) or `mask` (bubbles alone, for their exact edge); [canvas] is the width shown, in dp."""
    import bpy
    from mathutils import Vector
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    link = bpy.context.collection.objects.link
    scene.render.engine = 'CYCLES'
    cycles = scene.cycles
    cycles.device, cycles.samples, cycles.use_denoising = 'CPU', samples, part != 'mask'
    cycles.max_bounces = 0 if part == 'mask' else 6
    cycles.caustics_reflective = cycles.caustics_refractive = False
    scene.render.resolution_x = scene.render.resolution_y = size
    scene.render.film_transparent = part == 'mask'
    scene.view_settings.view_transform = 'Standard'
    scene.world = bpy.data.worlds.new('studio')
    scene.world.use_nodes = True
    sky = scene.world.node_tree.nodes['Background']
    sky.inputs[0].default_value, sky.inputs[1].default_value = (1, 1, 1, 1), .55

    def material(name, color=None, **inputs):
        made = bpy.data.materials.new(name)
        made.use_nodes = True
        shader = made.node_tree.nodes['Principled BSDF']
        if color:
            shader.inputs['Base Color'].default_value = (*linear(color), 1)
        else:
            painted = made.node_tree.nodes.new('ShaderNodeVertexColor')
            painted.layer_name = 'Col'
            made.node_tree.links.new(painted.outputs[0], shader.inputs['Base Color'])
        for key, value in inputs.items():
            shader.inputs[key.replace('_', ' ')].default_value = value
        return made

    def solid(name, points, faces, look, colors=None):
        mesh = bpy.data.meshes.new(name)
        mesh.from_pydata(np.asarray(points).tolist(), [], [tuple(map(int, face)) for face in faces])
        mesh.update()
        if colors is not None:
            layer = mesh.color_attributes.new('Col', 'FLOAT_COLOR', 'POINT')
            layer.data.foreach_set('color', np.c_[colors, np.ones(len(colors))].astype(np.float32).ravel())
        mesh.shade_smooth()
        mesh.materials.append(look)
        made = bpy.data.objects.new(name, mesh)
        link(made)
        return made

    def light(place, width, power):
        lamp = bpy.data.lights.new('light', 'AREA')
        lamp.shape, lamp.size, lamp.energy = 'DISK', width, power
        made = bpy.data.objects.new('light', lamp)
        made.location = place
        made.rotation_euler = (-Vector(place)).to_track_quat('-Z', 'Y').to_euler()
        link(made)
        return made

    if part != 'mask':
        n = 60
        side = np.linspace(-3, 3, n)
        x, y = np.meshgrid(side, side, indexing='ij')
        index = np.arange(n * n).reshape(n, n)
        faces = np.stack([index[:-1, :-1], index[1:, :-1], index[1:, 1:], index[:-1, 1:]], -1).reshape(-1, 4)
        rise = np.clip(.5 + .36 * y, 0, 1)
        low, high = map(linear, PLATES[plate])
        colors = np.stack([a + (b - a) * rise for a, b in zip(low, high)], -1).reshape(-1, 3)
        solid('plate', np.stack([x, y, 0 * x], -1).reshape(-1, 3), faces, material('plate', Roughness=.62), colors)
    if part != 'plate':
        points, faces = bubble_mesh()
        for color, place, scale, mirrored in bubbles:
            glow = {'Subsurface_Weight': .15} if color == WHITE else {}
            made = solid(
                'bubble',
                points * np.array([-1 if mirrored else 1, 1, .42]),
                faces[:, ::-1] if mirrored else faces,
                material('bubble', color, Roughness=.34, Coat_Weight=.35, Coat_Roughness=.18, **glow),
            )
            made.location, made.scale = place, (scale,) * 3
    light((-2.2, 4.6, 5.6), 4.6, 300)
    light((3.6, -2.6, 5.5), 5, 75)
    light((0, 0, 9), 3.5, 60).visible_glossy = False
    camera = bpy.data.cameras.new('camera')
    camera.type, camera.ortho_scale = 'ORTHO', VISIBLE * canvas / 72
    scene.camera = bpy.data.objects.new('camera', camera)
    scene.camera.location = (0, 0, 9)
    link(scene.camera)
    scene.render.filepath = str(path)
    bpy.ops.render.render(write_still=True)


def cut(full: np.ndarray, plate: np.ndarray, mask: np.ndarray) -> np.ndarray:
    """What the bubbles add to [plate] to make [full]: themselves, opaque, and the thinnest shadow that explains the rest."""
    from scipy.ndimage import binary_dilation, distance_transform_edt, gaussian_filter
    # Floors keep render noise on a channel already at full brightness from counting as light.
    change = np.where(full < plate, (plate - full) / np.maximum(plate, .1), (full - plate) / np.maximum(1 - plate, .25))
    shadow = change.max(-1)
    # Under the bubble's edge the shadow is unknown: carry on the value just outside it.
    near = binary_dilation(mask > 0, iterations=2)
    nearest = distance_transform_edt(near, return_distances=False, return_indices=True)
    shadow = np.where(near, shadow[tuple(nearest)], shadow)
    # Render noise is not a shadow: drop the faintest values, and everything 22 dp away from the bubbles.
    away = distance_transform_edt(mask <= 0) / (SIZE / 108)
    shadow = gaussian_filter(np.clip((shadow - .015) / (1 - .015), 0, 1), 1.2) * np.clip((22 - away) / 8, 0, 1)
    alpha = mask + (1 - mask) * shadow
    color = (full - (1 - alpha[..., None]) * plate) / np.maximum(alpha[..., None], 1e-3)
    return np.dstack([np.clip(color, 0, 1), alpha])


def pixels(path: Path) -> np.ndarray:
    from PIL import Image
    return np.asarray(Image.open(path).convert('RGBA')).astype(float) / 255


def print_plates() -> None:
    """The lit plate at the top, middle and bottom of the canvas: the gradient stops for colors.xml."""
    for plate in PLATES:
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / 'plate.png'
            render(plate, [], path, 'plate', SIZE // 4, 32)
            lit = pixels(path)[..., :3]
        rows = lit[:, SIZE // 24:-SIZE // 24].mean(1)
        # Least squares over the whole height, so the lines between the stops fit too.
        at = np.linspace(0, 2, len(rows))
        weights = np.clip(1 - np.abs(at[:, None] - np.arange(3)), 0, 1)
        stops, *_ = np.linalg.lstsq(weights, rows, rcond=None)
        hexes = ['#%02X%02X%02X' % tuple(np.clip(stop * 255, 0, 255).round().astype(int)) for stop in stops]
        print(plate, dict(zip(('top', 'middle', 'bottom'), hexes)))


def main(names: list[str]) -> None:
    from PIL import Image
    if names == ['plates']:
        return print_plates()
    OUT.mkdir(exist_ok=True)
    for key, (plate, bubbles) in ICONS.items():
        if names and (key.strip('_') or 'blue') not in names:
            continue
        with tempfile.TemporaryDirectory() as folder:
            parts = {part: Path(folder) / f'{part}.png' for part in ('full', 'plate', 'mask')}
            for part, path in parts.items():
                render(plate, bubbles, path, part, SIZE, 64 if part == 'full' else 32)
            layer = cut(pixels(parts['full'])[..., :3], pixels(parts['plate'])[..., :3], pixels(parts['mask'])[..., 3])
        path = OUT / f'ic_launcher_{key}foreground.webp'
        Image.fromarray((layer * 255).round().astype('uint8'), 'RGBA').save(path, quality=90, alpha_quality=90, method=6)
        print(path.relative_to(ROOT))
        if not key:
            # The store and README show the default icon as a full square, without a launcher's mask.
            render(plate, bubbles, STORE, 'full', 1024, 64, canvas=72)
            print(STORE.relative_to(ROOT))


if __name__ == '__main__':
    main(sys.argv[1:])
