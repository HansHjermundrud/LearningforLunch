"""Multi-visit Fabric bridge regression. Only the remote model is simulated."""
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from uuid import uuid4

from worker.bridge import Opportunity, process

BANK = Path(__file__).resolve().parents[1] / "minecraft/src/main/resources/assets/vecino/words.json"
LESSONS = [
    ("log", "wood", "madera", "Uso madera para construir."),
    ("torch", "torch", "antorcha", "Uso una antorcha para ver."),
    ("bread", "bread", "pan", "Como pan cuando tengo hambre."),
]


class Model:
    submitted = True
    timeout = False
    status = "live"

    def request(self, fields, instruction, data, deadline):
        if self.timeout:
            self.status = "timeout"
            return None
        self.status = "live"
        if "prompt" in fields:
            task = {"name": "say", "request": "ask for", "explain": "explain the use of"}[data["mode"]]
            return dict(target=data["target"], mode=data["mode"], reason="action",
                        prompt=f"How would you {task} {data['objective']} in Spanish?",
                        hint="Think about your last action.")
        return dict(verdict="pass", assistance="none", misconception="none",
                    feedback="Nice work!")


class ExtendedSession(unittest.TestCase):
    def test_reconnect_retry_and_spaced_review(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        root = Path(directory.name)
        profile = str(uuid4())
        model = Model()

        def turn(action, **kwargs):
            req = dict(v=1, profile=profile, session=session, id=str(uuid4()),
                       live=True, assessment=True, difficulty="gentle", action=action, **kwargs)
            with patch.dict(os.environ, LEARN_NOW=f"2026-04-{day:02}T12:00:00Z"):
                reply = process(req, root, BANK, model, "fake", {}, Opportunity())
            self.assertEqual(reply["id"], req["id"])
            self.assertTrue(reply["ok"])
            return reply

        def same_question(q, restored):
            for field in ("pending", "rev", "word", "mode", "question"):
                self.assertEqual(q[field], restored[field])

        count = 0
        levels, skills = set(), set()
        for day in (1, 1, 1, 1, 4, 10, 21):
            session = str(uuid4())
            snapshot = turn("sync")
            self.assertEqual(snapshot["progress"]["attempts"], count)
            self.assertEqual(snapshot["progress"]["visit"], 0)
            if day > 1:
                self.assertIn("wood", snapshot["due"])
                self.assertIn("wood", snapshot["priorityWords"])
            for fact, word, noun, sentence in LESSONS:
                model.timeout = count == 1
                q = turn("opportunity", fact=fact)
                if not q["pending"]:
                    # Fully learned words wait for a due date unless explicitly requested.
                    self.assertEqual((day, word, count), (1, "bread", 11))
                    q = turn("opportunity", fact="practice", word=word)
                self.assertTrue(q["pending"], (day, word, count))
                self.assertEqual(q["live"], not model.timeout)
                model.timeout = False
                self.assertEqual(q["word"], word)
                self.assertIn(word, q["question"])
                skills.add(q["mode"])
                levels.add(q["teachingLevel"])
                same_question(q, turn("opportunity", fact="stone"))
                response = {"name": noun, "request": "Me das " + noun, "explain": sentence}[q["mode"]]
                answer = dict(pending=q["pending"], rev=q["rev"], answer=response)
                if count in (2, 7, 14):
                    model.timeout = True
                    failed = turn("answer", **answer)
                    self.assertTrue(failed["clarify"])
                    same_question(q, failed)
                    model.timeout = False
                    session = str(uuid4())
                    model = Model()
                    same_question(q, turn("sync"))
                result = turn("answer", **answer)
                count += 1
                self.assertTrue(result["independent"])
                self.assertEqual(result["result"], "pass")
                self.assertFalse(result["pending"])
                self.assertEqual(result["progress"]["independent"], count)
                replay = turn("answer", **answer)
                self.assertEqual(replay["rev"], result["rev"])
                self.assertEqual(replay["progress"], result["progress"])
        self.assertEqual(skills, {"name", "request", "explain"})
        self.assertEqual(levels, {"gentle", "steady", "challenge"})
        self.assertEqual(turn("sync")["progress"]["attempts"], 21)

