"""Validate lesson references and shipped village assets without a game runtime."""
import json
from pathlib import Path
import struct
import unittest
import zlib

RES = Path(__file__).resolve().parents[2] / "minecraft/src/main/resources"
ASSETS = RES / "assets/vecino"


def read(path):
    return json.loads(path.read_text("utf-8"))


class VillageContent(unittest.TestCase):
    def setUp(self):
        rows = read(ASSETS / "words.json")
        self.words = {row["id"]: row for row in rows}
        self.assertEqual(len(self.words), len(rows))

    def test_bank(self):
        self.assertTrue(200 <= len(self.words) <= 300)
        vocabulary = {}
        items = set()
        for key, row in self.words.items():
            self.assertRegex(key, r"^[a-zA-Z][a-zA-Z0-9_-]{0,31}$")
            self.assertIn(row["es"], row["example"].casefold())
            self.assertTrue(row["en"].strip())
            for form in [row["es"], *row["aliases"]]:
                self.assertTrue(form.strip())
                self.assertNotIn(form.casefold(), vocabulary, form)
                vocabulary[form.casefold()] = key
            if "item" in row:
                self.assertNotIn(row["item"], items)
                items.add(row["item"])
        self.assertGreaterEqual(sum(item.startswith("minecraft:") for item in items), 30)
        recipes = list((RES / "data/vecino/recipe").glob("*.json"))
        self.assertEqual({read(f)["result"]["id"] for f in recipes},
                         {item for item in items if item.startswith("vecino:")})
        translations = read(ASSETS / "lang/es_es.json")
        for row in self.words.values():
            if row.get("item", "").startswith("vecino:"):
                suffix = f"vecino.{row['id']}"
                label = translations.get("item." + suffix, translations.get("block." + suffix))
                self.assertEqual(label.casefold(), row["es"])

    def test_residents(self):
        cast = read(ASSETS / "cast.json")
        self.assertEqual(len({c["id"] for c in cast}), len(cast))
        self.assertTrue(8 <= len(cast) <= 12)
        self.assertEqual((cast[0]["id"], cast[0]["word"], cast[0]["count"]),
                         ("mine_ines_01", "torch", 1))
        variants = read(ASSETS / "visitors.json")
        self.assertGreaterEqual(len(variants), 2)
        cast.extend(variants)
        for key in ("id", "name", "story", "seed"):
            self.assertEqual(len({c[key] for c in cast}), len(cast))
        images = set()
        for c in cast:
            self.assertEqual(c["version"], 1)
            self.assertGreater(c["seed"], 0)
            for field in ("name job region appearance food likes dislikes goal routine style "
                          "relationships actions en es thanks thanksEs joke story").split():
                self.assertTrue(c[field].strip())
            self.assertRegex(c["color"], r"^#[0-9a-f]{6}$")
            self.assertTrue(0 < c["count"] <= 64)
            self.assertTrue(self.words[c["word"]]["item"].startswith("minecraft:"))
            image = (ASSETS / "textures/locals" / (c["id"] + ".png")).read_bytes()
            self.assertEqual(image[:8], b"\x89PNG\r\n\x1a\n")
            self.assertEqual(struct.unpack(">II", image[16:24]), (32, 32))
            self.assertNotIn(image, images)
            images.add(image)

    def test_villager_skins(self):
        sheets = read(ASSETS / "cast.json") + read(ASSETS / "visitors.json")
        folder = ASSETS / "textures/entity/locals"
        self.assertEqual({p.stem for p in folder.glob("*.png")}, {s["id"] for s in sheets})
        faces = set()
        for sheet in sheets:
            png = (folder / (sheet["id"] + ".png")).read_bytes()
            self.assertEqual(png[:8], b"\x89PNG\r\n\x1a\n")
            self.assertEqual(struct.unpack(">IIBB", png[16:26]), (64, 64, 8, 6))
            self.assertEqual(png[37:41], b"IDAT")
            pixels = zlib.decompress(png[41:41 + int.from_bytes(png[33:37], "big")])
            self.assertEqual(len(pixels), 64 * 257)
            self.assertFalse(any(pixels[::257]))
            # Head, nose, boots, body, coat and crossed arms must all be opaque.
            for x, y, w, h in ((0, 8, 32, 10), (8, 0, 16, 8), (24, 0, 8, 6),
                               (0, 22, 16, 16), (16, 20, 28, 18), (0, 38, 28, 26),
                               (44, 22, 16, 12), (40, 38, 24, 8)):
                for row in range(y, y + h):
                    start = row * 257 + x * 4 + 4
                    self.assertEqual(pixels[start:start + w * 4:4], b"\xff" * w, sheet["id"])
            face = b"".join(pixels[r*257 + 33:r*257 + 65] for r in range(8, 18))
            self.assertNotIn(face, faces)
            faces.add(face)


if __name__ == "__main__":
    unittest.main()
