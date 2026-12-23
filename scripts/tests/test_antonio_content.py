"""Check client metadata, Antonio's vocabulary, and action bindings without launching Minecraft."""
import ast
import json
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[2]
MAIN = ROOT / "minecraft/src/main"
RES = MAIN / "resources"
JAVA = MAIN / "java/es/vecino"
ASSETS = RES / "assets/vecino"


def read(path):
    return json.loads(path.read_text("utf-8"))


class AntonioContent(unittest.TestCase):
    def test_bank(self):
        rows = read(ASSETS / "words.json")
        self.assertEqual(len(rows), 220)
        self.assertEqual(len({w["id"] for w in rows}), len(rows))
        vocabulary = {}
        items = set()
        for row in rows:
            key = row["id"]
            self.assertRegex(key, r"^[a-zA-Z][a-zA-Z0-9_-]{0,31}$")
            self.assertIn(row["es"], row["example"].casefold())
            self.assertTrue(row["en"].strip())
            self.assertTrue(row["englishExample"].strip())
            for form in [row["es"], *row["aliases"]]:
                self.assertTrue(form.strip())
                self.assertNotIn(form.casefold(), vocabulary, form)
                vocabulary[form.casefold()] = key
            if "item" in row:
                self.assertRegex(row["item"], r"^minecraft:[a-z0-9_]+$")
                self.assertNotIn(row["item"], items)
                items.add(row["item"])
        self.assertGreaterEqual(len(items), 30)

    def test_lesson_targets(self):
        words = {w["id"]: w for w in read(ASSETS / "words.json")}
        source = (JAVA / "Antonio.java").read_text("utf-8")
        lines = re.findall(r'new Line\(\s*"(\w+)",\s*"(\w+)",\s*"([^"]+)"', source)
        module = ast.parse((ROOT / "worker/worker.py").read_text("utf-8"))
        facts = next(ast.literal_eval(node.value) for node in module.body
                     if isinstance(node, ast.Assign) and getattr(node.targets[0], "id", "") == "FACTS")
        self.assertEqual({fact: word for fact, word, _ in lines}, facts)
        self.assertEqual(set(facts), {"log", "torch", "chest", "bread", "stone"})
        for _, key, phrase in lines:
            self.assertIn(words[key]["es"], phrase.casefold())

    def test_controls(self):
        source = (JAVA / "VecinoClient.java").read_text("utf-8")
        bindings = set(re.findall(r'bind\(\s*"([a-z]+)"', source))
        self.assertTrue({"phrases", "answer", "quiet"} <= bindings)
        keys = {"category.vecino"} | {"key.vecino." + name for name in bindings}
        for locale in ("en_us", "es_es"):
            labels = read(ASSETS / "lang" / (locale + ".json"))
            self.assertEqual(set(labels), keys)
            self.assertTrue(all(value.strip() for value in labels.values()))

    def test_client_only(self):
        manifest = read(RES / "fabric.mod.json")
        self.assertEqual(manifest["environment"], "client")
        self.assertEqual(manifest["entrypoints"], {"client": ["es.vecino.VecinoClient"]})
        for group in manifest["entrypoints"].values():
            for name in group:
                self.assertTrue((MAIN / "java" / (name.replace(".", "/") + ".java")).is_file(), name)
        mixins = read(RES / "vecino.mixins.json")
        self.assertFalse(mixins.get("server") or mixins.get("mixins"))
        self.assertEqual(set(mixins["client"]), {f.stem for f in (JAVA / "mixin").glob("*.java")})
        self.assertEqual({f.relative_to(RES).as_posix() for f in RES.rglob("*") if f.is_file()},
                         {"fabric.mod.json", "vecino.mixins.json", "assets/vecino/words.json",
                          "assets/vecino/lang/en_us.json", "assets/vecino/lang/es_es.json"})
        for file in JAVA.rglob("*.java"):
            text = file.read_text("utf-8")
            self.assertNotRegex(text, r"VillagerEntity|TradeOffer|Registry\.register\(|"
                                      r"\b(?:Village|Journal|Foods|LocalSkins)\b|vecino-v1\.json|"
                                      r"\.spawnEntity\(|\.setBlockState\(|\.getInventory\(\)\.markDirty\(")


if __name__ == "__main__":
    unittest.main()
