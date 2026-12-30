# Location scenes

Each folder is one place. The folder name is its permanent id.

| File | Contents |
| --- | --- |
| `info.json` | Name, country, coordinates, the radius in km the scene covers (1 to 200), the credit and, for contributions, the `issue` number |
| `scene.svg` | The wide background, `viewBox="0 0 360 140"` |
| `landmark.svg` | The landmark on the globe, `viewBox="0 0 64 64"`, standing on y = 62 |

SVGs may only contain `<path>` elements with `d`, `fill`, `fill-opacity`, `fill-rule` and `data-pivot`. The app replaces the colour of ordinary layers with its own, so depth comes from `fill-opacity`: around 0.35 for the distance, 0.6 for the middle and 1 for the foreground. Transforms, strokes and groups aren't supported.

The layers move apart for parallax. A path with a higher `fill-opacity` than all before it starts a nearer layer, and a fainter one moves with the layer under it. If an object is drawn across several layers and comes apart, group them in `info.json`: `"planes": [1, 3]` moves the first path on its own and the next three together.

## What the app does with a scene

| Effect | What the drawing needs |
| --- | --- |
| Parallax | Each object in one layer, and layers that still look right 12 units apart |
| Lights, beacons, water, spinning parts | The colours below |
| Settled snow | Nothing. It lies on every upper edge, except in water and on spinning parts |
| Haze in fog and rain | A clear step in `fill-opacity` between distance and foreground |
| Lightning and fireworks | A recognisable skyline with open sky above it |
| Short widgets | Tall landmarks, since the smallest shows only the upper half of the drawing |

Generic scenes get everything except lights, water and spinning parts.

## Lights and moving parts

These colours in `scene.svg` have a meaning. Lights and water belong to the layer before them.

| Fill | Meaning |
| --- | --- |
| `#ffffff` | Windows that can light up at night |
| `#ffbf00` | Lamps that stay on all night |
| `#ff0000` | Blinking beacons |
| `#0000ff` | Water that reflects lights |
| `#ff00ff` | A part that spins around `data-pivot="x,y"` |

Start every shape in them with an absolute `M`. Water is read as rectangles, so draw it with `M`, `L` and `Z` only. Water that reaches y = 135 carries on below the drawing, and anything higher ends where it's drawn. Spinning parts with a shape nearly as wide as the whole, like a rim, turn slowly as wheels, and others turn with the wind as blades. Cabins stay upright if they have a window hole.

Mark them on the review page, which suggests windows from the holes in the buildings. Nothing is saved until you press Save or Approve:

```bash
python3 tools/review_scenes.py
```

Then open <http://localhost:8765>, or add `?scene=kandy` to start at one scene. Approving sets `"reviewed": true` in `info.json`. Pack the catalogue afterwards.

## Building

Preview a scene, then pack the catalogue:

```bash
python3 tools/preview_scene.py kandy
python3 tools/build_scenes.py
```

The preview shows the scene by day and night, tilted both ways, in snow and fog, and in the shortest widget. The second command checks every folder, writes `app/src/main/assets/scenes.json` and raises its revision.

## Publishing

Push to `develop`. The website copies the catalogue from there once a day and serves it at `https://sameerasw.com/overcast/scenes.json`, where both globes and installed apps pick it up. To publish straight away:

```bash
gh workflow run overcast-scenes.yml -R sameerasw/sameerasw.com
```

Once a scene with an `issue` number is live, the Scene Contributions workflow thanks the contributor and closes that issue.

## Splitting the catalogue later

One file is fine up to several hundred places; apps stop reading a file above 8 MB. To split it, keep `scenes.json` as the index and list the other files next to it:

```json
{"format": 1, "revision": 12, "scenes": [], "packs": [{"file": "scenes-1.json", "sha256": "..."}]}
```

Each pack is `{"scenes": [...]}`, served from the same folder, with the SHA-256 of its exact contents. Scenes can stay in the index too. Apps download every pack but only fetch the ones that changed. Never let an app pick packs by place, since that would reveal where someone is. The website globe reads only the single file for now, so update it before splitting.
