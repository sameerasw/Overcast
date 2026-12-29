#!/usr/bin/env python3
"""Renders scenes/<id> and its landmark to a PNG, with the app's effects on it. Needs rsvg-convert."""
import json
import re
import subprocess
import sys
from pathlib import Path

from build_scenes import SOURCE, layers

DAY = ("#8fbdf0", "#dcebfb", "#2c5d94")
NIGHT = ("#0d1626", "#1c3152", "#5b7fb5")
COLORS = {"lights": "#ffd48a", "lamps": "#ffbf5c", "beacons": "#ff5a4f"}

# These follow ScenePlanes.kt, SceneLights.kt, SceneMotion.kt and WidgetScenes.kt.
SHADE_STEP = 0.04
FAR_SHARE = 0.15
REACH = 12
SNOW_DEPTH = 1.9
HAZE = 0.75
OPEN_WATER = 135
WATER_BELOW = 36
WIDGET_HEIGHT, WIDGET_TOP = 75, 7.5


def shape(item, color, opacity=None):
    alpha = item["alpha"] if opacity is None else opacity
    rule = "evenodd" if item.get("evenOdd") else "nonzero"
    return f'<path fill="{color}" fill-opacity="{alpha}" fill-rule="{rule}" d="{item["path"]}"/>'


def paths(items, color):
    return "".join(shape(i, color) for i in items)


def group_planes(items, sizes):
    if not sizes:
        sizes, darkest = [], 0
        for item in items:
            if not sizes or item["alpha"] > darkest + SHADE_STEP:
                sizes.append(1)
            else:
                sizes[-1] += 1
            darkest = max(darkest, item["alpha"])
    rest = iter(items)
    planes = [[next(rest) for _ in range(size)] for size in sizes]
    shades = [max(i["alpha"] for i in plane) for plane in planes]
    low, spread = min(shades), max(shades) - min(shades)
    return [(plane, (shade - low) / spread if spread else 1) for plane, shade in zip(planes, shades)]


def water_areas(items):
    areas = []
    for item in items:
        for area in re.findall(r"M[^M]*", item.get("water", "")):
            n = [float(v) for v in re.findall(r"-?\d*\.?\d+", area)]
            areas.append((min(n[::2]), min(n[1::2]), max(n[::2]), max(n[1::2])))
    return areas


