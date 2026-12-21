"""Simulated Codex turns against the real disposable LFL engine and SRS files."""
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from uuid import uuid4

from worker.worker import run


class LearningLoopTests(unittest.TestCase):
    def setUp(self):
        workspace = tempfile.TemporaryDirectory()
        self.addCleanup(workspace.cleanup)
        self.root = Path(workspace.name)
        self.bank = self.root / "words.json"
        self.bank.write_text(json.dumps([
            dict(id="torch", en="torch", es="antorcha", aliases=["una antorcha"],
                 example="Trae una antorcha."),
            dict(id="stone", en="stone", es="piedra", example="Es de piedra."),
        ]), encoding="utf-8")
        self.profile = str(uuid4())
        self.session = str(uuid4())
        self.date = "2026-04-12"
        self.calls = []
        self.verdict = "pass"
        self.assistance = "none"

    def model(self, fields, instruction, context, deadline):
        payload = json.dumps(context)
        for private in (self.session, self.profile, self.root.name):
            self.assertNotIn(private, payload)
        self.calls.append(context)
        if "prompt" in fields:
            history = context["state"]["history"]
            if history and history[-1]["result"] == "fail" and not context["state"]["due"]:
                return dict(target="torch", mode=context["mode"], reason="repair",
                            prompt="For lighting the path, how do you say torch in Spanish?",
                            hint="You need a light source, not a rock.")
            prompts = {
                "name": "The tunnel is dark. What is torch in Spanish?",
                "request": "How would you ask your friend for a torch in Spanish?",
                "explain": "Can you explain in Spanish why you need a torch?",
            }
            return dict(target="torch", mode=context["mode"], prompt=prompts[context["mode"]],
                        hint="Think of light in a cave.", reason="action")
        if self.verdict is None:
            return None
        return dict(verdict=self.verdict, assistance=self.assistance,
                    misconception="meaning" if self.verdict == "fail" else "none",
                    feedback="Consider the noun in context.")

    def call(self, action, pending=None, **kwargs):
        req = dict(v=1, profile=self.profile, session=self.session, id=str(uuid4()),
                   action=action, live=True, assessment=True, **kwargs)
        if pending:
            req.update(pending=pending["pending"], rev=pending["rev"])
        with patch.dict(os.environ, LEARN_NOW=self.date + "T12:00:00Z"):
            return run(req, self.root, self.bank, transport=self.model)

    def ask(self):
        question = self.call("opportunity", fact="torch")
        self.assertTrue(question["live"])
        return question

    def deck(self):
        path = self.root / self.profile / "state" / "deck.json"
        return json.loads(path.read_text("utf-8"))["cards"]

    def test_semantic_transfer_and_durable_receipt(self):
        q = self.ask()
        reply = "Para no tropezarme, llevo una antorcha."
        result = self.call("answer", q, answer=reply)
        self.assertTrue(result["independent"])
        self.assertEqual(result["result"], "pass")
        self.session = str(uuid4())
        retry = self.call("answer", q, answer=reply)
        self.assertEqual(retry["rev"], result["rev"])
        self.assertEqual(retry["result"], "pass")
        self.assertEqual(len(self.calls), 2)
        card, = self.deck()
        self.assertEqual(len(card["history"]), 1)
        transfer = self.ask()
        self.assertEqual(transfer["mode"], "request")
        self.assertEqual(self.calls[-1]["state"]["history"][-1]["result"], "pass")
        advanced = self.call("answer", transfer, answer="¿Te importaría prestarme una antorcha?")
        self.assertTrue(advanced["independent"])
        advanced = self.ask()
        self.assertEqual(advanced["mode"], "explain")
        self.call("answer", advanced, answer="Necesito una antorcha porque no veo el camino.")
        calls = len(self.calls)
        self.assertFalse(self.call("opportunity", fact="torch")["pending"])
        self.assertEqual(len(self.calls), calls)

    def test_ignored_then_hinted_after_restart(self):
        q = self.ask()
        self.assertEqual(self.call("sync")["pending"], q["pending"])
        self.assertFalse(self.deck())
        self.call("hint", q)
        self.session = str(uuid4())
        restored = self.call("sync")
        self.assertEqual(restored["question"], q["question"])
        result = self.call("answer", restored, answer="Antorcha.")
        self.assertTrue(self.calls[-1]["state"]["assisted"])
        self.assertFalse(result["independent"])
        self.assertLessEqual(result["quality"], 2)
        self.assertEqual(self.ask()["mode"], "name")

    def test_clarification_and_outage_leave_pending(self):
        q = self.ask()
        for verdict, text in (("clarify", "What does tunnel mean?"), (None, "Antorcha.")):
            self.verdict = verdict
            response = self.call("answer", q, answer=text)
            self.assertEqual(response["pending"], q["pending"])
            self.assertFalse(self.deck())
            q = response

    def test_partial_is_not_independent_mastery(self):
        q = self.ask()
        self.verdict = "partial"
        result = self.call("answer", q, answer="antorcho")
        self.assertEqual(result["result"], "partial")
        self.assertLessEqual(result["quality"], 2)
        self.assertEqual(self.ask()["mode"], "name")

    def test_wrong_noun_repair_and_transfer(self):
        first = self.ask()
        self.verdict = "fail"
        miss = self.call("answer", first, answer="Piedra.")
        self.assertEqual(miss["result"], "fail")
        repair = self.ask()
        self.assertEqual(repair["mode"], "name")
        self.assertNotEqual(repair["question"], first["question"])
        self.assertEqual(self.calls[-1]["state"]["history"][-1]["misconception"], "meaning")
        self.verdict = "pass"
        answer = self.call("answer", repair, answer="Antorcha.")
        self.assertEqual(self.calls[-1]["response"], "Antorcha.")
        self.assertTrue(answer["independent"])
        transfer = self.ask()
        self.assertEqual(transfer["mode"], "request")
        sentence = "¿Podrías dejarme una antorcha para bajar a la cueva?"
        result = self.call("answer", transfer, answer=sentence)
        self.assertEqual(self.calls[-1]["response"], sentence)
        self.assertEqual(result["result"], "pass")

    def test_unrelated_clarification_then_offline_before_submission(self):
        first = self.ask()
        self.verdict = "clarify"
        aside = self.call("answer", first, answer="Why is Spanish spoken in Argentina?")
        self.assertTrue(aside["clarify"])
        self.assertEqual(aside["question"], first["question"])
        self.assertEqual(aside["pending"], first["pending"])
        # The transport refuses locally, before the simulated model sees the answer.
        with patch.object(self, "model", return_value=None) as offline:
            interrupted = self.call("answer", aside, answer="Antorcha.")
            offline.assert_called_once()
        self.assertEqual(len(self.calls), 2)
        self.assertFalse(interrupted["live"])
        self.assertFalse(interrupted["result"])
        self.assertEqual(interrupted["rev"], aside["rev"])
        self.assertFalse(self.deck())
        self.session = str(uuid4())
        self.verdict = "pass"
        resumed = self.call("sync")
        self.assertEqual(resumed["pending"], first["pending"])
        result = self.call("answer", resumed, answer="Antorcha.")
        self.assertTrue(result["independent"])
        self.assertEqual(len(self.deck()[0]["history"]), 1)

    def test_help_in_a_follow_up_caps_credit(self):
        q = self.ask()
        self.verdict, self.assistance = "clarify", "hint"
        reply = self.call("answer", q, answer="Can you help me remember the word?")
        self.assertEqual(reply["pending"], q["pending"])
        self.assertFalse(self.deck())
        self.verdict, self.assistance = "pass", "none"
        result = self.call("answer", self.call("sync"), answer="Una antorcha.")
        self.assertTrue(self.calls[-1]["state"]["assisted"])
        self.assertFalse(result["independent"])
        self.assertLessEqual(result["quality"], 2)

    def test_failed_recall_is_due_and_private(self):
        q = self.ask()
        self.verdict = "fail"
        result = self.call("answer", q, answer="piedra")
        self.assertEqual(result["result"], "fail")
        self.assertEqual(len(self.calls), 2)
        owner = self.profile
        self.profile = str(uuid4())
        self.ask()
        self.assertFalse(self.calls[-1]["state"]["history"])
        self.assertFalse(self.deck())
        self.profile = owner
        self.date = "2026-04-13"
        self.session = str(uuid4())
        self.assertIn("torch", self.call("sync")["due"])
        review = self.ask()
        state = self.calls[-1]["state"]
        self.assertTrue(state["due"])
        self.assertEqual(state["history"][-1]["result"], "fail")
        self.assertEqual(state["history"][-1]["misconception"], "meaning")
        self.verdict = "pass"
        result = self.call("answer", review, answer="Necesito una antorcha.")
        self.assertTrue(result["independent"])
        card, = self.deck()
        self.assertGreater(card["due"], self.date)
        self.assertEqual([row["q"] for row in card["history"]], [1, 5])
        self.assertNotIn("torch", self.call("sync")["due"])
