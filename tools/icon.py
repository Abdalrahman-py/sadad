#!/usr/bin/env python3
"""Fetch one official Material Symbols Rounded icon into the app, unchanged, and record it.

Usage: python3 tools/icon.py <drawable-name> <symbol-name> [--fill 1]
Writes app/src/main/res/drawable/<drawable-name>.xml byte for byte and sets its row in
tools/icons.tsv. Never edit the fetched file: fetch another symbol instead.
"""

import argparse
import os
import urllib.request

# Pinned so a manifest URL keeps serving the exact bytes committed here.
BASE = (
    "https://raw.githubusercontent.com/google/material-design-icons/"
    "10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7/symbols/android"
)
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DRAWABLES = os.path.join(ROOT, "app/src/main/res/drawable")
MANIFEST = os.path.join(ROOT, "tools/icons.tsv")
HEADER = "drawable\tsymbol\tfill\turl"


def url(symbol, fill):
    suffix = "_fill1" if fill else ""
    return f"{BASE}/{symbol}/materialsymbolsrounded/{symbol}{suffix}_24px.xml"


def download(address):
    with urllib.request.urlopen(address, timeout=30) as response:
        return response.read()


def add(drawable, symbol, fill, drawables=DRAWABLES, manifest=MANIFEST, fetch=download):
    address = url(symbol, fill)
    data = fetch(address)
    with open(os.path.join(drawables, f"{drawable}.xml"), "wb") as f:
        f.write(data)
    rows = []
    if os.path.exists(manifest):
        with open(manifest) as f:
            rows = [r for r in f.read().splitlines()[1:] if r.split("\t")[0] != drawable]
    rows.append(f"{drawable}\t{symbol}\t{fill}\t{address}")
    with open(manifest, "w") as f:
        f.write("\n".join([HEADER, *sorted(rows)]) + "\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("drawable")
    parser.add_argument("symbol")
    parser.add_argument("--fill", type=int, choices=[0, 1], default=0)
    args = parser.parse_args()
    add(args.drawable, args.symbol, args.fill)


if __name__ == "__main__":
    main()
