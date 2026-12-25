#!/usr/bin/env python3
"""Sends a new scene request to Telegram, with its photos.

Issue text and images are untrusted: text is escaped, and only GitHub-hosted images are fetched.
"""
import html
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

from scene_contributions import coordinates, distance_km, field

IMAGE_HOSTS = ("https://github.com/user-attachments/assets/", "https://user-images.githubusercontent.com/")
MAX_PHOTOS = 10
MAX_DOWNLOAD = 25 * 1024 * 1024
MAX_UPLOAD = 9 * 1024 * 1024
CAPTION_LIMIT = 1024


def short(value, limit=80):
    value = " ".join(value.split())
    return value if len(value) <= limit else value[: limit - 1].rstrip() + "…"


def image_urls(body):
    found = re.findall(r'<img\b[^>]*?\bsrc="([^"]+)"|!\[[^\]]*\]\(([^)\s]+)', body)
    urls = [a or b for a, b in found]
    return list(dict.fromkeys(u for u in urls if u.startswith(IMAGE_HOSTS)))[:MAX_PHOTOS]


def loose(body, *names):
    for name in names:
        match = re.search(rf"^[\s*\-]*(?:\*\*)?{name}(?:\*\*)?\s*:\s*(?:\*\*)?\s*(.+)$", body, re.M | re.I)
        if match:
            return match.group(1).strip().strip("*")
    return ""


def spot_of(body):
    spot = coordinates(body)
    if spot:
        return spot
    value = loose(body, "Coordinates")
    return coordinates(f"### Coordinates\n{value}\n") if value else None


def covering(spot):
    try:
        scenes = json.loads(Path("app/src/main/assets/scenes.json").read_text("utf-8"))["scenes"]
    except OSError:
        return []
    return [s["name"] for s in scenes if distance_km(spot, (s["latitude"], s["longitude"])) <= s["radiusKm"]]


def excerpt(body, limit=350):
    text = re.sub(r"<[^>]+>|!\[[^\]]*\]\([^)]*\)", "", body)
    text = re.sub(r"^[\s*\-]*(?:\*\*)?(?:City|Place|Coordinates|Landmarks?[^:\n]*)(?:\*\*)?\s*:.*$", "", text, flags=re.M | re.I)
    text = re.sub(r"\n\s*\n+", "\n", text).strip()
    return text if len(text) <= limit else text[: limit - 1].rstrip() + "…"


def message(issue):
    body = (issue.get("body") or "").replace("\r\n", "\n")
    title = re.sub(r"^\[Scene\]:?\s*", "", issue["title"], flags=re.I).strip()
    place = field(body, "Place") or loose(body, "City", "Place") or title or "Unnamed place"
    country = field(body, "Country")
    if country and country.lower() not in place.lower():
        place = f"{place}, {country}"
    landmark = field(body, "Landmark") or loose(body, "Landmarks? in the artwork", "Landmarks?")
    credit = field(body, "Credit")
    spot = spot_of(body)
    author = issue["user"]["login"]
    esc = lambda value, limit=80: html.escape(short(value, limit))

    lines = ["🌄 <b>New scene request</b>", "", f"<b>{esc(place)}</b>"]
    if spot:
        where = f"{spot[0]:.4f}, {spot[1]:.4f}"
        lines.append(f"📍 <a href=\"https://www.google.com/maps?q={spot[0]},{spot[1]}\">{where}</a>")
    if landmark:
        lines.append(f"🏛 {esc(landmark, 160)}")
    if credit:
        lines.append(f"✍️ Credit: {esc(credit)}")
    lines.append(f"👤 <a href=\"https://github.com/{html.escape(author)}\">{html.escape(author)}</a>")
    names = covering(spot) if spot else []
    if names:
        lines.append(f"⚠️ Already covered by {esc(', '.join(names), 120)}")
    if not field(body, "Place") and body.strip():
        lines += ["", f"<blockquote>{html.escape(excerpt(body))}</blockquote>"]
    link = f"<a href=\"{html.escape(issue['html_url'])}\">Open issue #{issue['number']}</a>"
    text = "\n".join(lines)
    if len(text) + len(link) + 2 > CAPTION_LIMIT:
        text = text.split("\n\n<blockquote>")[0]
    return f"{text}\n\n{link}"


def fetch(urls, folder):
    photos = []
    convert = shutil.which("magick") or shutil.which("convert")
    for index, url in enumerate(urls):
        raw = folder / f"raw{index}"
        result = subprocess.run(
            ["curl", "-sSfL", "--proto", "=https", "--proto-redir", "=https", "--max-time", "60",
             "--max-filesize", str(MAX_DOWNLOAD), "-o", str(raw), url],
        )
        if result.returncode or not raw.exists():
            continue
        head = raw.read_bytes()[:12]
        if not (head.startswith((b"\xff\xd8\xff", b"\x89PNG")) or (head[:4] == b"RIFF" and head[8:] == b"WEBP")):
            continue
        photo = folder / f"photo{index}.jpg"
        resized = convert and not subprocess.run(
            [convert, f"{raw}[0]", "-auto-orient", "-resize", "2560x2560>", "-strip", "-quality", "85", str(photo)],
        ).returncode
        if not resized:
            photo = raw
        if photo.stat().st_size <= MAX_UPLOAD:
            photos.append(photo)
    return photos


def call(method, fields, files=()):
    command = ["curl", "-sS", "--max-time", "120", f"https://api.telegram.org/bot{os.environ['BOT_TOKEN']}/{method}"]
    for name, value in fields.items():
        command += ["--form-string", f"{name}={value}"]
    for name, path in files:
        command += ["-F", f"{name}=@{path}"]
    result = subprocess.run(command, capture_output=True, text=True)
    try:
        reply = json.loads(result.stdout)
    except ValueError:
        reply = {"ok": False, "description": "no readable reply"}
    if not reply.get("ok"):
        print(f"{method} failed: {reply.get('description')}")
    return reply.get("ok", False)


def send(text, photos):
    target = {"chat_id": os.environ["CHAT_ID"], "message_thread_id": os.environ["TOPIC_ID"]}
    if len(photos) == 1:
        if call("sendPhoto", {**target, "caption": text, "parse_mode": "HTML"}, [("photo", photos[0])]):
            return True
    elif photos:
        media = [{"type": "photo", "media": f"attach://p{i}"} for i in range(len(photos))]
        media[0].update(caption=text, parse_mode="HTML")
        files = [(f"p{i}", path) for i, path in enumerate(photos)]
        if call("sendMediaGroup", {**target, "media": json.dumps(media)}, files):
            return True
    return call("sendMessage", {**target, "text": text, "parse_mode": "HTML"})


def main():
    issue = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text("utf-8"))["issue"]
    text = message(issue)
    with tempfile.TemporaryDirectory() as folder:
        photos = fetch(image_urls(issue.get("body") or ""), Path(folder))
        if os.environ.get("DRY_RUN"):
            print(text)
            print(f"--- {len(photos)} photo(s), {len(text)} characters: " + ", ".join(f"{p.stat().st_size // 1024} KB" for p in photos))
            return
        if not send(text, photos):
            sys.exit("Telegram did not accept the message")


if __name__ == "__main__":
    main()
