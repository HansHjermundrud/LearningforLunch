"""Evidence-based placement, with generated data and an isolated LFL playthrough."""
from pathlib import Path
import tempfile
import unittest
from unittest.mock import Mock
from uuid import uuid4

from worker.bridge import chat
from worker import codex_tutor
from worker.worker import Lesson, run, teaching_profile, priority_words


BANK = Path(__file__).resolve().parents[1] / "minecraft/src/main/resources/assets/vecino/words.json"


def attempt(word, visit, skill="name", independent=True):
    return dict(node=word, note=visit, check=skill, independent=independent, result="pass", quality=5)


class TeachingLevelTests(unittest.TestCase):
    def test_level_needs_independent_breadth_and_transfer(self):
        history = [attempt(w, "first") for w in ("wood", "stone", "torch", "bread", "apple")]
        self.assertEqual(teaching_profile(history, "gentle")[0], "gentle")
        history.extend([attempt("apple", "first")] * 20)
        self.assertEqual(teaching_profile(history, "gentle")[1]["retrievals"], 5)
        history.append(attempt("apple", "second"))
        self.assertEqual(teaching_profile(history, "gentle")[0], "steady")
        history.extend(attempt(w, "second", "request") for w in ("wood", "torch"))
        self.assertEqual(teaching_profile(history, "gentle")[0], "challenge")
        history.extend(attempt("wood", str(i), independent=False) for i in range(8))
        self.assertEqual(teaching_profile(history, "challenge")[0], "gentle")

    def test_review_then_repair_then_transfer(self):
        history = [attempt("apple", "visit"), attempt("stone", "visit", independent=False),
                   attempt("wood", "visit"), attempt("torch", "visit", independent=False)]
        self.assertEqual(priority_words(history, [dict(node="apple"), dict(node="bread")], "steady"),
                         ["apple", "bread", "torch", "stone", "wood"])

    def test_live_turns_distinguish_recent_help_from_independent_transfer(self):
        for independent, cue in ((False, "indirect clue"), (True, "test transfer")):
            lesson = Lesson.__new__(Lesson)
            lesson.attempts = [attempt(w, "first", "request", independent)
                               for w in ("wood", "torch", "bread")]
            lesson.due, lesson.words, lesson.session = [], {"wood", "torch", "bread"}, "second"
            lesson.starting, lesson.bilingual = "steady", False
            lesson.difficulty, lesson.evidence = teaching_profile(lesson.attempts, lesson.starting)
            state = lesson.learner_state("torch", False)
            model = Mock(side_effect=[dict(prompt="What is torch in Spanish?", hint="Think of light."),
                                      dict(verdict="pass", feedback="Bien.")])
            q = codex_tutor.generate("torch", "torch", "activity", "name", "steady", [],
                                     ["antorcha"], 0, transport=model, state=state)
            codex_tutor.evaluate("torch", "name", q["prompt"], "antorcha", 0, transport=model, state=state)
            self.assertEqual(model.call_count, 2)
            for call in model.call_args_list:
                self.assertIn("Choose scaffolding afresh", call.args[1])
                self.assertIn(cue, call.args[1])
                profile = call.args[2]["state"]
                self.assertEqual(profile["evidence"]["productionWords"], 3 if independent else 0)
                self.assertEqual(profile["history"][0]["independent"], independent)

    def test_profile_survives_new_visit_and_still_gives_english(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            base = dict(v=1, profile=str(uuid4()), difficulty="gentle", session=str(uuid4()))

            def turn(action, transport=None, **kwargs):
                req = dict(base, action=action, id=str(uuid4()), live=bool(transport),
                           assessment=bool(transport), **kwargs)
                return run(req, root, BANK, transport=transport)

            for key, answer in [("apple", "manzana"), ("bread", "pan"), ("torch", "antorcha"),
                                ("wood", "madera"), ("stone", "piedra")]:
                if key == "wood":
                    base["session"] = str(uuid4())
                q = turn("opportunity", fact="activity", word=key)
                self.assertIn("Spanish", q["question"])
                self.assertNotRegex(q["question"], rf"(?i)\b{answer}\b")
                result = turn("answer", pending=q["pending"], rev=q["rev"], answer=answer)
                self.assertIn(key, result["message"])
                self.assertTrue(result["independent"])
            self.assertEqual(result["teachingLevel"], "steady")
            base["session"] = str(uuid4())
            restored = turn("sync")
            self.assertEqual(restored["teachingLevel"], "steady")
            self.assertEqual(restored["priorityWords"], result["priorityWords"])
            calls = []

            def model(fields, instruction, data, deadline):
                calls.append(data)
                if "prompt" in fields:
                    return dict(prompt="How do you say carrot in Spanish?", hint="Think of a vegetable.")
                return dict(verdict="pass", misconception="none", feedback="¡Muy bien!")

            q = turn("opportunity", model, fact="activity", word="carrot")
            reply = turn("answer", model, pending=q["pending"], rev=q["rev"], answer="zanahoria")
            self.assertEqual(len(calls), 2)
            self.assertEqual(calls[0]["action"], "activity")
            for payload in calls:
                self.assertEqual(payload["state"]["difficulty"], "steady")
                self.assertEqual(payload["state"]["evidence"]["successfulVisits"], 2)
                self.assertTrue(payload["state"]["bilingual"])
                self.assertNotIn(base["profile"], str(payload))
            self.assertIn("Nice work", reply["message"])

    def test_beginner_chat_requires_translation(self):
        snapshot = dict(pending="", levels={}, due=[], teachingLevel="steady")
        req = dict(answer="Hola", deadline=9999999999999, live=True, assessment=True, difficulty="gentle")
        send = Mock(return_value=dict(message="¡Hola!"))
        self.assertFalse(chat(req, snapshot, send)["live"])
        send.return_value = dict(message="¡Hola! · Hello!")
        self.assertEqual(chat(req, snapshot, send)["message"], "¡Hola! · Hello!")
