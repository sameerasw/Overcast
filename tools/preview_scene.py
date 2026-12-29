#!/usr/bin/env python3
"""Renders scenes/<id> by day and night, plus its landmark, to a PNG. Needs rsvg-convert."""
import subprocess
import sys
from pathlib import Path

from build_scenes import SOURCE, layers

THEMES = [("#8fbdf0", "#dcebfb", "#2c5d94"), ("#0d1626", "#1c3152", "#5b7fb5")]


def paths(items, color):
    return "".join(
        f'<path fill="{color}" fill-opacity="{i["alpha"]}" fill-rule="{"evenodd" if i.get("evenOdd") else "nonzero"}" d="{i["path"]}"/>'
        for i in items
    )


def lights(items):
    colors = {"lights": "#ffd48a", "lamps": "#ffbf5c", "beacons": "#ff5a4f"}
    return "".join(f'<path fill="{c}" d="{i[k]}"/>' for i in items for k, c in colors.items() if k in i)


def render(scene_id, output):
    scene = layers(SOURCE / scene_id / "scene.svg", 360, 140, marks=True)
    landmark = layers(SOURCE / scene_id / "landmark.svg", 64, 64)
    parts = []
    for n, (top, bottom, ink) in enumerate(THEMES):
        y = n * 190
        parts.append(
            f'<linearGradient id="s{n}" x2="0" y2="1"><stop stop-color="{top}"/><stop offset="1" stop-color="{bottom}"/></linearGradient>'
            f'<rect y="{y}" width="540" height="180" fill="url(#s{n})"/>'
            f'<g transform="translate(0 {y + 40})">{paths(scene, ink)}{lights(scene) if n else ""}</g>'
            f'<g transform="translate(378 {y + 14}) scale(2.3)">{paths(landmark, ink)}</g>'
            f'<g transform="translate(362 {y + 148}) scale(.4)">{paths(landmark, ink)}</g>'
        )
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 540 370">{"".join(parts)}</svg>'
    subprocess.run(["rsvg-convert", "-w", "1620", "-o", str(output)], input=svg.encode(), check=True)


if __name__ == "__main__":
    if len(sys.argv) not in (2, 3):
        sys.exit("Usage: preview_scene.py <id> [output.png]")
    target = Path(sys.argv[2] if len(sys.argv) == 3 else f"build/scene-preview-{sys.argv[1]}.png")
    target.parent.mkdir(parents=True, exist_ok=True)
    render(sys.argv[1], target)
    print(target)
