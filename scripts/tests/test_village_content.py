"""Validate lesson references and shipped village assets without a game runtime."""
import json
from pathlib import Path
import struct
import unittest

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


if __name__ == "__main__":
    unittest.main()
