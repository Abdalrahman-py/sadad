"""Tests for tools/icon.py. Run: python3 -m unittest tools/test_icon.py"""

import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import icon  # noqa: E402

BASE = (
    "https://raw.githubusercontent.com/google/material-design-icons/"
    "10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7/symbols/android"
)


class IconTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.drawables = os.path.join(tmp.name, "drawable")
        os.mkdir(self.drawables)
        self.manifest = os.path.join(tmp.name, "icons.tsv")
        self.fetched = []

    def fetch(self, url):
        self.fetched.append(url)
        return b"<vector>\xe2\x80\x8bofficial</vector>\n"

    def add(self, *args):
        icon.add(*args, drawables=self.drawables, manifest=self.manifest, fetch=self.fetch)

    def test_outline_url_and_unchanged_bytes_under_the_drawable_name(self):
        self.add("ic_home", "home", 0)
        self.assertEqual(self.fetched, [f"{BASE}/home/materialsymbolsrounded/home_24px.xml"])
        with open(os.path.join(self.drawables, "ic_home.xml"), "rb") as f:
            self.assertEqual(f.read(), b"<vector>\xe2\x80\x8bofficial</vector>\n")

    def test_filled_url(self):
        self.add("ic_home_fill", "home", 1)
        self.assertEqual(
            self.fetched, [f"{BASE}/home/materialsymbolsrounded/home_fill1_24px.xml"]
        )

    def test_each_icon_appends_one_manifest_row(self):
        self.add("ic_home", "home", 0)
        self.add("ic_home_fill", "home", 1)
        with open(self.manifest) as f:
            rows = f.read().splitlines()
        self.assertEqual(
            rows,
            [
                "drawable\tsymbol\tfill\turl",
                f"ic_home\thome\t0\t{BASE}/home/materialsymbolsrounded/home_24px.xml",
                f"ic_home_fill\thome\t1\t{BASE}/home/materialsymbolsrounded/home_fill1_24px.xml",
            ],
        )

    def test_refetching_an_icon_replaces_its_row(self):
        self.add("ic_more", "more_vert", 0)
        self.add("ic_more", "more_horiz", 0)
        with open(self.manifest) as f:
            rows = f.read().splitlines()
        self.assertEqual(len(rows), 2)
        self.assertIn("\tmore_horiz\t", rows[1])


if __name__ == "__main__":
    unittest.main()
