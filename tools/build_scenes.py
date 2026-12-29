#!/usr/bin/env python3
"""Validates scenes/<id>/ and packs them into app/src/main/assets/scenes.json."""
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SOURCE = ROOT / "scenes"
OUTPUT = ROOT / "app/src/main/assets/scenes.json"
SVG = "{http://www.w3.org/2000/svg}"
PATH_DATA = re.compile(r"[Mm][MmLlHhVvCcSsQqTtAaZz0-9eE+\-.,\s]+")
PATH_ATTRIBUTES = {"d", "fill", "fill-opacity", "fill-rule", "data-pivot"}
MAX_BYTES = 256 * 1024
MARKS = {"#ffffff": "lights", "#ffbf00": "lamps", "#ff0000": "beacons", "#0000ff": "water"}
SPIN = "#ff00ff"
ABSOLUTE = re.compile(r"[MLHVCSQTAZ0-9eE+\-.,\s]+")
CORNERS = re.compile(r"(?:M[0-9\-.,\s]+(?:L[0-9\-.,\s]+)*Z\s*)+")


def layers(file, width, height, marks=False):
    if file.stat().st_size > MAX_BYTES:
        raise ValueError(f"{file.name} is over {MAX_BYTES // 1024} KB")
    root = ET.parse(file).getroot()
    if root.get("viewBox") != f"0 0 {width} {height}":
        raise ValueError(f"{file.name} needs viewBox 0 0 {width} {height}")
    result = []
    for node in root:
        if node.tag != SVG + "path":
            raise ValueError(f"{file.name} may only contain <path>, found <{node.tag.removeprefix(SVG)}>")
        extra = set(node.keys()) - PATH_ATTRIBUTES
        if extra:
            raise ValueError(f"{file.name} has unsupported attributes: {', '.join(sorted(extra))}")
        data = " ".join(node.get("d", "").split())
        if not PATH_DATA.fullmatch(data):
            raise ValueError(f"{file.name} has invalid path data")
        fill = node.get("fill", "").lower()
        if fill in MARKS or fill == SPIN:
            if not marks:
                raise ValueError(f"{file.name} can't use the colour {fill}")
        if fill in MARKS:
            if not result:
                raise ValueError(f"{file.name} needs a layer before {fill}")
            key = MARKS[fill]
            # The app takes these apart at every M, and reads water as corner points.
            if not data.startswith("M") or "m" in data:
                raise ValueError(f"{file.name} needs every {key} shape to start with an absolute M")
            if key == "water" and not CORNERS.fullmatch(data):
                raise ValueError(f"{file.name} may only draw water with M, L and Z")
            result[-1][key] = " ".join(filter(None, (result[-1].get(key), data)))
            continue
        alpha = float(node.get("fill-opacity", "1"))
        if not 0 < alpha <= 1:
            raise ValueError(f"{file.name} has a fill-opacity outside 0..1")
        layer = {"alpha": alpha, "path": data}
        if node.get("fill-rule") == "evenodd":
            layer["evenOdd"] = True
        if fill == SPIN:
            pivot = [float(v) for v in node.get("data-pivot", "").split(",")]
            if len(pivot) != 2:
                raise ValueError(f"{file.name} needs data-pivot=\"x,y\" on spinning parts")
            if not ABSOLUTE.fullmatch(data):
                raise ValueError(f"{file.name} may only use absolute commands in spinning parts")
            layer["spin"] = pivot
        result.append(layer)
    if not result:
        raise ValueError(f"{file.name} is empty")
    return result


def load(folder):
    if not re.fullmatch(r"[a-z0-9-]+", folder.name):
        raise ValueError("the folder name may only use a-z, 0-9 and -")
    info = json.loads((folder / "info.json").read_text("utf-8"))
    if not (-90 <= info["latitude"] <= 90 and -180 <= info["longitude"] <= 180):
        raise ValueError("coordinates are out of range")
    if not 1 <= info["radiusKm"] <= 200:
        raise ValueError("radiusKm must be between 1 and 200")
    scene = layers(folder / "scene.svg", 360, 140, marks=True)
    planes = info.get("planes")
    if planes is not None and (any(type(p) is not int or p < 1 for p in planes) or sum(planes) != len(scene)):
        raise ValueError(f"planes must be path counts adding up to {len(scene)}")
    return {
        "id": folder.name,
        "name": info["name"],
        "country": info["country"],
        "latitude": info["latitude"],
        "longitude": info["longitude"],
        "radiusKm": info["radiusKm"],
        "credit": info.get("credit", ""),
        "scene": scene,
        "landmark": layers(folder / "landmark.svg", 64, 64),
    } | ({"planes": planes} if planes else {})


def main():
    scenes, failed = [], False
    for folder in sorted(p for p in SOURCE.iterdir() if p.is_dir()):
        try:
            scenes.append(load(folder))
        except (OSError, KeyError, TypeError, ValueError, ET.ParseError) as error:
            failed = True
            print(f"{folder.name}: {error}", file=sys.stderr)
    if failed:
        return 1
    previous = json.loads(OUTPUT.read_text("utf-8")) if OUTPUT.exists() else {"revision": 0, "scenes": None}
    if previous["scenes"] == scenes:
        print(f"No changes, still revision {previous['revision']}")
        return 0
    catalog = {"format": 1, "revision": previous["revision"] + 1, "scenes": scenes}
    OUTPUT.write_text(json.dumps(catalog, ensure_ascii=False, separators=(",", ":")) + "\n", "utf-8")
    print(f"Revision {catalog['revision']}: {len(scenes)} scenes, {OUTPUT.stat().st_size / 1024:.0f} KB")
    return 0


if __name__ == "__main__":
    sys.exit(main())
