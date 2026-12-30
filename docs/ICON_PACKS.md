# Icon packs

Overcast can use your own weather icons. Put them in a zip file, then import it from **Settings → Display and behavior → Icon style → Import icons**. The pack is used in the app, the widgets, the day preview notification and the Essentials island.

Only share icons that you made or have permission to share.

## Quick start

Name your files after the [icon names](#icon-names) below and zip them:

```
my-icons.zip
├── clear_day.svg
├── clear_night.svg
├── cloudy.svg
├── rain.svg
└── snow.svg
```

That's a complete pack. The zip's file name becomes the pack's name.

To offer several styles in one pack, put each in its own folder. The folder names become the style names, and Overcast shows them in a second row when the pack is selected.

```
my-icons.zip
├── Filled/
│   ├── clear_day.svg
│   └── rain.svg
└── Outlined/
    ├── clear_day.svg
    └── rain.svg
```

## Files

- **Types:** SVG, PNG or WebP. Android vector drawables (`.xml`) don't work.
- **Size:** icons are stored at 256 × 256 px. Use square images of at least that size. Other shapes are centred, not stretched.
- **Background:** transparent.
- **SVG:** shapes, gradients, masks and basic CSS work. Filters, animations and linked files don't. If an SVG looks wrong, export it as PNG.
- **Limits:** 2 MB per file, 32 MB per zip (also when unpacked), 2,000 files and 12 styles.

## Icon names

Capital letters don't matter, and `-` or a space works in place of `_`.

### Weather

Each style needs at least one of these.

| Name | Shown for | If it's missing |
| --- | --- | --- |
| `clear_day` | Clear sky, day | Built-in icon |
| `clear_night` | Clear sky, night | Built-in icon |
| `partly_cloudy_day` | Some clouds, day | `cloudy` |
| `partly_cloudy_night` | Some clouds, night | `cloudy` |
| `cloudy` | Overcast, or unknown weather | Built-in icon |
| `fog` | Fog, mist, haze | `cloudy` |
| `drizzle` | Drizzle | `rain` |
| `rain` | Rain | `heavy_rain`, then `drizzle` |
| `heavy_rain` | Heavy rain | `rain` |
| `sleet` | Sleet, freezing rain | `hail`, then `snow` |
| `snow` | Snow | `sleet` |
| `hail` | Hail | `sleet` |
| `thunderstorm` | Thunderstorm | Built-in icon |

### Details

Optional. These are the small icons next to values such as humidity and wind.

| Name | Shown for | If it's missing |
| --- | --- | --- |
| `humidity` | Humidity, waves | `dew_point` |
| `wind` | Wind | `gusts` |
| `gusts` | Wind gusts, swell | `wind` |
| `rain_chance` | Chance of rain, storm risk | `heavy_rain`, then `rain` |
| `precipitation` | Rain and snow amounts | `rain`, then `heavy_rain` |
| `uv` | UV index, sunrise, sunset, daylight | `clear_day` |
| `temperature` | Feels like | `clear_day` |
| `pressure` | Air pressure | Built-in icon |
| `visibility` | Visibility | `fog` |
| `dew_point` | Dew point, freezing level | `humidity` |
| `cloud_cover` | Cloud cover | `cloudy` |
| `altitude` | Altitude | Built-in icon |

If none of the replacements are in the pack either, Overcast uses a built-in icon.

## pack.json

Add a `pack.json` to set the pack's name and author, tint the icons, or use files with other names. It goes at the top of the zip, or at the top of the folder you zipped.

```json
{
  "name": "My icons",
  "author": "Your name",
  "styles": [
    {
      "name": "Filled",
      "folder": "filled",
      "icons": {
        "clear_day": "sun.svg",
        "clear_night": "moon.svg",
        "rain": "showers.svg"
      }
    },
    {
      "name": "Glyphs",
      "folder": "glyphs",
      "tint": true
    }
  ]
}
```

| Field | Meaning |
| --- | --- |
| `name` | Pack name. Defaults to the zip's file name. |
| `author` | Shown under the pack's name. Optional. |
| `styles` | The styles, in the order they're shown. The first one is selected on import. |
| `styles[].name` | Style name. Defaults to the pack's name. |
| `styles[].folder` | Folder with this style's files. Defaults to the folder `pack.json` is in. |
| `styles[].tint` | `true` for single-colour glyphs that should take on the app's colours. `false`, the default, keeps the icons' own colours. |
| `styles[].icons` | Maps icon names to files inside `folder`. |

- Files that already use an icon name are picked up without being listed. An entry in `icons` wins over them.
- One file can be used for several icon names.
- For a single style, leave out `styles` and put `folder`, `tint` and `icons` at the top level.
- Only folders listed in `styles` are used once there is a `pack.json`.

## Good to know

- Importing the same zip again replaces the earlier copy. A changed zip is added as a new pack, so delete the old one.
- A settings backup remembers which pack was selected, but doesn't contain the icons. Import the zip again on the new phone.
- The Home icon in the toolbar and the small icon in the status bar don't change.
