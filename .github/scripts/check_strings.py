import json
import os
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

MARKER = "<!-- string-check -->"
MAX_ROWS = 50
SPEC = re.compile(r"%(?:(\d+)\$)?([-#+ 0,(]*)(\d+)?(\.\d+)?([a-zA-Z%])")
POSITIONAL = re.compile(r"%\d+\$")
CONVERSIONS = set("bBhHsScCdoxXeEfgGaA")


def arguments(text):
    found, problems, position, sequence = set(), [], 0, 0
    while (position := text.find("%", position)) >= 0:
        match = SPEC.match(text, position)
        if match and match[0] == "%%":
            position = match.end()
            continue
        if not match or match[5] not in CONVERSIONS or " " in match[2]:
            problems.append(text[position:position + 6])
            position += 1
            continue
        if match[1]:
            index = int(match[1])
        else:
            sequence += 1
            index = sequence
        found.add((index, match[5].lower()))
        position = match.end()
    return found, problems


def entries(root):
    for node in root:
        name = node.get("name")
        if node.tag == "string":
            yield (node.tag, name, ""), "".join(node.itertext())
        elif node.tag == "plurals":
            for item in node:
                yield (node.tag, name, item.get("quantity")), "".join(item.itertext())
        elif node.tag in ("string-array", "array"):
            for index, item in enumerate(node):
                yield (node.tag, name, str(index)), "".join(item.itertext())


def describe(args):
    return ", ".join(f"%{index}${kind}" for index, kind in sorted(args)) or "none"


def review(source, key, text):
    kind, _, quantity = key
    if source.strip() and not text.strip():
        return "Empty translation"
    expected, unusual = arguments(source)
    if not expected:
        return "Unexpected placeholder" if POSITIONAL.search(text) and not POSITIONAL.search(source) else None
    found, problems = arguments(text)
    if problems and not unusual:
        return f"Invalid format near '{problems[0]}', write a literal percent sign as %%"
    optional = kind == "plurals" and quantity != "other"
    if found == expected or (optional and found <= expected):
        return None
    return f"Placeholders differ, expected {describe(expected)} but found {describe(found)}"


def load(path, problems, label):
    try:
        root = ET.parse(path).getroot()
    except ET.ParseError as error:
        problems.append((label, "", f"Invalid XML: {error}", ""))
        return {}
    seen, result = set(), {}
    for node in root:
        identity = (node.tag, node.get("name"))
        if identity in seen:
            problems.append((label, identity[1], "Defined more than once", ""))
        seen.add(identity)
    result.update(entries(root))
    return result


def check(root):
    root, problems = Path(root), []
    sources = sorted(root.glob("*/src/*/res/values/strings.xml"))
    if not sources:
        problems.append(("", "", "No source strings.xml found", ""))
    for source_path in sources:
        source = load(source_path, problems, source_path.relative_to(root).as_posix())
        for key, text in source.items():
            args, unusual = arguments(text)
            if args and unusual:
                problems.append((source_path.relative_to(root).as_posix(), key[1], f"Invalid format near '{unusual[0]}'", text))
        for path in sorted(source_path.parent.parent.glob("values-*/strings.xml")):
            label = path.relative_to(root).as_posix()
            translated = load(path, problems, label)
            for key, text in translated.items():
                original = source.get(key)
                if original is None and key[0] == "plurals":
                    original = source.get((key[0], key[1], "other"))
                if original is None:
                    continue
                problem = review(original, key, text)
                if problem:
                    problems.append((label, key[1], problem, text))
            for kind, name in sorted({key[:2] for key in translated if key[0] != "string"}):
                if not any(key[:2] == (kind, name) for key in source):
                    continue
                if kind == "plurals":
                    if (kind, name, "other") not in translated:
                        problems.append((label, name, "Plural has no 'other' form", ""))
                elif sum(key[:2] == (kind, name) for key in translated) != sum(key[:2] == (kind, name) for key in source):
                    problems.append((label, name, "Array length differs from the source", ""))
    return problems


def code(text):
    text = re.sub(r"\s+", " ", text).replace("`", "'").replace("|", "\\|").strip()
    return f"`{text[:157] + '...' if len(text) > 160 else text}`" if text else ""


def report(problems):
    lines = [
        MARKER,
        f"### String check failed: {len(problems)} problem{'s' if len(problems) != 1 else ''}",
        "",
        "| File | String | Problem | Current text |",
        "| --- | --- | --- | --- |",
    ]
    lines += [f"| {code(file)} | {code(name)} | {code(problem)} | {code(text)} |" for file, name, problem, text in problems[:MAX_ROWS]]
    if len(problems) > MAX_ROWS:
        lines += ["", f"And {len(problems) - MAX_ROWS} more in the workflow log."]
    lines += ["", "Fix translations in Crowdin as well, otherwise the next sync brings them back."]
    return "\n".join(lines) + "\n"


def escape(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def gh(*args, payload=None):
    result = subprocess.run(["gh", "api", *args], input=json.dumps(payload) if payload else None, capture_output=True, text=True, check=True)
    return result.stdout


def comment(repo, number, problems):
    listed = gh(
        "--paginate", f"repos/{repo}/issues/{number}/comments",
        "--jq", f'.[] | select(.user.login == "github-actions[bot]" and (.body | startswith("{MARKER}"))) | .id',
    ).split()
    if problems:
        body = report(problems)
    elif listed:
        body = f"{MARKER}\n### String check passed\n\nThe problems found earlier are fixed.\n"
    else:
        return
    if listed:
        gh("-X", "PATCH", f"repos/{repo}/issues/comments/{listed[0]}", "--input", "-", payload={"body": body})
    else:
        gh("-X", "POST", f"repos/{repo}/issues/{number}/comments", "--input", "-", payload={"body": body})


def main():
    problems = check(sys.argv[1] if len(sys.argv) > 1 else ".")
    in_actions = os.environ.get("GITHUB_ACTIONS") == "true"
    for file, name, problem, text in problems:
        message = f"{name}: {problem}" if name else problem
        print(f"::error file={file}::{escape(message)}" if in_actions else f"{file}: {message} {text}")
    if problems and os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as summary:
            summary.write(report(problems))
    if os.environ.get("PR_NUMBER"):
        try:
            comment(os.environ["GITHUB_REPOSITORY"], os.environ["PR_NUMBER"], problems)
        except subprocess.CalledProcessError as error:
            print(f"::warning::Could not comment on the pull request: {escape(error.stderr)}")
    if not problems:
        print("All strings are valid")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
