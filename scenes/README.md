# Location scenes

Each folder is one place. The folder name is its permanent id.

| File | Contents |
| --- | --- |
| `info.json` | Name, country, coordinates, the radius in km the scene covers (1 to 200) and the credit |
| `scene.svg` | The wide background, `viewBox="0 0 360 140"` |
| `landmark.svg` | The landmark on the globe, `viewBox="0 0 64 64"`, standing on y = 62 |

SVGs may only contain `<path>` elements with `d`, `fill`, `fill-opacity` and `fill-rule`. The app replaces the colour with its own, so depth comes from `fill-opacity`: around 0.35 for the distance, 0.6 for the middle and 1 for the foreground. Transforms, strokes and groups aren't supported.

After changing anything, pack the catalogue:

```bash
python3 tools/build_scenes.py
```

This checks every folder, writes `app/src/main/assets/scenes.json` and raises its revision. To reach installed apps, copy it to `public/overcast-scenes.json` in the sameerasw.com repo and push:

```bash
cp app/src/main/assets/scenes.json ../sameerasw.com/public/overcast-scenes.json
```

The push syncs it to Cloudflare KV, which serves it at `https://sameerasw.com/overcast/scenes.json`. Apps ignore a revision they already have.
