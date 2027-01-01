"""Checks scene contribution issues and closes them once their scene is live.

Issue text is untrusted: it is only parsed here, and nothing from it is repeated in comments.
"""
import json
import math
import os
import re
import subprocess
import sys
import urllib.request

REPO = os.environ.get("GITHUB_REPOSITORY", "sameerasw/Overcast")
LIVE_BASE = "https://sameerasw.com/overcast/"
CONTRIBUTIONS = "https://raw.githubusercontent.com/sameerasw/Overcast-scenes/main/dist/contributions.json"
GLOBE = "https://sameerasw.com/overcast/globe"
MARKER = "<!-- scene-check -->"
LABEL = "scene"
SAME_PLACE_KM = 25


def field(body, heading):
    match = re.search(rf"^### {re.escape(heading)}[ \t]*\n(.*?)(?=^### |\Z)", body.replace("\r\n", "\n"), re.M | re.S)
    value = match.group(1).strip() if match else ""
    return "" if value == "_No response_" else value


def coordinates(body):
    number = r"([-+]?\d{1,3}(?:\.\d+)?)"
    match = re.fullmatch(rf"\(?\s*{number}\s*[,;\s]\s*{number}\s*\)?", field(body, "Coordinates"))
    if not match:
        return None
    latitude, longitude = float(match.group(1)), float(match.group(2))
    return (latitude, longitude) if abs(latitude) <= 90 and abs(longitude) <= 180 else None


def distance_km(a, b):
    lat1, lon1, lat2, lon2 = map(math.radians, (*a, *b))
    h = math.sin((lat2 - lat1) / 2) ** 2 + math.cos(lat1) * math.cos(lat2) * math.sin((lon2 - lon1) / 2) ** 2
    return 12742 * math.asin(math.sqrt(min(1.0, h)))


def is_contribution(issue):
    return bool(re.search(r"^### Coordinates\s*$", issue.get("body") or "", re.M)) and "### Place" in issue["body"]


def download(url):
    request = urllib.request.Request(url, headers={"User-Agent": "Overcast scene contributions"})
    with urllib.request.urlopen(request, timeout=30) as response:
        return json.load(response)


def live_scenes():
    index = download(LIVE_BASE + "scenes.json")
    packs = [download(LIVE_BASE + pack["file"])["scenes"] for pack in index.get("packs", [])]
    return index["scenes"] + [scene for pack in packs for scene in pack]


def review(issue, scenes, others):
    """Returns the comment for an issue."""
    body = issue["body"]
    spot = coordinates(body)
    notes = []
    if spot is None:
        notes.append("I couldn't read the coordinates. Please edit the issue so they look like `7.2906, 80.6337`.")
    else:
        covering = [s for s in scenes if distance_km(spot, (s["latitude"], s["longitude"])) <= s["radiusKm"]]
        if covering:
            names = ", ".join(s["name"] for s in covering)
            notes.append(f"This spot already shows the {names} scene. If you'd like a different one for it, say so here.")
        same = [o["number"] for o in others if (at := coordinates(o["body"])) and distance_km(spot, at) <= SAME_PLACE_KM]
        if same:
            notes.append("Someone may have suggested this place already: " + ", ".join(f"#{n}" for n in same) + ".")
    intro = "Thanks for the suggestion! Every scene is drawn and checked by hand, so it can take a while."
    status = "\n".join(f"- {n}" for n in notes) if notes else f"Everything needed is here. You can see the current scenes on the [globe]({GLOBE})."
    return f"{MARKER}\n{intro}\n\n{status}"


def gh(*args, data=None):
    result = subprocess.run(["gh", *args], input=data, capture_output=True, text=True)
    if result.returncode:
        raise RuntimeError(f"gh {args[0]} {args[1]} failed: {result.stderr.strip()}")
    return result.stdout


def check(number):
    issue = json.loads(gh("api", f"repos/{REPO}/issues/{number}"))
    if issue["state"] != "open" or not is_contribution(issue):
        print("Not an open scene contribution")
        return
    scenes = live_scenes()
    gh("label", "create", LABEL, "-R", REPO, "--color", "5b8def", "--description", "A place for the scene globe", "--force")
    gh("issue", "edit", str(number), "-R", REPO, "--add-label", LABEL)
    listed = json.loads(gh("issue", "list", "-R", REPO, "--label", LABEL, "--state", "open", "--limit", "500", "--json", "number,body"))
    comment = review(issue, scenes, [o for o in listed if o["number"] != number])
    previous = json.loads(gh("api", f"repos/{REPO}/issues/{number}/comments?per_page=100"))
    mine = next((c for c in previous if c["user"]["login"] == "github-actions[bot]" and c["body"].startswith(MARKER)), None)
    if mine is None:
        gh("api", f"repos/{REPO}/issues/{number}/comments", "--input", "-", data=json.dumps({"body": comment}))
    elif mine["body"] != comment:
        gh("api", "-X", "PATCH", f"repos/{REPO}/issues/comments/{mine['id']}", "--input", "-", data=json.dumps({"body": comment}))


def finished(contributions, live_ids):
    """Maps issue numbers to the names of their scenes, for scenes that are live."""
    result = {}
    for number, scenes in contributions.items():
        names = [scene["name"] for scene in scenes if scene["id"] in live_ids]
        if names:
            result[int(number)] = names
    return result


def close():
    live_ids = {scene["id"] for scene in live_scenes()}
    for number, names in finished(download(CONTRIBUTIONS), live_ids).items():
        issue = json.loads(gh("api", f"repos/{REPO}/issues/{number}"))
        if issue["state"] != "open" or "pull_request" in issue:
            continue
        verb = "is" if len(names) == 1 else "are"
        message = f"{' and '.join(names)} {verb} now on the [scene globe]({GLOBE}) and will reach the app within a day. Thank you!"
        gh("issue", "close", str(number), "-R", REPO, "--reason", "completed", "--comment", message)
        print(f"Closed #{number}")


if __name__ == "__main__":
    if sys.argv[1:] == ["close"]:
        close()
    else:
        check(int(os.environ["ISSUE_NUMBER"]))
