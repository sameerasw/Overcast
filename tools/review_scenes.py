#!/usr/bin/env python3
"""Local page for reviewing lights and moving parts: python3 tools/review_scenes.py [scenes folder]

Add ?scene=<id> to the address to start at one scene.
"""
import json
import sys
import tempfile
import xml.etree.ElementTree as ET
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from xml.sax.saxutils import quoteattr

from build_scenes import SOURCE, SVG, layers

PORT = 8765
PAGE = Path(__file__).with_name("review_scenes.html")
FOLDER = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else SOURCE
HOSTS = {f"localhost:{PORT}", f"127.0.0.1:{PORT}"}


def folders():
    return sorted(p for p in FOLDER.iterdir() if (p / "scene.svg").exists())


def read(folder):
    info = json.loads((folder / "info.json").read_text("utf-8"))
    paths = [
        {
            "d": " ".join(n.get("d", "").split()),
            "fill": n.get("fill", "").lower(),
            "alpha": n.get("fill-opacity", "1"),
            "evenOdd": n.get("fill-rule") == "evenodd",
            "pivot": n.get("data-pivot"),
        }
        for n in ET.parse(folder / "scene.svg").getroot().iter(SVG + "path")
    ]
    return {"id": folder.name, "name": info["name"], "reviewed": info.get("reviewed", False), "issue": info.get("issue"), "landmark": (folder / "landmark.svg").read_text("utf-8"), "planes": info.get("planes"), "paths": paths}


def markup(paths):
    lines = []
    for p in paths:
        attributes = {
            "fill": p.get("fill"),
            "fill-opacity": p.get("alpha"),
            "fill-rule": "evenodd" if p.get("evenOdd") else None,
            "data-pivot": p.get("pivot"),
            "d": p["d"],
        }
        lines.append("  <path " + " ".join(f"{k}={quoteattr(str(v))}" for k, v in attributes.items() if v) + "/>")
    return '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 360 140">\n' + "\n".join(lines) + "\n</svg>\n"


def save(folder, data):
    text = markup(data["paths"])
    with tempfile.TemporaryDirectory() as temp:
        draft = Path(temp) / "scene.svg"
        draft.write_text(text, "utf-8")
        shapes = layers(draft, 360, 140, marks=True)
    info_file = folder / "info.json"
    info = json.loads(info_file.read_text("utf-8"))
    planes = data.get("planes")
    if planes:
        if sum(planes) != len(shapes):
            raise ValueError("planes don't match the layers")
        info["planes"] = planes
    info["reviewed"] = bool(data["reviewed"])
    if not info["reviewed"]:
        del info["reviewed"]
    (folder / "scene.svg").write_text(text, "utf-8")
    info_file.write_text(json.dumps(info, indent=2, ensure_ascii=False) + "\n", "utf-8")


class Handler(BaseHTTPRequestHandler):
    def reply(self, status, body, kind="application/json"):
        self.send_response(status)
        self.send_header("Content-Type", f"{kind}; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        if self.headers.get("Host") not in HOSTS:
            return self.reply(403, b"{}")
        if self.path.split("?")[0] == "/":
            return self.reply(200, PAGE.read_bytes(), "text/html")
        if self.path == "/scenes":
            return self.reply(200, json.dumps([read(f) for f in folders()], ensure_ascii=False).encode())
        self.reply(404, b"{}")

    # Asking for JSON keeps other websites from posting here through the browser.
    def do_POST(self):
        if self.headers.get("Host") not in HOSTS or self.headers.get("Content-Type") != "application/json":
            return self.reply(403, b"{}")
        folder = next((f for f in folders() if self.path == f"/scenes/{f.name}"), None)
        if folder is None:
            return self.reply(404, b"{}")
        try:
            save(folder, json.loads(self.rfile.read(int(self.headers["Content-Length"]))))
        except (KeyError, TypeError, ValueError, ET.ParseError) as error:
            return self.reply(400, json.dumps({"error": str(error)}).encode())
        self.reply(200, b"{}")

    def log_message(self, *args):
        pass


if __name__ == "__main__":
    print(f"Reviewing {FOLDER} at http://localhost:{PORT}")
    ThreadingHTTPServer(("127.0.0.1", PORT), Handler).serve_forever()
