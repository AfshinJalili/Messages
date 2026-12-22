# هیسمس (Hissmes)

Brand files for the website name. The app on the phone is still called پیام‌ها, and has icons of its own: see Settings → Appearance → App icon, and `tools/render_icons.py`.

The name joins «هیس» (hush) and «اسمس» (SMS). The picture is the app's own bubble shape, asleep, with a loud orange bubble behind it.

## Files

- `logo/icon-1024.png`: the final icon. `icon.webp` is the same render; `icon-moon.webp` and `icon-dawn.webp` are the two alternatives; `bubble.webp` is the pair without a background.
- `logo/wordmark-*.svg`: the name, with a weight that falls from 900 to 100.
- `logo/mark-*.svg`: the one-color mark for small sizes and themed icons.
- `boards/logo`, `boards/phone`: the design boards as plain HTML pages. Open them in a browser. The other app icons on the phone boards are invented.
- `boards/compare`: four app screens with today's character art next to the bubble.
- `illustrations/`: the bubble in four app scenes (empty inbox, search, spam, privacy). A proposal, not used in the app.
- `previews/`: pictures of the boards, and of the website before and after.
- `source/`: the scripts behind the renders.

The website itself is in [`site/`](../../site).

## Colors

| Use | Color |
| --- | --- |
| Lapis ground | `#14207A` |
| Night sea | `#071050` |
| Orange bubble | `#FF4A3C` to `#FFC03A` |
| Button | `#FFB32B` |
| Ad red | `#D81E4A` |
| Text on dark | `#FFF3E8` |

## Render again

Run in an empty folder, with `pip install bpy scikit-image numpy pillow uharfbuzz fonttools brotli cairosvg` (`bpy` is Blender 5.3):

```sh
export PYTHONPATH=<repo>/docs/brand/source
python3 $PYTHONPATH/shape.py                                  # bub.npz and plain.npz, the bubble models
python3 $PYTHONPATH/scene.py layers 1024 128 icon.png         # also: moon, dawn
python3 $PYTHONPATH/moods.py 896 90 inbox,search,spam,privacy # b_<name>.png
python3 $PYTHONPATH/word.py                                   # word.svg
```
