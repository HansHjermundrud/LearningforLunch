import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from uuid import uuid4

from worker.worker import run, levels


class WorkerTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.bank = self.root / "words.json"
        self.bank.write_text(json.dumps([dict(id="torch", en="torch", es="antorcha",
                                              aliases=["la antorcha", "una antorcha"], example="Trae una antorcha.")]))
        self.req = dict(v=1, profile=str(uuid4()), session=str(uuid4()), word="torch")
        self.date = "2026-04-12"

    def call(self, action, **kw):
        with patch.dict(os.environ, LEARN_NOW=self.date + "T12:00:00Z"):
            return run(dict(self.req, id=str(uuid4()), action=action, **kw), self.root, self.bank)

    def test_preview_counts_as_help(self):
        question = self.call("ask", rev=0, exposed=True)
        result = self.call("answer", pending=question["pending"], rev=question["rev"], answer="antorcha")
        self.assertEqual(result["quality"], 2)
        self.assertFalse(result["independent"])
        with self.assertRaises(ValueError):
            self.call("ask", rev=0)

    def submit(self, q, answer, **kw):
        return self.call("answer", pending=q["pending"], rev=q["rev"], answer=answer, **kw)

    def deck(self):
        state = self.root / self.req["profile"] / "state"
        return json.loads((state / "deck.json").read_text("utf-8"))["cards"]

    def test_upgraded_bank_extends_an_approved_plan_without_losing_progress(self):
        first = self.call("ask")
        passed = self.submit(first, "antorcha")
        prior_cards = self.deck()
        pending = self.call("ask", rev=passed["rev"])
        words = json.loads(self.bank.read_text("utf-8"))
        words.append(dict(id="stone", en="stone", es="piedra", example="Es de piedra."))
        self.bank.write_text(json.dumps(words), "utf-8")
        self.req.update(session=str(uuid4()), word="stone")
        resumed = self.call("opportunity", fact="stone", rev=pending["rev"])
        self.assertEqual(resumed["pending"], pending["pending"])
        self.assertEqual(resumed["rev"], pending["rev"])
        self.assertEqual(self.deck(), prior_cards)
        previous = self.submit(resumed, "antorcha")
        before_upgrade = self.deck()
        new_word = self.call("opportunity", fact="stone", rev=previous["rev"])
        self.assertEqual(new_word["word"], "stone")
        self.assertEqual(self.deck(), before_upgrade)
        result = self.submit(new_word, "piedra")
        self.assertEqual(result["result"], "pass")
        self.assertEqual(result["progress"]["attempts"], 3)
        self.assertEqual(result["progress"]["practiced"], 2)
        again = self.call("ask", rev=result["rev"])
        self.assertEqual(again["word"], "stone")
        self.assertEqual(again["rev"], result["rev"] + 1)

    def test_guided_practice_preserves_schedule_and_replays(self):
        import subprocess
        import sys
        words = json.loads(self.bank.read_text("utf-8"))
        words.append(dict(id="stone", en="stone", es="piedra", example="Es de piedra."))
        self.bank.write_text(json.dumps(words), "utf-8")
        for day in ("01", "02"):
            self.date = "2026-04-" + day
            self.req["session"] = str(uuid4())
            result = self.submit(self.call("ask"), "Necesito una antorcha.")
            self.assertEqual(result["quality"], 5)
        self.assertEqual(result["levels"]["torch"], 2)
        practice = self.call("ask")
        guided = self.submit(practice, "la antorcha", exposed=True)
        self.assertEqual(guided["quality"], 2)
        self.assertEqual(guided["levels"]["torch"], 2)
        self.assertEqual(self.submit(practice, "la antorcha", exposed=True), guided)
        card, = self.deck()
        self.assertEqual((card["due"], card["reps"], card["lapses"]), ("2026-04-08", 2, 0))
        self.assertEqual([h["q"] for h in card["history"]], [5, 5, 2])
        self.assertTrue(card["history"][-1]["guided_practice"])
        profile = self.root / self.req["profile"]
        subprocess.run([sys.executable, "-B", "-X", "utf8", "scripts/srs.py", "replay", card["id"]],
                       env=dict(os.environ, CLAUDE_PROJECT_DIR=str(profile), LEARN_NOW="2026-04-02T12:00:00Z"),
                       cwd=profile, capture_output=True, timeout=20, check=True)
        self.assertEqual(self.deck()[0]["due"], "2026-04-08")
        self.submit(self.call("ask"), "piedra")
        self.assertEqual((self.deck()[0]["lapses"], self.deck()[0]["due"]), (1, "2026-04-03"))

    def use_words(self):
        self.bank.write_text(json.dumps([
            dict(id="wood", en="wood", es="madera", aliases=["la madera"], example="Corta madera."),
            dict(id="stone", en="stone", es="piedra", aliases=["la piedra"], example="Es de piedra."),
        ]), encoding="utf-8")

    def test_opportunity_repair_transfer_and_privacy(self):
        self.use_words()
        sync = self.call("sync")
        req = dict(fact="log", live=True, rev=sync["rev"])
        with patch("worker.worker.generate", return_value=None) as model:
            first = self.call("opportunity", **req)
            self.assertFalse(first["live"])
            self.assertNotIn("madera", str(first))
            self.assertEqual(first, self.call("opportunity", **req))
            self.assertEqual(model.call_count, 1)
        with patch("worker.worker.assess") as assessor:
            retry = self.submit(first, "I meant that one")
            self.assertTrue(retry["clarify"])
            self.assertEqual(retry["pending"], first["pending"])
            self.assertFalse(self.deck())
            assessor.assert_not_called()
        miss = self.submit(first, "piedra")
        self.assertIn("Piedra is stone", miss["message"])
        self.assertIn("Madera is wood", miss["message"])
        with patch("worker.worker.generate", return_value=dict(
                prompt="A carpenter wants wood. What is the Spanish word?", hint="Think of planks.")) as model:
            with self.assertRaises(ValueError):
                self.call("opportunity", **req)
            repair = self.call("opportunity", fact="log", live=True, rev=miss["rev"])
            model.assert_called_once()
            self.assertEqual(model.call_args.args[5], ["fail"])
            self.assertNotIn(self.req["profile"], str(model.call_args))
            self.assertEqual(self.call("sync"), repair)
            self.assertNotEqual(first["question"], repair["question"])
        self.submit(repair, "madera")
        transfer = self.call("opportunity", fact="log")
        self.assertEqual(transfer["mode"], "request")
        self.assertTrue(self.submit(transfer, "madera")["clarify"])
        passed = self.submit(transfer, "¿Me das la madera, por favor?")
        self.assertEqual(passed["result"], "pass")
        self.assertEqual({c["check"] for c in self.deck()}, {"wood/name", "wood/request"})

    def test_opt_in_assessment_and_stale_pending(self):
        self.use_words()
        q = self.call("opportunity", fact="log")
        with patch("worker.worker.assess", side_effect=[None, "pass"]) as model:
            self.assertTrue(self.submit(q, "Quisiera más madera", live=True, assessment=True)["clarify"])
            self.assertTrue(self.submit(q, "Quisiera más madera", live=True, assessment=True)["live"])
            self.assertEqual(model.call_count, 2)
        self.assertEqual(len(self.deck()[0]["history"]), 1)

    def test_offline_repair_after_confusion(self):
        self.use_words()
        first = self.call("opportunity", fact="log")
        self.submit(first, "piedra")
        repair = self.call("opportunity", fact="log")
        self.assertIn("tree", repair["question"])
        self.assertNotIn("madera", str(repair))
        self.assertEqual(self.submit(repair, "Necesito madera.")["result"], "pass")
        self.assertEqual(len(self.deck()[0]["history"]), 2)

    def test_assisted_retry_due_isolation(self):
        ask = self.call("ask")
        self.assertNotIn("antorcha", json.dumps(ask))
        self.assertEqual(self.call("sync"), ask)
        p = ask["pending"]
        hint = self.call("hint", pending=p, rev=ask["rev"])
        self.assertIn("an...", hint["message"])
        self.assertEqual(hint, self.call("hint", pending=p, rev=hint["rev"]))
        with self.assertRaises(ValueError):
            self.call("answer", pending=p, rev=ask["rev"], answer="antorcha")
        payload = dict(pending=p, rev=hint["rev"], answer="La Antorcha!")
        result = self.call("answer", **payload)
        self.assertEqual(result["quality"], 2)
        self.assertFalse(result["independent"])
        self.assertEqual(result["levels"], {"torch": 1})
        self.assertEqual(result, self.call("answer", **payload))
        self.date = "2026-04-14"
        self.assertEqual(self.call("sync")["due"], ["torch"])
        next_ask = self.call("ask")
        miss = self.call("unknown", pending=next_ask["pending"], rev=next_ask["rev"])
        self.assertEqual(miss["quality"], 0)
        self.assertEqual(miss["result"], "unknown")
        self.assertFalse(self.call("sync", profile=str(uuid4()))["levels"])

    def test_sessions(self):
        history = []

        def grade(session, result="pass", kind="review"):
            history.append(dict(node="torch", result=result, kind=kind, note=session, independent=True))
            return levels(history, 2)["torch"]

        self.assertEqual(grade("a"), 1)
        self.assertEqual(grade("a"), 1)
        self.assertEqual(grade("b", kind="practice"), 1)
        self.assertEqual(grade("c"), 2)
        self.assertEqual(grade("d", "fail"), 2)
        self.assertEqual(grade("d", "fail"), 2)
        self.assertEqual(grade("e"), 2)
        self.assertEqual(grade("f", "unknown"), 2)
        self.assertEqual(grade("g", "fail"), 1)
        self.assertEqual(grade("h"), 2)

    def test_invalid_requests(self):
        for req in (dict(profile="../"), dict(v=2), dict(deadline=0)):
            with self.assertRaises(ValueError):
                self.call("sync", **req)

    def test_recovery_and_unsafe_journal(self):
        pending = self.call("ask")
        state = self.root.resolve() / self.req["profile"] / "state"
        journal = state / ".journal.json"
        writes = {str(state / name): json.loads((state / name).read_text("utf-8"))
                  for name in ("deck.json", "state.json")}
        journal.write_text(json.dumps(dict(writes=writes)), "utf-8")
        (state / "state.json").write_bytes(b"{")
        self.assertEqual(self.call("sync"), pending)
        self.assertFalse(journal.exists())
        writes[str(self.bank)] = {}
        before = self.bank.read_bytes()
        journal.write_text(json.dumps(dict(writes=writes)), "utf-8")
        with self.assertRaises(ValueError):
            self.call("sync")
        self.assertTrue(journal.exists())
        self.assertEqual(before, self.bank.read_bytes())

    def test_accent_retry_and_short_hint(self):
        self.bank.write_text(json.dumps([dict(id="yes", en="yes", es="sí", example="Sí, gracias.")]))
        q = self.call("ask", word="yes")
        args = dict(pending=q["pending"], rev=q["rev"])
        retry = self.call("answer", answer="si", **args)
        self.assertEqual(retry["pending"], q["pending"])
        self.assertFalse(retry["levels"])
        self.assertNotIn("sí", self.call("hint", **args)["message"])
