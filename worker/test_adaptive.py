"""Disposable lesson playthroughs, using the same engine and word bank as the game."""
import json
from pathlib import Path
import tempfile
import unittest
from uuid import uuid4
from unittest.mock import Mock

from worker.app_server import AppServer
from worker.bridge import Opportunity, process
from worker.test_app_server import Peer
from worker.worker import Lesson, beginner_match, next_skill, run, support_for


BANK = Path(__file__).resolve().parents[1] / "minecraft/src/main/resources/assets/vecino/words.json"


class AdaptiveTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.profile = str(uuid4())
        self.session = str(uuid4())
        self.preset = "gentle"

    def turn(self, prior=None, text="", transport=None):
        req = dict(v=1, profile=self.profile, session=self.session, id=str(uuid4()),
                   difficulty=self.preset, live=bool(transport), assessment=bool(transport))
        if prior:
            req.update(action="answer", answer=text, pending=prior["pending"], rev=prior["rev"])
        else:
            req.update(action="opportunity", fact="torch")
        return run(req, self.root, BANK, transport=transport)

    def test_beginner_spelling_without_swapping_items(self):
        words = {w["id"]: w for w in json.loads(BANK.read_text("utf-8"))}
        for text, target in [("el antorcha", "antorcha"), ("carbon", "carbón"),
                             ("antorca", "antorcha"), ("antorhca", "antorcha")]:
            self.assertTrue(beginner_match(text, {target}, words), text)
        for text in ("pala", "pato", "pal", "no quiero palo", "piedra"):
            self.assertFalse(beginner_match(text, {"palo"}, words), text)

    def test_guided_retry_then_fade_and_transfer_after_rejoin(self):
        q = self.turn()
        retry = self.turn(q, "piedra")
        self.assertTrue(retry["clarify"])
        self.assertEqual(retry["pending"], q["pending"])
        self.assertEqual(retry["progress"]["attempts"], 0)
        result = self.turn(retry, "antorca")
        self.assertEqual(result["result"], "pass")
        self.assertIn("antorcha", result["message"])
        self.assertFalse(result["independent"])
        for text, quality, expected in (("antorca", 4, "name"), ("antorcha", 5, "request")):
            self.session = str(uuid4())
            q = self.turn()
            self.assertEqual(q["mode"], "name")
            result = self.turn(q, text)
            self.assertEqual(result["quality"], quality)
            self.assertTrue(result["independent"])
            self.assertEqual(result["progress"]["nextMode"], expected)
        transfer = self.turn()
        self.assertEqual(transfer["mode"], "request")
        prompt = self.turn(transfer, "antorcha")
        self.assertIn("Me das", prompt["message"])
        answer = self.turn(prompt, "¿Me das una antorcha?")
        self.assertEqual(answer["result"], "pass")
        self.assertFalse(answer["independent"])

    def test_repair_after_challenge_miss_survives_restart(self):
        self.preset = "challenge"
        contexts = []

        def model(fields, instruction, data, deadline):
            contexts.append(data["state"])
            if "prompt" in fields:
                return dict(prompt="How do you say torch in Spanish?", hint="Think of light.")
            return dict(verdict="fail", misconception="meaning", feedback="Try another light source.")

        first = self.turn(transport=model)
        self.assertEqual(self.turn(first, "piedra", model)["result"], "fail")
        self.session = str(uuid4())
        q = self.turn(transport=model)
        self.assertEqual(contexts[-1]["support"], "guided")
        self.assertEqual(contexts[-1]["difficulty"], "challenge")
        self.assertEqual(contexts[-1]["previous"], ["torch"])
        retry = self.turn(q, "piedra", model)
        self.assertTrue(retry["clarify"])
        self.assertEqual(retry["pending"], q["pending"])
        self.assertEqual(retry["progress"]["attempts"], 1)

    def test_support_follows_recent_evidence_and_target(self):
        for level in ("gentle", "steady", "challenge"):
            attempts = [dict(node="torch", result="pass", independent=False),
                        dict(node="wood", result="unknown", independent=True)]
            self.assertEqual(support_for(attempts, "bread", level), "guided")
            attempts += [dict(node="bread", result="pass", independent=True)] * 3
            self.assertEqual(support_for(attempts, "bread", level), "stretch")
            self.assertEqual(support_for(attempts, "torch", level), "guided")

    def test_repeated_clear_meaning_can_progress_with_imperfect_spelling(self):
        win = dict(check="name", result="pass", independent=True, quality=4)
        self.assertEqual(next_skill([win]), "name")
        self.assertEqual(next_skill([win, win]), "request")

    def test_due_selection_keeps_engine_priority(self):
        lesson = Lesson.__new__(Lesson)
        lesson.call = Mock(return_value=json.dumps(dict(
            topics=[], stage="ready", topic=None, rev=0,
            cards=[dict(id="1", node="wood"), dict(id="2", node="torch")],
            due=dict(selected=["2", "1"]))))
        lesson.refresh()
        reply = lesson.handle(dict(action="sync", session=self.session))
        self.assertEqual(reply["due"], ["torch", "wood"])

    def test_guidance_reaches_the_app_server_wire(self):
        turns = [dict(target="torch", mode="name", prompt="What is torch in Spanish?",
                      hint="Think of light.", reason="action"),
                 dict(verdict="partial", assistance="none", misconception="spelling",
                      feedback="Check your spelling.")]
        peer = Peer(turns, [], {}, dict(type="chatgpt"))
        binary = self.root / "mock-codex.exe"
        with AppServer(binary, {}, process_factory=lambda *a, **kw: peer) as server:
            req = dict(v=1, profile=self.profile, session=self.session, id=str(uuid4()),
                       difficulty="gentle", live=True, assessment=True, action="opportunity", fact="torch")
            q = process(req, self.root, BANK, server, binary, {}, Opportunity())
            self.assertTrue(q["live"])
            req.update(id=str(uuid4()), action="answer", pending=q["pending"], rev=q["rev"], answer="antorca")
            result = process(req, self.root, BANK, server, binary, {}, Opportunity())
            self.assertEqual(result["result"], "pass")
            self.assertEqual(result["quality"], 4)
        texts = [r["params"]["input"][0]["text"] for r in peer.received if r.get("method") == "turn/start"]
        self.assertEqual(len(texts), 2)
        for text in texts:
            payload = json.loads(text.split("\nDATA ")[1])
            self.assertEqual(payload["state"]["support"], "guided")
            self.assertEqual(payload["state"]["difficulty"], "gentle")
            self.assertNotIn(self.profile, text)
