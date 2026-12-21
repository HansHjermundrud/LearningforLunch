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
                                              aliases=["la antorcha"], example="Trae una antorcha.")]))
        self.req = dict(v=1, profile=str(uuid4()), session=str(uuid4()), word="torch")
        self.date = "2026-04-12"

    def call(self, action, **kw):
        with patch.dict(os.environ, LEARN_NOW=self.date + "T12:00:00Z"):
            return run(dict(self.req, id=str(uuid4()), action=action, **kw), self.root, self.bank)

    def test_preview_counts_as_help(self):
        question = self.call("ask", exposed=True)
        result = self.call("answer", pending=question["pending"], rev=question["rev"], answer="antorcha")
        self.assertEqual(result["quality"], 2)
        self.assertFalse(result["independent"])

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
