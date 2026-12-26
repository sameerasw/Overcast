#!/usr/bin/env python3
"""Hashes paid app orders from Play Console sales reports into the Play build's assets.

Usage: build_early_orders.py REPORT.zip [REPORT.csv ...]
"""
import csv
import hashlib
import io
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUTPUT = ROOT / "app/src/play/assets/early_orders.txt"
PACKAGE = "com.sameerasw.overcast"
# Hash parameters must match EarlyOrders.kt.
SALT = b"overcast-early-orders"
ITERATIONS = 200_000
KEY_BYTES = 16
ORDER = re.compile(r"GPA\.\d{4}-\d{4}-\d{4}-\d{5}")
COLUMNS = {
    "order": ("order number",),
    "status": ("financial status",),
    "package": ("package id", "product id"),
    "type": ("product type",),
}


def tables(path):
    if path.suffix.lower() == ".zip":
        with zipfile.ZipFile(path) as archive:
            for name in archive.namelist():
                if name.lower().endswith(".csv"):
                    yield f"{path.name}/{name}", decode(archive.read(name))
    else:
        yield path.name, decode(path.read_bytes())


def decode(data):
    return data.decode("utf-16" if data[:2] in (b"\xff\xfe", b"\xfe\xff") else "utf-8-sig")


def read(name, text):
    reader = csv.DictReader(io.StringIO(text))
    headers = {(h or "").strip().lower(): h for h in reader.fieldnames or []}
    found = {key: next((headers[n] for n in names if n in headers), None) for key, names in COLUMNS.items()}
    missing = [COLUMNS[key][0] for key, header in found.items() if header is None]
    if missing:
        raise ValueError(f"{name}: no column for {', '.join(missing)}; found {', '.join(headers)}")
    for row in reader:
        yield {key: (row[header] or "").strip() for key, header in found.items()}


def hashed(order):
    digits = re.sub(r"\D", "", order).encode()
    return hashlib.pbkdf2_hmac("sha256", digits, SALT, ITERATIONS, KEY_BYTES).hex()


def main(paths):
    charged, refunded = set(), set()
    for path in paths:
        for name, text in tables(Path(path)):
            for row in read(name, text):
                if row["package"] != PACKAGE or re.sub(r"[^a-z]", "", row["type"].lower()) != "paidapp":
                    continue
                if not ORDER.fullmatch(row["order"]):
                    raise ValueError(f"{name}: unexpected order number format")
                status = row["status"].lower()
                if status in ("charged", "partial refund"):
                    charged.add(row["order"])
                elif "refund" in status:
                    refunded.add(row["order"])
                else:
                    raise ValueError(f"{name}: unexpected financial status {row['status']!r}")
    orders = charged - refunded
    if not orders:
        raise ValueError("no paid app orders found")
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text("\n".join(sorted(map(hashed, orders))) + "\n")
    print(f"{len(orders)} orders written, {len(charged & refunded)} refunded orders left out")


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    try:
        main(sys.argv[1:])
    except (OSError, ValueError, zipfile.BadZipFile) as error:
        sys.exit(f"error: {error}")