class Sheet:
    def __init__(self):
        self.defs, self.body, self.count = [], [], 0

    def define(self, markup):
        self.count += 1
        self.defs.append(markup.replace("ID", f"d{self.count}", 1))
        return f"url(#d{self.count})"

    def panel(self, x, y, planes, theme, label, night=False, shift=0, snow=False, haze=0.0, crop=None):
        top, bottom, ink = theme
        height, lift = crop or (190, 10)
        sky = self.define(f'<linearGradient id="ID" x2="0" y2="1"><stop stop-color="{top}"/><stop offset="1" stop-color="{bottom}"/></linearGradient>')
        clip = self.define(f'<clipPath id="ID"><rect width="360" height="{height}"/></clipPath>')
        items = [i for plane, _ in planes for i in plane]
        areas = water_areas(items)
        art = ""
        for n, (plane, depth) in enumerate(planes):
            moved = shift * (FAR_SHARE + (1 - FAR_SHARE) * depth)
            drawn = "".join(shape(i, ink) for i in plane)
            if night or snow:
                # Nearer planes hide the lights and snow behind them.
                nearer = "".join(
                    f'<g transform="translate({shift * (FAR_SHARE + (1 - FAR_SHARE) * d) - moved:.2f} 0)">{"".join(shape(i, "#000", 1) for i in p)}</g>'
                    for p, d in planes[n + 1:]
                )
                hidden = self.define(f'<mask id="ID" maskUnits="userSpaceOnUse" x="-20" y="0" width="400" height="140"><rect x="-20" width="400" height="140" fill="#fff"/>{nearer}</mask>')
            if night:
                drawn += f'<g mask="{hidden}">' + "".join(f'<path fill="{c}" d="{i[k]}"/>' for i in plane for k, c in COLORS.items() if k in i) + "</g>"
            if snow:
                solid = "".join(shape(i, "#fff", 1) for i in plane if "spin" not in i)
                lower = "".join(shape(i, "#000", 1) for i in plane if "spin" not in i)
                dry = "".join(f'<rect x="{a}" y="{b - 1.5}" width="{c - a}" height="{d - b + 1.5}" fill="#000"/>' for a, b, c, d in water_areas(plane))
                cap = self.define(f'<mask id="ID" maskUnits="userSpaceOnUse" x="-20" y="0" width="400" height="140">{solid}<g transform="translate(0 {SNOW_DEPTH})">{lower}</g>{dry}</mask>')
                drawn += f'<g mask="{hidden}"><rect x="-20" width="400" height="140" fill="#f4f8ff" mask="{cap}"/></g>'
            clear = 1 - haze * HAZE * (1 - depth)
            art += f'<g transform="translate({moved:.2f} 0)" opacity="{clear:.2f}">{drawn}</g>'
        if crop is None:
            start = 0.82 if areas else 0.45
            fade = self.define(f'<linearGradient id="ID" gradientUnits="userSpaceOnUse" y1="{140 * start}" x2="0" y2="140"><stop stop-color="#fff"/><stop offset="1" stop-color="#000"/></linearGradient>')
            mask = self.define(f'<mask id="ID" maskUnits="userSpaceOnUse" x="-20" y="0" width="400" height="140"><rect x="-20" width="400" height="140" fill="{fade}"/></mask>')
            mirrored = "".join(self.reflection(area, areas, art) for area in areas)
            art = f'<g mask="{mask}">{art}</g>{mirrored}'
        if shift:
            # The app draws it wider than the screen, so the edges stay covered.
            wider = 1 + 2 * REACH / 360
            art = f'<g transform="translate({-REACH} {140 * (1 - wider):.2f}) scale({wider:.4f})">{art}</g>'
        self.body.append(
            f'<g transform="translate({x} {y})"><g clip-path="{clip}"><rect width="360" height="{height}" fill="{sky}"/>'
            f'<g transform="translate(0 {lift})">{art}</g></g>'
            f'<text x="6" y="{height + 9}" font-size="7" font-family="sans-serif" fill="#444">{label}</text></g>'
        )

    def reflection(self, area, areas, art):
        left, top, right, bottom = area
        shore = top
        while above := next((a for a in areas if a[1] < shore <= a[3] + 2.5 and a[0] < right and a[2] > left), None):
            shore = above[1]
        end = 140 + WATER_BELOW if bottom >= OPEN_WATER else bottom
        squeeze = min(1, max(end - shore, 1) / 60)
        clip = self.define(f'<clipPath id="ID"><rect x="{left}" y="{top}" width="{right - left}" height="{end - top}"/></clipPath>')
        fade = self.define(f'<linearGradient id="ID" gradientUnits="userSpaceOnUse" y1="{shore}" x2="0" y2="{end}"><stop stop-color="#fff" stop-opacity=".8"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></linearGradient>')
        mask = self.define(f'<mask id="ID" maskUnits="userSpaceOnUse" x="0" y="{top}" width="360" height="{end - top}"><rect y="{top}" width="360" height="{end - top}" fill="{fade}"/></mask>')
        return f'<g clip-path="{clip}"><g mask="{mask}"><g transform="translate(0 {shore * (1 + squeeze):.2f}) scale(1 {-squeeze:.3f})">{art}</g></g></g>'

    def landmark(self, x, y, items, theme):
        top, bottom, ink = theme
        sky = self.define(f'<linearGradient id="ID" x2="0" y2="1"><stop stop-color="{top}"/><stop offset="1" stop-color="{bottom}"/></linearGradient>')
        self.body.append(
            f'<rect x="{x}" y="{y}" width="170" height="190" fill="{sky}"/>'
            f'<g transform="translate({x + 18} {y + 14}) scale(2.1)">{paths(items, ink)}</g>'
            f'<g transform="translate({x + 6} {y + 158}) scale(.4)">{paths(items, ink)}</g>'
        )

    def write(self, output, width, height):
        svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}"><defs>{"".join(self.defs)}</defs><rect width="{width}" height="{height}" fill="#fff"/>{"".join(self.body)}</svg>'
        subprocess.run(["rsvg-convert", "-w", "2000", "-o", str(output)], input=svg.encode(), check=True)


def render(scene_id, output):
    folder = SOURCE / scene_id
    scene = layers(folder / "scene.svg", 360, 140, marks=True)
    landmark = layers(folder / "landmark.svg", 64, 64)
    planes = group_planes(scene, json.loads((folder / "info.json").read_text("utf-8")).get("planes"))
    sheet = Sheet()
    sheet.panel(0, 0, planes, DAY, "Day")
    sheet.panel(370, 0, planes, NIGHT, "Night, every light on", night=True)
    sheet.landmark(740, 0, landmark, DAY)
    sheet.panel(0, 205, planes, DAY, "Tilted left", shift=-REACH)
    sheet.panel(370, 205, planes, DAY, "Tilted right", shift=REACH)
    sheet.landmark(740, 205, landmark, NIGHT)
    sheet.panel(0, 410, planes, ("#8795a8", "#c5cedb", "#48607f"), "Snow", snow=True)
    sheet.panel(370, 410, planes, ("#a9b4c2", "#d5dbe3", "#5c6f88"), "Dense fog", haze=1.0)
    sheet.panel(0, 615, planes, DAY, "Shortest widget", crop=(WIDGET_HEIGHT, WIDGET_TOP))
    sheet.panel(370, 615, planes, NIGHT, "Shortest widget at night", night=True, crop=(WIDGET_HEIGHT, WIDGET_TOP))
    sheet.write(output, 910, 705)


if __name__ == "__main__":
    if len(sys.argv) not in (2, 3):
        sys.exit("Usage: preview_scene.py <id> [output.png]")
    target = Path(sys.argv[2] if len(sys.argv) == 3 else f"build/scene-preview-{sys.argv[1]}.png")
    target.parent.mkdir(parents=True, exist_ok=True)
    render(sys.argv[1], target)
    print(target)
