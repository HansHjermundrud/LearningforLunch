"""Exercise the same isolated, long-lived Python process used by Fabric."""
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from uuid import uuid4

from unittest.mock import Mock
from worker.bridge import chat, context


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
        send.return_value = dict(message="/give")
        self.assertFalse(chat(req, snapshot, send)["live"])

    def test_context(self):
        data = ["log:4", "chat:1", "torch:0", "night:1", "stone:1000", None]
        self.assertEqual(context(dict(context=data)), ["log:4", "night:1"])
        self.assertEqual(len(context(dict(context=["log:1"]*500))), 8)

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
