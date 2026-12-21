"""Process-level tests for the terminal tutor. These test the engine, not live grading."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest


LESSON = "In 4/4 a quarter note lasts one beat. Join two quarters for a half note."
QUESTION = "In 4/4, how long does a half note last? Explain."
RESPONSE = "Dos pulsos, porque equivale a dos negras."
FEEDBACK = "Sí, two quarter notes take two beats."
KEY = "RUBRIC_ONLY: two beats because two quarters make a half"
CHECK = {
    "id": "duration", "type": "short", "role": "normal", "review": True,
    "load_bearing": True,
    "hints": ["Count quarter notes.", "Clap once per quarter.", "Try two claps."],
    "variants": [
        {"id": "note", "question": QUESTION, "answer": KEY, "required": ["two beats"]},
        {"id": "rest", "question": "How many beats of silence for a half rest in 4/4?",
         "answer": KEY, "required": ["two beats"]},
    ],
}
PASS = {"result": "pass", "quality": 5, "note": FEEDBACK}


class TutorCLI(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name) / "Música de Tromsø"
        scripts = self.root / "scripts"
        scripts.mkdir(parents=True)
        for path in Path(__file__).resolve().parents[1].glob("*.py"):
            shutil.copyfile(path, scripts / path.name)
        self.decoy = Path(temp.name) / "other"
        self.decoy.mkdir()
        self.config = self.root / "learn.config.json"
        self.config.write_text(json.dumps(dict(notesDir="my notes", stateDir="state",
                                               exercisesDir="exercises", reviewsDir="reviews")), "utf-8")
        self.day = 1

    def cli(self, *args, data=None, ok=True):
        env = {k: v for k, v in os.environ.items()
               if k.upper() in {"SYSTEMROOT", "WINDIR", "PATH", "PATHEXT", "COMSPEC"}}
        env.update(CLAUDE_PROJECT_DIR=str(self.decoy), HOME=str(self.root),
                   USERPROFILE=str(self.root), LEARN_NOW=f"2026-04-{self.day:02}T12:00:00Z",
                   OPENAI_API_KEY="dummy-private-value")
        p = subprocess.run([sys.executable, "-B", "-X", "utf8", "scripts/tutor.py", *map(str, args)],
                           input="" if data is None else json.dumps(data, ensure_ascii=False),
                           cwd=self.root, env=env, capture_output=True, encoding="utf-8", timeout=25)
        self.assertFalse(list(self.decoy.iterdir()), "Inherited root received lesson files")
        if ok is not None:
            self.assertEqual(p.returncode == 0, ok, (args, p.stdout, p.stderr))
        return p.stdout

    def status(self):
        output = self.cli("status")
        for sensitive in (KEY, "dummy-private-value"):
            self.assertNotIn(sensitive, output)
        return json.loads(output)

    def change(self, *args, **kwargs):
        return self.cli(self.status()["rev"], *args, **kwargs)

    def read(self, name):
        return json.loads((self.root / "state" / (name + ".json")).read_text("utf-8"))

    def topic(self):
        return self.read("state")["topics"]["rhythm"]

    def card(self):
        card, = self.read("deck")["cards"]
        return card

    def notes(self):
        return "\n".join(p.read_text("utf-8") for p in (self.root / "my notes").rglob("*.md"))

    def snapshot(self):
        return self.read("state"), self.read("deck"), self.notes()

    def start(self):
        self.change("start", "Música", "--slug", "rhythm")
        self.change("plan-set", data={"nodes": [
            {"id": "beats", "label": "Count beats"},
            {"id": "bars", "label": "Fill a bar", "depends": ["beats"]},
        ]})
        self.change("prep-topic", data={
            "capability": "Count rhythms in common time",
            "chunks": [{"id": "time", "label": "Rhythm", "nodes": ["beats", "bars"]}],
            "exit_criteria": [{"id": "performance", "text": "Fill a measure", "nodes": ["bars"],
                               "checks": [dict(CHECK, id="exit", role="exit", review=False)]}],
        })
        self.change("plan-approve")
        self.change("prep-node", "beats", data={
            "id": "beats", "status": "ready", "objective": "Count a half note",
            "motivation": "Keep time with the band", "outline": [LESSON],
            "misconceptions": [{"id": "bar", "text": "Counts one note as one beat.",
                                "repair": "Compare the duration to quarter notes."}],
            "checks": [CHECK],
        })

    def ask(self):
        self.start()
        self.change("ask", "beats", "--check", "duration", "--variant", "note", "--lesson", LESSON)

    def test_restart_hint_stale_replay_and_private_notes(self):
        (self.root / "unrelated.log").write_text("Engineering-only debug output", "utf-8")
        self.ask()
        original = self.status()
        pending = self.topic()["pending"]
        self.assertIn(pending["id"], json.dumps(original["pending"]))
        self.assertEqual(original, self.status())
        self.change("record", data=PASS, ok=False)
        self.change("ask", "beats", "--replace", ok=False)
        self.change("answer", "  \t ", ok=False)
        self.change("answer", "--file", "unrelated.log", ok=False)
        self.assertEqual(self.status(), original)
        self.change("hint", "--level", "nudge")
        self.assertEqual(self.topic()["pending"]["assistance"], ["nudge"])
        self.assertEqual(self.topic()["pending"]["id"], pending["id"])
        self.cli(original["rev"], "answer", "stale", ok=False)
        self.assertEqual(self.topic()["pending"]["stage"], "awaiting")
        self.change("answer", RESPONSE)
        recorded = self.status()
        self.assertEqual(recorded["pending"]["response"], RESPONSE)
        self.assertEqual(recorded["pending"]["assistance"], ["nudge"])
        self.assertEqual(self.topic()["pending"]["stage"], "recorded")
        self.assertEqual(self.topic()["pending"]["id"], pending["id"])
        self.assertEqual(self.topic()["pending"]["response"], RESPONSE)
        self.assertEqual(recorded, self.status())
        self.change("answer", "Overwrite the learner response", ok=False)
        self.change("record", data=dict(PASS, assistance="none"), ok=False)
        self.change("record", data=dict(PASS, required_met=["two beats"],
                                        required_missed=["two beats"]), ok=False)
        self.change("record", data=dict(PASS, required_met=[], required_missed=[]), ok=False)
        self.assertEqual(recorded, self.status())
        self.cli(recorded["rev"], "record", data=PASS)
        after = self.snapshot()
        self.cli(recorded["rev"], "record", data=PASS, ok=None)
        self.change("record", data=PASS, ok=None)
        self.assertEqual(after, self.snapshot())
        attempt, = self.topic()["attempts"]
        self.assertEqual(attempt["pending"], pending["id"])
        self.assertTrue(attempt["op"])
        self.assertEqual((attempt["quality"], attempt["independent"]), (2, False))
        self.assertEqual(self.topic()["plan"]["nodes"][0]["readiness"], "provisional")
        entry, = self.card()["history"]
        self.assertEqual(entry["attempt"], attempt["id"])
        for text in (QUESTION, LESSON, CHECK["hints"][0], RESPONSE, FEEDBACK):
            self.assertEqual(self.notes().count(text), 1, self.notes())
        for sensitive in (KEY, CHECK["hints"][1], "dummy-private-value", "Engineering-only debug output", "stale"):
            self.assertNotIn(sensitive, self.notes())

    def test_misconception_blocks_even_an_adhoc_dependent(self):
        self.ask()
        self.change("answer", "Each note takes one beat.")
        self.change("record", data={"result": "fail", "quality": 1, "misconception": "One beat per note",
                                     "note": "A note can last more than one beat."})
        self.assertEqual(self.topic()["plan"]["nodes"][0]["readiness"], "needs_repair")
        prompt = dict(type="short", question="How many half notes fill a 4/4 bar?",
                      answer="Two", required=["two"])
        self.change("ask", "bars", "--adhoc", data=prompt, ok=False)
        self.change("ask", "beats", "--adhoc", "--exit", "performance", data=prompt, ok=False)
        self.change("finish", ok=False)
        self.change("ask", "beats", "--kind", "repair", "--adhoc",
                    data=dict(prompt, question="How many beats for two quarters in 4/4?"))
        self.assertEqual(self.topic()["pending"]["node"], "beats")

    def test_cross_topic_due_review_and_regrade(self):
        self.ask()
        self.change("answer", RESPONSE)
        self.change("record", data=PASS)
        card = self.card()
        self.assertEqual(card["due"], "2026-04-02")
        self.change("start", "Colour", "--slug", "colour")
        self.change("review", card["id"], ok=False)
        self.day = 2
        self.assertIn(card["id"], json.dumps(self.status()["due"]))
        self.change("review", "beats", ok=False)
        self.change("review", card["id"])
        self.assertEqual(self.topic()["pending"]["kind"], "review")
        self.assertEqual(self.topic()["pending"]["review_card"], card["id"])
        self.assertEqual(self.status(), self.status())
        self.assertIn("silence", self.status()["pending"]["question"])
        self.change("answer", "Two beats of silence.")
        self.change("record", data=dict(PASS, note="Exactly two beats of rest."))
        self.assertEqual(self.read("state")["active_topic"], "colour")
        self.assertEqual(self.card()["id"], card["id"])
        self.assertEqual(self.card()["due"], "2026-04-08")
        self.day = 8
        self.change("review", card["id"])
        self.change("answer", "Two beats.")
        self.change("record", data={"result": "fail", "quality": 1, "note": "Review the duration."})
        self.assertEqual(self.card()["lapses"], 1)
        self.assertEqual(self.topic()["plan"]["nodes"][0]["retention"], "needs_review")
        self.change("regrade", "4", "--reason", "Two beats met the requirement.")
        self.assertEqual(self.card()["lapses"], 0)
        self.assertEqual(self.card()["history"][-1]["q"], 4)
        self.assertEqual(self.topic()["plan"]["nodes"][0]["retention"], "demonstrated")
        self.assertEqual(self.topic()["plan"]["nodes"][0]["readiness"], "ready")
        self.assertEqual(self.card()["due"], "2026-04-24")
        self.change("srs", "replay", card["id"])
        self.assertEqual(self.card()["due"], "2026-04-24")
        self.assertEqual(len(self.card()["history"]), 3)

    def test_multiple_choice_restores_order(self):
        self.start()
        self.change("ask", "beats", "--check", "count", "--adhoc", data={
            "type": "mcq", "question": "How many beats for a half note in 4/4?",
            "answer": "Two", "options": ["One", "Two", "Three", "Four"], "load_bearing": True,
        })
        question = self.topic()["pending"]
        self.assertTrue(question["params"]["order"])
        displayed = self.status()["pending"]
        self.change("stop", "--summary", "Pause before deciding.")
        self.assertIsNone(self.status()["active_topic"])
        self.change("resume", "rhythm")
        self.assertEqual(displayed, self.status()["pending"])
        self.assertEqual(question, self.topic()["pending"])
        self.change("answer", "Two")
        self.change("record", data=PASS)
        self.assertEqual(self.topic()["plan"]["nodes"][0]["readiness"], "provisional")

    def test_guess_missing_explanation_cannot_prove_mastery(self):
        self.start()
        self.change("ask", "beats", "--check", "guess", "--adhoc", data={
            "type": "short", "question": "In 4/4, how many beats is a half note? Why?",
            "answer": KEY, "required": ["two beats", "two quarters make one half"],
        })
        self.change("answer", "Two? I guessed.")
        self.change("record", data={"result": "partial", "quality": 5, "required_met": ["two beats"],
                                     "note": "The count fits. Explain it using quarter notes."})
        attempt, = self.topic()["attempts"]
        self.assertEqual(attempt["required_missed"], ["two quarters make one half"])
        self.assertLessEqual(attempt["quality"], 2)
        self.assertNotEqual(self.topic()["plan"]["nodes"][0]["readiness"], "ready")

    def test_corrupt_state_is_preserved(self):
        path = self.root / "state/state.json"
        path.parent.mkdir()
        path.write_bytes(b'{"bad":')
        self.cli("status", ok=False)
        self.cli(0, "start", "Test", ok=False)
        self.assertEqual(path.read_bytes(), b'{"bad":')


if __name__ == "__main__":
    unittest.main()
