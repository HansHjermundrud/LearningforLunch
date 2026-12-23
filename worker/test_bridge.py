"""Exercise the same isolated, long-lived Python process used by Fabric."""
import io
import json
import threading
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from uuid import uuid4

from unittest.mock import Mock, patch
from worker.bridge import chat, context, serve


class BridgeTests(unittest.TestCase):
    def test_chat_never_grades_or_discloses_without_consent(self):
        snapshot = dict(pending="", levels={"wood": 1}, due=[], rev=7)
        req = dict(answer="Why is madera feminine?", deadline=9999999999999, live=True)
        send = Mock(return_value=dict(message="Use la madera."))
        self.assertFalse(chat(req, snapshot, send)["live"])
        req["assessment"] = True
        pending = dict(snapshot, pending="unfinished")
        self.assertEqual(chat(req, pending, send), pending)
        send.assert_not_called()
        reply = chat(req, snapshot, send)
        self.assertEqual(reply, dict(snapshot, live=True, message="Use la madera."))
        req["answer"] = "madera = wood"
        send.return_value = dict(message="Sí, madera = wood.")
        self.assertEqual(chat(req, snapshot, send), dict(snapshot, live=True, message="Sí, madera → wood."))
        self.assertEqual(send.call_args.args[2]["message"], "madera = wood")
        send.return_value = dict(message="/give")
        self.assertFalse(chat(req, snapshot, send)["live"])

    def test_context(self):
        data = ["log:4", "chat:1", "torch:0", "night:1", "stone:1000", None]
        self.assertEqual(context(dict(context=data)), ["log:4", "night:1"])
        self.assertEqual(len(context(dict(context=["log:1"]*500))), 8)

    def test_failure_after_submission_keeps_visit_charge(self):
        req = dict(profile=str(uuid4()), session=str(uuid4()), id=str(uuid4()),
                   v=1, action="opportunity", fact="log", live=True)
        source, output = Mock(), io.StringIO()
        source.buffer.readline.side_effect = [(json.dumps(req) + "\n").encode(), b""]

        def failed_save(req, profiles, bank, *, transport):
            transport({"prompt": None}, "fixture", {}, 9999999999999)
            raise OSError("simulated interruption")

        with (tempfile.TemporaryDirectory() as temp,
              patch("worker.bridge.sys.stdin", source), patch("worker.bridge.sys.stdout", output),
              patch("worker.bridge.codex_tutor.installation", return_value=("mock", {})),
              patch("worker.bridge.run", side_effect=failed_save),
              patch("worker.bridge.AppServer") as factory):
            server = factory.return_value.__enter__.return_value
            server.submitted = True
            serve(Path(temp), Path(temp) / "words.json")
        self.assertEqual(json.loads(output.getvalue()), dict(
            v=1, id=req["id"], ok=False, submitted=True, status="connection_failure"))

    def test_session_binding(self):
        root = Path(__file__).resolve().parents[1]
        base = dict(profile=str(uuid4()), session=str(uuid4()), v=1, live=False)
        messages = [dict(base, action="opportunity", fact="log", id=str(uuid4())),
                    dict(base, action="sync", id=str(uuid4())),
                    dict(base, action="sync", id=str(uuid4()), profile=str(uuid4()))]
        with tempfile.TemporaryDirectory() as temp:
            result = subprocess.run([sys.executable, "-I", "-B", "-X", "utf8",
                                     str(root / "worker/bridge.py"), temp,
                                     str(root / "minecraft/src/main/resources/assets/vecino/words.json")],
                                    input="".join(json.dumps(m)+"\n" for m in messages),
                                    cwd=temp, capture_output=True, encoding="utf-8", timeout=30, check=True)
            self.assertFalse((Path(temp) / messages[-1]["profile"]).exists())
        first, second = map(json.loads, result.stdout.splitlines())
        for row, req in zip((first, second), messages):
            self.assertTrue(row["ok"])
            self.assertEqual(row["id"], req["id"])
            self.assertEqual(row["status"], "offline")
        self.assertTrue(first["pending"])
        self.assertEqual(first["pending"], second["pending"])

    def test_cancel_inflight_opportunity_preserves_submission_and_syncs(self):
        bank = Path(__file__).resolve().parents[1] / "minecraft/src/main/resources/assets/vecino/words.json"
        base = dict(profile=str(uuid4()), session=str(uuid4()), v=1)
        opportunity = dict(base, action="opportunity", fact="log", id=str(uuid4()), live=True)
        followup = dict(base, action="sync", id=str(uuid4()))
        for submitted in (False, True):
            started, closed = threading.Event(), threading.Event()
            output = io.StringIO()
            source = Mock()

            def delayed(*args):
                started.set()
                if not closed.wait(8):
                    raise AssertionError("Cancellation did not interrupt the request")
                return None

            def inputs():
                yield opportunity
                self.assertTrue(started.wait(8))
                yield {"cancel": str(uuid4())}
                self.assertFalse(closed.is_set())
                yield {"cancel": opportunity["id"]}
                yield followup

            stream = iter(inputs())
            source.buffer.readline.side_effect = lambda size: (
                (json.dumps(item) + "\n").encode() if (item := next(stream, None)) else b"")
            with (self.subTest(submitted=submitted), tempfile.TemporaryDirectory() as temp,
                  patch("worker.bridge.sys.stdin", source), patch("worker.bridge.sys.stdout", output),
                  patch("worker.bridge.codex_tutor.installation", return_value=("mock", {})),
                  patch("worker.bridge.codex_tutor.login_status") as login,
                  patch("worker.bridge.codex_tutor.request") as fallback,
                  patch("worker.bridge.AppServer") as factory):
                server = factory.return_value.__enter__.return_value
                server.request.side_effect = delayed
                server.close.side_effect = closed.set
                server.status = "connection_failure"
                server.submitted = submitted
                serve(Path(temp), bank)
                self.assertTrue(closed.is_set())
                login.assert_not_called()
                fallback.assert_not_called()
                first, sync = map(json.loads, output.getvalue().splitlines())
                self.assertTrue(first["ok"])
                self.assertEqual(first["id"], opportunity["id"])
                self.assertEqual(first["submitted"], submitted)
                self.assertEqual(sync["id"], followup["id"])
                self.assertEqual(first["rev"], sync["rev"])
                self.assertEqual(first["pending"], "")
                self.assertEqual(sync["pending"], "")

    def test_control_does_not_cancel_answer_at_eof(self):
        from worker.worker import run
        root = Path(__file__).resolve().parents[1]
        bank = root / "minecraft/src/main/resources/assets/vecino/words.json"
        base = dict(profile=str(uuid4()), session=str(uuid4()), v=1, live=False)
        with tempfile.TemporaryDirectory() as temp:
            opened = run(dict(base, action="ask", word="torch", id=str(uuid4())), Path(temp), bank)
            answer = dict(base, action="answer", id=str(uuid4()), answer="antorcha",
                          pending=opened["pending"], rev=opened["rev"])
            messages = [answer, {"cancel": answer["id"]}]
            result = subprocess.run([sys.executable, "-I", "-B", "-X", "utf8",
                                     str(root / "worker/bridge.py"), temp, str(bank)],
                                    input="".join(json.dumps(m)+"\n" for m in messages),
                                    cwd=temp, capture_output=True, encoding="utf-8", timeout=30, check=True)
            response = json.loads(result.stdout)
            self.assertTrue(response["ok"])
            self.assertEqual(response["id"], answer["id"])
            self.assertEqual(response["result"], "pass")
            self.assertFalse(response["pending"])
